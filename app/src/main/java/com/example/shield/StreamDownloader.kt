package com.example.shield

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Xml
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.io.StringReader
import java.math.BigInteger
import java.net.URI
import java.nio.ByteBuffer
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

class StreamDownloader(
    private val context: Context,
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    suspend fun inspectHlsVariants(
        manifestUrl: String,
        refererUrl: String?,
    ): Result<List<HlsVariant>> = withContext(Dispatchers.IO) {
        runCatching {
            val playlistText = downloadText(manifestUrl, refererUrl)
            parseHlsVariants(manifestUrl, playlistText)
        }
    }

    fun parseHlsVariants(baseUrl: String, playlistText: String): List<HlsVariant> {
        if (!playlistText.contains("#EXT-X-STREAM-INF")) return emptyList()
        val lines = playlistText.lineSequence().map { it.trim() }.toList()
        val rawVariants = mutableListOf<HlsVariant>()
        var pendingAttrs: Map<String, String>? = null

        for (line in lines) {
            if (line.startsWith("#EXT-X-STREAM-INF:")) {
                pendingAttrs = parseTagAttributes(line.substringAfter(":"))
            } else if (pendingAttrs != null && line.isNotEmpty() && !line.startsWith("#")) {
                val bandwidth = pendingAttrs["BANDWIDTH"]?.toLongOrNull() ?: 0L
                val resolution = pendingAttrs["RESOLUTION"]?.takeIf { it.isNotBlank() }
                rawVariants.add(
                    HlsVariant(
                        url = resolveUrl(baseUrl, line),
                        resolution = resolution,
                        bandwidthBps = bandwidth,
                    ),
                )
                pendingAttrs = null
            }
        }

        if (rawVariants.isEmpty()) return emptyList()
        val sorted = rawVariants.distinctBy { it.url }.sortedBy { it.bandwidthBps }
        return sorted.mapIndexed { index, variant ->
            variant.copy(isLowestSize = index == 0)
        }
    }

    suspend fun downloadMedia(
        url: String,
        refererUrl: String?,
        format: StreamFormat,
        onProgress: (bytesRead: Long, totalBytes: Long, detail: String) -> Unit,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            when (format) {
                StreamFormat.M3U8 -> downloadHlsPlaylist(url, refererUrl, onProgress)
                StreamFormat.MPD -> downloadDashManifest(url, refererUrl, onProgress)
                else -> downloadDirectFile(url, refererUrl, format, onProgress)
            }
        }
    }

    private fun buildRequest(url: String, refererUrl: String?): Request {
        val builder = Request.Builder()
            .url(url)
            .header(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36",
            )
        if (!refererUrl.isNullOrBlank()) {
            builder.header("Referer", refererUrl)
        }
        return builder.build()
    }

    private fun downloadText(url: String, refererUrl: String?): String {
        client.newCall(buildRequest(url, refererUrl)).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            return response.body?.string() ?: throw IOException("Empty manifest body")
        }
    }

    private fun downloadBytes(url: String, refererUrl: String?): ByteArray {
        client.newCall(buildRequest(url, refererUrl)).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            return response.body?.bytes() ?: throw IOException("Empty response bytes")
        }
    }

    private fun downloadDirectFile(
        url: String,
        refererUrl: String?,
        initialFormat: StreamFormat,
        onProgress: (bytesRead: Long, totalBytes: Long, detail: String) -> Unit,
    ): String {
        client.newCall(buildRequest(url, refererUrl)).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("HTTP ${response.code}")
            }
            val body = response.body ?: throw IOException("Empty response body")
            val totalBytes = body.contentLength()
            val headerMime = response.header("Content-Type")?.substringBefore(';')?.trim().orEmpty()
            val resolvedFormat = AdBlockEngine.formatFromMimeType(headerMime) ?: initialFormat
            val ext = resolvedFormat.extension
            val mimeType = resolvedFormat.mimeType
            val fileName = "streamshield_${System.currentTimeMillis()}.$ext"

            return writeOutputToDownloads(fileName, mimeType) { out ->
                copyStreamWithProgress(body.byteStream(), out, totalBytes) { read, total ->
                    onProgress(read, total, "")
                }
            }
        }
    }

    private fun downloadHlsPlaylist(
        manifestUrl: String,
        refererUrl: String?,
        onProgress: (bytesRead: Long, totalBytes: Long, detail: String) -> Unit,
    ): String {
        var activeUrl = manifestUrl
        var playlistText = downloadText(activeUrl, refererUrl)

        // If a master playlist is passed directly, pick lowest-bandwidth variant by default or best?
        // Note: UI calls inspectHlsVariants first so user chooses exact quality; fallback picks lowest-bandwidth if multiple exist.
        if (playlistText.contains("#EXT-X-STREAM-INF")) {
            val variantUrl = pickLowestHlsVariant(activeUrl, playlistText)
                ?: throw IOException("No playable HLS variant found in master playlist")
            activeUrl = variantUrl
            playlistText = downloadText(activeUrl, refererUrl)
        }

        val lines = playlistText.lineSequence().map { it.trim() }.toList()
        var mediaSequence = 0L
        var currentKeyMethod: String? = null
        var currentKeyBytes: ByteArray? = null
        var currentKeyIv: ByteArray? = null
        var initMapUrl: String? = null
        val segments = mutableListOf<HlsSegment>()

        var seqIndex = 0L
        for (line in lines) {
            if (line.isEmpty()) continue
            when {
                line.startsWith("#EXT-X-MEDIA-SEQUENCE:") -> {
                    mediaSequence = line.substringAfter(":").trim().toLongOrNull() ?: 0L
                }
                line.startsWith("#EXT-X-KEY:") -> {
                    val attrs = parseTagAttributes(line.substringAfter(":"))
                    val method = attrs["METHOD"]?.uppercase(Locale.US) ?: "NONE"
                    if (method.contains("SAMPLE-AES")) {
                        throw IOException("DRM-protected HLS stream cannot be downloaded")
                    }
                    currentKeyMethod = method
                    if (method == "AES-128") {
                        val keyUriRaw = attrs["URI"]
                            ?: throw IOException("Missing AES-128 key URI")
                        if (keyUriRaw.startsWith("skd://", ignoreCase = true) ||
                            keyUriRaw.startsWith("urn:uuid:", ignoreCase = true)
                        ) {
                            throw IOException("DRM-protected HLS stream cannot be downloaded")
                        }
                        val keyUrl = resolveUrl(activeUrl, keyUriRaw)
                        currentKeyBytes = downloadBytes(keyUrl, refererUrl)
                        currentKeyIv = attrs["IV"]?.let { parseHexIv(it) }
                    } else {
                        currentKeyBytes = null
                        currentKeyIv = null
                    }
                }
                line.startsWith("#EXT-X-MAP:") -> {
                    val attrs = parseTagAttributes(line.substringAfter(":"))
                    val mapUri = attrs["URI"]
                    if (!mapUri.isNullOrBlank()) {
                        initMapUrl = resolveUrl(activeUrl, mapUri)
                    }
                }
                !line.startsWith("#") -> {
                    val segUrl = resolveUrl(activeUrl, line)
                    segments.add(
                        HlsSegment(
                            url = segUrl,
                            sequenceNumber = mediaSequence + seqIndex,
                            keyMethod = currentKeyMethod,
                            keyBytes = currentKeyBytes,
                            explicitIv = currentKeyIv,
                        ),
                    )
                    seqIndex++
                }
            }
        }

        if (segments.isEmpty()) {
            throw IOException("HLS playlist contains no downloadable video segments")
        }

        val isFmp4 = initMapUrl != null || segments.first().url.contains(".m4s", ignoreCase = true)
        val ext = if (isFmp4) "mp4" else "ts"
        val mime = if (isFmp4) "video/mp4" else "video/mp2t"
        val fileName = "streamshield_${System.currentTimeMillis()}.$ext"

        return writeOutputToDownloads(fileName, mime) { out ->
            var totalWritten = 0L
            if (initMapUrl != null) {
                val initBytes = downloadBytes(initMapUrl, refererUrl)
                out.write(initBytes)
                totalWritten += initBytes.size
            }

            segments.forEachIndexed { index, seg ->
                var data = downloadBytes(seg.url, refererUrl)
                if (seg.keyMethod == "AES-128" && seg.keyBytes != null) {
                    val iv = seg.explicitIv ?: sequenceToIv(seg.sequenceNumber)
                    data = decryptAes128Cbc(data, seg.keyBytes, iv)
                }
                out.write(data)
                totalWritten += data.size
                onProgress(totalWritten, -1L, "Segment ${index + 1}/${segments.size}")
            }
            out.flush()
        }
    }

    private fun downloadDashManifest(
        manifestUrl: String,
        refererUrl: String?,
        onProgress: (bytesRead: Long, totalBytes: Long, detail: String) -> Unit,
    ): String {
        val xml = downloadText(manifestUrl, refererUrl)
        val parser = Xml.newPullParser()
        parser.setInput(StringReader(xml))

        var hasDrmProtection = false
        var inVideoAdaptation = false
        var currentMime = ""
        var currentBandwidth = 0L
        var currentRepBaseUrl: String? = null
        var bestDirectVideoUrl: String? = null
        var bestDirectBandwidth = -1L

        var adaptationBaseUrl: String? = null
        var mpdBaseUrl: String? = null

        var templateInit: String? = null
        var templateMedia: String? = null
        var templateStartNumber = 1L
        var bestRepId: String? = null
        var bestTemplateInit: String? = null
        var bestTemplateMedia: String? = null
        var bestTemplateStart = 1L
        var bestTemplateBandwidth = -1L
        val timelineCounts = mutableListOf<Long>()
        val bestTimelineCounts = mutableListOf<Long>()

        var eventType = parser.eventType
        var insideAdaptation = false
        var insideRepresentation = false
        var currentTag: String? = null
        var currentRepId: String? = null

        while (eventType != XmlPullParser.END_DOCUMENT) {
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    currentTag = parser.name
                    when (currentTag) {
                        "ContentProtection" -> {
                            val scheme = parser.getAttributeValue(null, "schemeIdUri").orEmpty().lowercase(Locale.US)
                            if (scheme.contains("edef8ba9") || scheme.contains("9a04f079") || scheme.contains("drm")) {
                                hasDrmProtection = true
                            }
                        }
                        "AdaptationSet" -> {
                            insideAdaptation = true
                            val mime = parser.getAttributeValue(null, "mimeType").orEmpty()
                            val contentType = parser.getAttributeValue(null, "contentType").orEmpty()
                            inVideoAdaptation = mime.startsWith("video/", ignoreCase = true) ||
                                contentType.equals("video", ignoreCase = true)
                            currentMime = mime
                            adaptationBaseUrl = null
                        }
                        "Representation" -> {
                            insideRepresentation = true
                            currentRepId = parser.getAttributeValue(null, "id")
                            currentBandwidth = parser.getAttributeValue(null, "bandwidth")?.toLongOrNull() ?: 0L
                            val repMime = parser.getAttributeValue(null, "mimeType").orEmpty()
                            if (repMime.startsWith("video/", ignoreCase = true)) {
                                inVideoAdaptation = true
                                currentMime = repMime
                            }
                            currentRepBaseUrl = null
                        }
                        "SegmentTemplate" -> {
                            if (inVideoAdaptation || !insideAdaptation) {
                                templateInit = parser.getAttributeValue(null, "initialization") ?: templateInit
                                templateMedia = parser.getAttributeValue(null, "media") ?: templateMedia
                                templateStartNumber = parser.getAttributeValue(null, "startNumber")?.toLongOrNull() ?: templateStartNumber
                            }
                        }
                        "S" -> {
                            if (inVideoAdaptation) {
                                val repeat = parser.getAttributeValue(null, "r")?.toLongOrNull() ?: 0L
                                repeat.coerceAtLeast(0L).let { r ->
                                    for (i in 0..r) timelineCounts.add(1L)
                                }
                            }
                        }
                    }
                }
                XmlPullParser.TEXT -> {
                    if (currentTag == "BaseURL") {
                        val text = parser.text?.trim().orEmpty()
                        if (text.isNotEmpty()) {
                            when {
                                insideRepresentation -> currentRepBaseUrl = text
                                insideAdaptation -> adaptationBaseUrl = text
                                else -> mpdBaseUrl = text
                            }
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    when (parser.name) {
                        "Representation" -> {
                            if (inVideoAdaptation) {
                                val resolvedBase = listOfNotNull(mpdBaseUrl, adaptationBaseUrl, currentRepBaseUrl)
                                    .fold(manifestUrl) { acc, part -> resolveUrl(acc, part) }
                                if (!currentRepBaseUrl.isNullOrBlank() && templateMedia == null && currentBandwidth >= bestDirectBandwidth) {
                                    bestDirectBandwidth = currentBandwidth
                                    bestDirectVideoUrl = resolvedBase
                                } else if (!templateMedia.isNullOrBlank() && currentBandwidth >= bestTemplateBandwidth) {
                                    bestTemplateBandwidth = currentBandwidth
                                    bestRepId = currentRepId
                                    bestTemplateInit = templateInit
                                    bestTemplateMedia = templateMedia
                                    bestTemplateStart = templateStartNumber
                                    bestTimelineCounts.clear()
                                    bestTimelineCounts.addAll(timelineCounts)
                                }
                            }
                            insideRepresentation = false
                            currentRepBaseUrl = null
                        }
                        "AdaptationSet" -> {
                            insideAdaptation = false
                            inVideoAdaptation = false
                            templateInit = null
                            templateMedia = null
                            timelineCounts.clear()
                        }
                    }
                    currentTag = null
                }
            }
            eventType = parser.next()
        }

        if (bestDirectVideoUrl != null) {
            return downloadDirectFile(bestDirectVideoUrl, refererUrl, StreamFormat.MP4, onProgress)
        }

        if (bestTemplateMedia != null && bestTimelineCounts.isNotEmpty()) {
            if (hasDrmProtection) {
                throw IOException("DRM-protected DASH stream cannot be downloaded")
            }
            val basePrefix = listOfNotNull(mpdBaseUrl, adaptationBaseUrl)
                .fold(manifestUrl) { acc, part -> resolveUrl(acc, part) }

            val initUrl = bestTemplateInit?.let { tpl ->
                resolveUrl(basePrefix, tpl.replace("\$RepresentationID\$", bestRepId.orEmpty()))
            }

            val segUrls = bestTimelineCounts.indices.map { idx ->
                val num = bestTemplateStart + idx
                val segPath = bestTemplateMedia
                    .replace("\$RepresentationID\$", bestRepId.orEmpty())
                    .replace("\$Number\$", num.toString())
                resolveUrl(basePrefix, segPath)
            }

            val fileName = "streamshield_${System.currentTimeMillis()}.mp4"
            return writeOutputToDownloads(fileName, "video/mp4") { out ->
                var written = 0L
                if (initUrl != null) {
                    val initData = downloadBytes(initUrl, refererUrl)
                    out.write(initData)
                    written += initData.size
                }
                segUrls.forEachIndexed { idx, segUrl ->
                    val segData = downloadBytes(segUrl, refererUrl)
                    out.write(segData)
                    written += segData.size
                    onProgress(written, -1L, "Segment ${idx + 1}/${segUrls.size}")
                }
                out.flush()
            }
        }

        if (hasDrmProtection) {
            throw IOException("DRM-protected DASH stream cannot be downloaded")
        }
        throw IOException("Unsupported DASH manifest structure; copy the .mpd URL instead")
    }

    private fun writeOutputToDownloads(
        fileName: String,
        mimeType: String,
        writer: (OutputStream) -> Unit,
    ): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, mimeType)
                put(
                    MediaStore.Downloads.RELATIVE_PATH,
                    "${Environment.DIRECTORY_DOWNLOADS}/StreamShield",
                )
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IOException("Unable to create download file")

            return try {
                resolver.openOutputStream(uri)?.use(writer)
                    ?: throw IOException("Unable to open output stream")

                val doneValues = ContentValues().apply {
                    put(MediaStore.Downloads.IS_PENDING, 0)
                }
                resolver.update(uri, doneValues, null, null)
                "Downloads/StreamShield/$fileName"
            } catch (t: Throwable) {
                resolver.delete(uri, null, null)
                throw t
            }
        } else {
            val dir = File(
                context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir,
                "StreamShield",
            )
            if (!dir.exists()) dir.mkdirs()
            val file = File(dir, fileName)
            try {
                FileOutputStream(file).use(writer)
                return file.absolutePath
            } catch (t: Throwable) {
                if (file.exists()) file.delete()
                throw t
            }
        }
    }

    private fun pickLowestHlsVariant(baseUrl: String, masterPlaylist: String): String? {
        return parseHlsVariants(baseUrl, masterPlaylist).firstOrNull()?.url
    }

    private fun parseTagAttributes(raw: String): Map<String, String> {
        val map = mutableMapOf<String, String>()
        val regex = Regex("""([A-Z0-9-]+)=("([^"]*)"|[^,]*)""")
        regex.findAll(raw).forEach { match ->
            val key = match.groupValues[1].uppercase(Locale.US)
            val value = if (match.groupValues[3].isNotEmpty() || match.groupValues[2].startsWith("\"")) {
                match.groupValues[3]
            } else {
                match.groupValues[2]
            }
            map[key] = value
        }
        return map
    }

    private fun resolveUrl(baseUrl: String, relativeOrAbsolute: String): String {
        return runCatching {
            URI(baseUrl).resolve(relativeOrAbsolute).toString()
        }.getOrDefault(relativeOrAbsolute)
    }

    private fun parseHexIv(hexRaw: String): ByteArray {
        val clean = hexRaw.removePrefix("0x").removePrefix("0X").padStart(32, '0')
        val bytes = BigInteger(clean, 16).toByteArray()
        val result = ByteArray(16)
        val copyLen = minOf(16, bytes.size)
        System.arraycopy(bytes, bytes.size - copyLen, result, 16 - copyLen, copyLen)
        return result
    }

    private fun sequenceToIv(seq: Long): ByteArray {
        return ByteBuffer.allocate(16).putLong(8, seq).array()
    }

    private fun decryptAes128Cbc(data: ByteArray, key: ByteArray, iv: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(iv))
        return cipher.doFinal(data)
    }

    private fun copyStreamWithProgress(
        input: InputStream,
        output: OutputStream,
        totalBytes: Long,
        onProgress: (bytesRead: Long, totalBytes: Long) -> Unit,
    ) {
        val buffer = ByteArray(16 * 1024)
        var bytesReadTotal = 0L
        var lastReportTime = 0L
        while (true) {
            val read = input.read(buffer)
            if (read == -1) break
            output.write(buffer, 0, read)
            bytesReadTotal += read
            val now = System.currentTimeMillis()
            if (now - lastReportTime >= 100L) {
                lastReportTime = now
                onProgress(bytesReadTotal, totalBytes)
            }
        }
        output.flush()
        onProgress(bytesReadTotal, totalBytes)
    }

    private data class HlsSegment(
        val url: String,
        val sequenceNumber: Long,
        val keyMethod: String?,
        val keyBytes: ByteArray?,
        val explicitIv: ByteArray?,
    )
}

package com.example.shield

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit

class StreamDownloader(
    private val context: Context,
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    suspend fun downloadDirectMedia(
        url: String,
        refererUrl: String?,
        format: StreamFormat,
        onProgress: (bytesRead: Long, totalBytes: Long) -> Unit,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val requestBuilder = Request.Builder()
                .url(url)
                .header(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36",
                )
            if (!refererUrl.isNullOrBlank()) {
                requestBuilder.header("Referer", refererUrl)
            }

            client.newCall(requestBuilder.build()).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("HTTP ${response.code}")
                }
                val body = response.body ?: throw IOException("Empty response body")
                val totalBytes = body.contentLength()
                val mimeType = when (format) {
                    StreamFormat.WEBM -> "video/webm"
                    else -> "video/mp4"
                }
                val fileName = "streamshield_${System.currentTimeMillis()}.${format.extension}"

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

                    try {
                        resolver.openOutputStream(uri)?.use { out ->
                            copyStreamWithProgress(body.byteStream(), out, totalBytes, onProgress)
                        } ?: throw IOException("Unable to open output stream")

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
                        context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                            ?: context.filesDir,
                        "StreamShield",
                    )
                    if (!dir.exists()) dir.mkdirs()
                    val file = File(dir, fileName)
                    FileOutputStream(file).use { out ->
                        copyStreamWithProgress(body.byteStream(), out, totalBytes, onProgress)
                    }
                    file.absolutePath
                }
            }
        }
    }

    private fun copyStreamWithProgress(
        input: java.io.InputStream,
        output: java.io.OutputStream,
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
}

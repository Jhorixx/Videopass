package com.example.shield

enum class StreamFormat(
    val label: String,
    val extension: String,
    val mimeType: String,
    val isStreamManifest: Boolean,
) {
    MP4("MP4 Video", "mp4", "video/mp4", false),
    WEBM("WebM Video", "webm", "video/webm", false),
    MKV("Matroska (.mkv)", "mkv", "video/x-matroska", false),
    MOV("QuickTime (.mov)", "mov", "video/quicktime", false),
    AVI("AVI Video (.avi)", "avi", "video/x-msvideo", false),
    M4V("M4V Video (.m4v)", "m4v", "video/x-m4v", false),
    THREE_GP("3GP Video (.3gp)", "3gp", "video/3gpp", false),
    FLV("Flash Video (.flv)", "flv", "video/x-flv", false),
    OGV("Ogg Video (.ogv)", "ogv", "video/ogg", false),
    TS("MPEG-TS (.ts)", "ts", "video/mp2t", false),
    M3U8("HLS Stream (.m3u8)", "ts", "video/mp2t", true),
    MPD("DASH Stream (.mpd)", "mp4", "video/mp4", true),
    GENERIC_VIDEO("Video Stream", "mp4", "video/mp4", false),
}

data class CapturedStream(
    val url: String,
    val format: StreamFormat,
    val sourceTag: String,
    val detectedAtMs: Long = System.currentTimeMillis(),
)

data class HlsVariant(
    val url: String,
    val resolution: String?,
    val bandwidthBps: Long,
    val isLowestSize: Boolean = false,
) {
    val displayTitle: String
        get() = when {
            !resolution.isNullOrBlank() && bandwidthBps > 0 ->
                "$resolution • ${formatBitrate(bandwidthBps)}"
            !resolution.isNullOrBlank() -> resolution
            bandwidthBps > 0 -> formatBitrate(bandwidthBps)
            else -> "Standard Quality"
        }

    private fun formatBitrate(bps: Long): String {
        val kbps = bps / 1000L
        return if (kbps >= 1000L) {
            String.format(java.util.Locale.US, "%.1f Mbps", kbps / 1000.0)
        } else {
            "$kbps kbps"
        }
    }
}

enum class BlockReason(val label: String) {
    AD_NETWORK("Ad / Tracker"),
    POPUP_WINDOW("Pop-up Window"),
    EXTERNAL_SCHEME("External Scheme"),
    OFF_DOMAIN_REDIRECT("Off-Domain Redirect"),
}

data class BlockedEvent(
    val url: String,
    val reason: BlockReason,
    val timestampMs: Long = System.currentTimeMillis(),
)

data class ShieldSettings(
    val domainLockEnabled: Boolean = true,
    val adBlockerEnabled: Boolean = true,
    val antiAdblockBypassEnabled: Boolean = true,
    val popupBlockerEnabled: Boolean = true,
)

data class DownloadState(
    val isDownloading: Boolean = false,
    val activeUrl: String? = null,
    val fileName: String = "",
    val progressFraction: Float? = null,
    val bytesDownloaded: Long = 0L,
    val totalBytes: Long = -1L,
    val statusDetail: String = "",
)

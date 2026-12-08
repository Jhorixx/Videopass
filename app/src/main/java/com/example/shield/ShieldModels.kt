package com.example.shield

enum class StreamFormat(
    val label: String,
    val isDirectDownload: Boolean,
    val extension: String,
) {
    MP4("MP4 Video", true, "mp4"),
    WEBM("WebM Video", true, "webm"),
    M3U8("HLS Playlist (.m3u8)", false, "m3u8"),
    MPD("DASH Manifest (.mpd)", false, "mpd"),
}

data class CapturedStream(
    val url: String,
    val format: StreamFormat,
    val sourceTag: String,
    val detectedAtMs: Long = System.currentTimeMillis(),
)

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
)

package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.shield.CapturedStream
import com.example.shield.DownloadState
import com.example.shield.StreamFormat
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ShieldIndigo
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.SlateSurfaceElevated
import com.example.ui.theme.SlateSurfaceHighlight
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaStreamsSheet(
    streams: List<CapturedStream>,
    downloadState: DownloadState,
    isInspectingQualities: Boolean,
    onDismiss: () -> Unit,
    onDownloadStream: (CapturedStream) -> Unit,
    onOpenInBrowser: (CapturedStream) -> Unit,
    onShareStream: (CapturedStream) -> Unit,
    onCopyStreamUrl: (CapturedStream) -> Unit,
    onClearStreams: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = SlateSurface,
        contentColor = TextPrimary,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Detected Video Streams",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary,
                    )
                    if (streams.isNotEmpty()) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "${streams.size}",
                            style = MaterialTheme.typography.labelMedium,
                            color = CyberCyan,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(ShieldIndigo.copy(alpha = 0.6f))
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
                if (streams.isNotEmpty()) {
                    TextButton(
                        onClick = onClearStreams,
                        modifier = Modifier.testTag("clear_streams_button"),
                    ) {
                        Text("Clear", color = TextSecondary)
                    }
                }
            }

            if (downloadState.isDownloading) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    color = SlateSurfaceElevated,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, ElectricBlue.copy(alpha = 0.6f), RoundedCornerShape(12.dp)),
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        val sizeText = formatBytes(downloadState.bytesDownloaded)
                        val totalText = if (downloadState.totalBytes > 0L) {
                            " / ${formatBytes(downloadState.totalBytes)}"
                        } else {
                            ""
                        }
                        val detailSuffix = if (downloadState.statusDetail.isNotBlank()) {
                            " • ${downloadState.statusDetail}"
                        } else {
                            ""
                        }
                        Text(
                            text = "Downloading ${downloadState.fileName} ($sizeText$totalText$detailSuffix)",
                            style = MaterialTheme.typography.bodySmall,
                            color = CyberCyan,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        val fraction = downloadState.progressFraction
                        if (fraction != null) {
                            LinearProgressIndicator(
                                progress = { fraction },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(2.dp)),
                                color = CyberCyan,
                                trackColor = SlateSurfaceHighlight,
                            )
                        } else {
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(2.dp)),
                                color = CyberCyan,
                                trackColor = SlateSurfaceHighlight,
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (streams.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 28.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Rounded.VideoFile,
                            contentDescription = null,
                            tint = TextMuted,
                            modifier = Modifier.size(40.dp),
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "No video streams detected yet.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextPrimary,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Play any video (MP4, WebM, MKV, MOV, HLS .m3u8, or DASH .mpd) on the page to download, open in browser, or copy to FDM/ADM.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(streams, key = { it.url }) { stream ->
                        StreamItemCard(
                            stream = stream,
                            isDownloadBusy = downloadState.isDownloading || isInspectingQualities,
                            onDownload = { onDownloadStream(stream) },
                            onOpenBrowser = { onOpenInBrowser(stream) },
                            onShare = { onShareStream(stream) },
                            onCopy = { onCopyStreamUrl(stream) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StreamItemCard(
    stream: CapturedStream,
    isDownloadBusy: Boolean,
    onDownload: () -> Unit,
    onOpenBrowser: () -> Unit,
    onShare: () -> Unit,
    onCopy: () -> Unit,
) {
    Surface(
        color = SlateSurfaceElevated,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, BorderSubtle, RoundedCornerShape(14.dp)),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stream.format.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (stream.format.isStreamManifest) CyberCyan else ElectricBlue,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(SlateSurfaceHighlight)
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                )
                Text(
                    text = stream.sourceTag,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted,
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = stream.url,
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onCopy,
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("copy_stream_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = stringResource(R.string.cd_copy_stream),
                            tint = TextSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    IconButton(
                        onClick = onShare,
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("share_stream_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = stringResource(R.string.cd_share_stream),
                            tint = TextSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    OutlinedButton(
                        onClick = onOpenBrowser,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("open_browser_stream_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.OpenInBrowser,
                            contentDescription = stringResource(R.string.cd_open_browser),
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Browser")
                    }
                }

                Button(
                    onClick = onDownload,
                    enabled = !isDownloadBusy,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ElectricBlue,
                        contentColor = TextPrimary,
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag("download_stream_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = stringResource(R.string.cd_download_stream),
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    val actionLabel = when (stream.format) {
                        StreamFormat.M3U8 -> "HLS"
                        StreamFormat.MPD -> "DASH"
                        else -> "Save ${stream.format.extension.uppercase()}"
                    }
                    Text(actionLabel)
                }
            }
        }
    }
}

private fun formatBytes(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(java.util.Locale.US, "%.1f KB", kb)
    val mb = kb / 1024.0
    return String.format(java.util.Locale.US, "%.2f MB", mb)
}

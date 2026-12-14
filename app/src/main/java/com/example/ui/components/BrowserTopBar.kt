package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPasteGo
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.shield.DownloadState
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldSafe
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ShieldIndigo
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.SlateSurfaceElevated
import com.example.ui.theme.SlateSurfaceHighlight
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun BrowserTopBar(
    urlInput: String,
    lockedRootDomain: String?,
    domainLockEnabled: Boolean,
    hasLoadedPage: Boolean,
    isCurrentSiteSaved: Boolean,
    savedSiteCount: Int,
    canGoBack: Boolean,
    canGoForward: Boolean,
    progress: Int,
    blockedCount: Int,
    capturedStreamCount: Int,
    downloadState: DownloadState,
    onUrlInputChanged: (String) -> Unit,
    onSubmitUrl: () -> Unit,
    onPasteAndGo: () -> Unit,
    onToggleBookmark: () -> Unit,
    onOpenSavedSitesSheet: () -> Unit,
    onBackClick: () -> Unit,
    onForwardClick: () -> Unit,
    onReloadClick: () -> Unit,
    onHomeClick: () -> Unit,
    onOpenMediaSheet: () -> Unit,
    onOpenShieldSheet: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val keyboardController = LocalSoftwareKeyboardController.current

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = SlateSurface,
        tonalElevation = 2.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onBackClick,
                    enabled = canGoBack,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("back_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back),
                        tint = if (canGoBack) TextPrimary else TextMuted,
                        modifier = Modifier.size(20.dp),
                    )
                }

                // Address bar pill
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(ObsidianBg)
                        .border(1.dp, BorderSubtle, RoundedCornerShape(12.dp))
                        .padding(start = 10.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = when {
                            !hasLoadedPage || lockedRootDomain == null -> Icons.Rounded.Public
                            domainLockEnabled -> Icons.Rounded.Lock
                            else -> Icons.Rounded.LockOpen
                        },
                        contentDescription = null,
                        tint = when {
                            !hasLoadedPage || lockedRootDomain == null -> TextSecondary
                            domainLockEnabled -> EmeraldSafe
                            else -> TextMuted
                        },
                        modifier = Modifier.size(16.dp),
                    )

                    Spacer(modifier = Modifier.width(8.dp))

                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (urlInput.isEmpty()) {
                            Text(
                                text = stringResource(R.string.url_bar_hint),
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        BasicTextField(
                            value = urlInput,
                            onValueChange = onUrlInputChanged,
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(color = TextPrimary),
                            cursorBrush = SolidColor(CyberCyan),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Uri,
                                imeAction = ImeAction.Go,
                            ),
                            keyboardActions = KeyboardActions(
                                onGo = {
                                    keyboardController?.hide()
                                    onSubmitUrl()
                                },
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("url_input"),
                        )
                    }

                    if (urlInput.isNotEmpty()) {
                        IconButton(
                            onClick = { onUrlInputChanged("") },
                            modifier = Modifier
                                .size(36.dp)
                                .testTag("clear_url_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.cd_clear_url),
                                tint = TextSecondary,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }

                    IconButton(
                        onClick = {
                            keyboardController?.hide()
                            onPasteAndGo()
                        },
                        modifier = Modifier
                            .size(38.dp)
                            .testTag("paste_go_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentPasteGo,
                            contentDescription = stringResource(R.string.cd_paste_go),
                            tint = CyberCyan,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                Spacer(modifier = Modifier.width(2.dp))

                IconButton(
                    onClick = onOpenSavedSitesSheet,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("saved_sites_button"),
                ) {
                    BadgedBox(
                        badge = {
                            if (savedSiteCount > 0) {
                                Badge(
                                    containerColor = SlateSurfaceHighlight,
                                    contentColor = CyberCyan,
                                ) {
                                    Text(
                                        text = savedSiteCount.toString(),
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                }
                            }
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Bookmarks,
                            contentDescription = stringResource(R.string.cd_saved_sites),
                            tint = if (savedSiteCount > 0) TextPrimary else TextSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }

                IconButton(
                    onClick = onOpenMediaSheet,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("media_sheet_button"),
                ) {
                    BadgedBox(
                        badge = {
                            if (capturedStreamCount > 0) {
                                Badge(
                                    containerColor = ElectricBlue,
                                    contentColor = TextPrimary,
                                ) {
                                    Text(
                                        text = capturedStreamCount.toString(),
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                }
                            }
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VideoFile,
                            contentDescription = stringResource(R.string.cd_media_streams),
                            tint = if (capturedStreamCount > 0) CyberCyan else TextSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }

                // Live Shield Blocked Counter Pill
                Row(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(10.dp))
                        .background(ShieldIndigo.copy(alpha = 0.45f))
                        .border(1.dp, ElectricBlue.copy(alpha = 0.85f), RoundedCornerShape(10.dp))
                        .clickable(onClick = onOpenShieldSheet)
                        .padding(horizontal = 8.dp, vertical = 7.dp)
                        .testTag("shield_badge_button"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = stringResource(R.string.cd_shield_status),
                        tint = CyberCyan,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = blockedCount.toString(),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = TextPrimary,
                    )
                }
            }

            // Secondary Domain Lock, Bookmark & Quick Nav Strip when a site is active
            AnimatedVisibility(visible = hasLoadedPage) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(SlateSurfaceElevated.copy(alpha = 0.7f))
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onOpenShieldSheet)
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(RoundedCornerShape(50))
                                .background(if (domainLockEnabled) EmeraldSafe else TextMuted),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (domainLockEnabled && !lockedRootDomain.isNullOrBlank()) {
                                "Domain Locked: $lockedRootDomain"
                            } else {
                                "Domain Lock Off"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (domainLockEnabled) EmeraldSafe else TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    if (downloadState.isDownloading) {
                        val statusText = when {
                            downloadState.statusDetail.isNotBlank() -> downloadState.statusDetail
                            downloadState.progressFraction != null -> "${(downloadState.progressFraction * 100).toInt()}%"
                            else -> "DL..."
                        }
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.labelSmall,
                            color = CyberCyan,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(ShieldIndigo.copy(alpha = 0.5f))
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onToggleBookmark,
                            modifier = Modifier
                                .size(36.dp)
                                .testTag("bookmark_toggle_button"),
                        ) {
                            Icon(
                                imageVector = if (isCurrentSiteSaved) {
                                    Icons.Rounded.Bookmark
                                } else {
                                    Icons.Rounded.BookmarkBorder
                                },
                                contentDescription = stringResource(R.string.cd_bookmark_toggle),
                                tint = if (isCurrentSiteSaved) CyberCyan else TextSecondary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        IconButton(
                            onClick = onForwardClick,
                            enabled = canGoForward,
                            modifier = Modifier
                                .size(36.dp)
                                .testTag("forward_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = stringResource(R.string.cd_forward),
                                tint = if (canGoForward) TextPrimary else TextMuted,
                                modifier = Modifier.size(17.dp),
                            )
                        }
                        IconButton(
                            onClick = onReloadClick,
                            modifier = Modifier
                                .size(36.dp)
                                .testTag("reload_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = stringResource(R.string.cd_reload),
                                tint = TextSecondary,
                                modifier = Modifier.size(17.dp),
                            )
                        }
                        IconButton(
                            onClick = onHomeClick,
                            modifier = Modifier
                                .size(36.dp)
                                .testTag("home_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Home,
                                contentDescription = stringResource(R.string.cd_home),
                                tint = TextSecondary,
                                modifier = Modifier.size(17.dp),
                            )
                        }
                    }
                }
            }

            if (progress in 1..99) {
                LinearProgressIndicator(
                    progress = { progress / 100f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp),
                    color = CyberCyan,
                    trackColor = SlateSurfaceHighlight,
                )
            } else {
                HorizontalDivider(color = BorderSubtle, thickness = 1.dp)
            }
        }
    }
}

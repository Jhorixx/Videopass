package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.shield.BlockReason
import com.example.shield.BlockedEvent
import com.example.shield.ShieldSettings
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CrimsonBlock
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ShieldIndigo
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.SlateSurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShieldControlSheet(
    totalBlockedCount: Int,
    lockedRootDomain: String?,
    settings: ShieldSettings,
    blockedEvents: List<BlockedEvent>,
    onToggleDomainLock: (Boolean) -> Unit,
    onToggleAdBlocker: (Boolean) -> Unit,
    onToggleAntiAdblock: (Boolean) -> Unit,
    onTogglePopupBlocker: (Boolean) -> Unit,
    onClearLog: () -> Unit,
    onDismiss: () -> Unit,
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
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = CyberCyan,
                        modifier = Modifier.size(24.dp),
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Shield Controls",
                            style = MaterialTheme.typography.titleLarge,
                            color = TextPrimary,
                        )
                        Text(
                            text = "$totalBlockedCount threats blocked this session",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Surface(
                color = SlateSurfaceElevated,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, BorderSubtle, RoundedCornerShape(14.dp)),
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
                    ShieldToggleRow(
                        title = "Root Domain Lock",
                        subtitle = lockedRootDomain?.let { "Pinned to $it (allows <iframe> players)" }
                            ?: "Blocks off-domain top-level redirects",
                        checked = settings.domainLockEnabled,
                        onCheckedChange = onToggleDomainLock,
                        testTag = "toggle_domain_lock",
                    )
                    HorizontalDivider(color = BorderSubtle)
                    ShieldToggleRow(
                        title = "Ad Domain & CSS Filter",
                        subtitle = "Blocks ad networks and hides banner containers",
                        checked = settings.adBlockerEnabled,
                        onCheckedChange = onToggleAdBlocker,
                        testTag = "toggle_ad_blocker",
                    )
                    HorizontalDivider(color = BorderSubtle)
                    ShieldToggleRow(
                        title = "Anti-Adblock & Overlay Stripper",
                        subtitle = "Spoofs ad globals and removes click-jack traps",
                        checked = settings.antiAdblockBypassEnabled,
                        onCheckedChange = onToggleAntiAdblock,
                        testTag = "toggle_anti_adblock",
                    )
                    HorizontalDivider(color = BorderSubtle)
                    ShieldToggleRow(
                        title = "Pop-up & Scheme Blocker",
                        subtitle = "Stops window.open, intent://, and market:// jumps",
                        checked = settings.popupBlockerEnabled,
                        onCheckedChange = onTogglePopupBlocker,
                        testTag = "toggle_popup_blocker",
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "RECENT BLOCKED ATTEMPTS",
                    style = MaterialTheme.typography.labelMedium,
                    color = CyberCyan,
                )
                if (blockedEvents.isNotEmpty()) {
                    TextButton(
                        onClick = onClearLog,
                        modifier = Modifier.testTag("clear_blocked_log_button"),
                    ) {
                        Text("Reset", color = TextSecondary)
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            if (blockedEvents.isEmpty()) {
                Text(
                    text = "No blocked requests logged yet on this page.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted,
                    modifier = Modifier.padding(vertical = 12.dp),
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 200.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(blockedEvents) { event ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(SlateSurfaceElevated)
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val badgeColor = when (event.reason) {
                                BlockReason.OFF_DOMAIN_REDIRECT, BlockReason.EXTERNAL_SCHEME -> AmberWarn
                                else -> CrimsonBlock
                            }
                            Text(
                                text = event.reason.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = badgeColor,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(ShieldIndigo.copy(alpha = 0.35f))
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = event.url,
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ShieldToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = TextPrimary,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag),
        )
    }
}

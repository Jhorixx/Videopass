package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val StreamShieldDarkColorScheme = darkColorScheme(
    primary = ElectricBlue,
    onPrimary = TextPrimary,
    primaryContainer = ShieldIndigo,
    onPrimaryContainer = CyberCyan,
    secondary = CyberCyan,
    onSecondary = ObsidianBg,
    secondaryContainer = SlateSurfaceHighlight,
    onSecondaryContainer = TextPrimary,
    tertiary = EmeraldSafe,
    onTertiary = ObsidianBg,
    error = CrimsonBlock,
    onError = TextPrimary,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = SlateSurface,
    onSurface = TextPrimary,
    surfaceVariant = SlateSurfaceElevated,
    onSurfaceVariant = TextSecondary,
    outline = BorderSubtle,
)

@Composable
fun StreamShieldTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = StreamShieldDarkColorScheme,
        typography = StreamShieldTypography,
        content = content,
    )
}

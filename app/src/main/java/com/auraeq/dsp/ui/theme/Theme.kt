package com.auraeq.dsp.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val AuraDarkColorScheme = darkColorScheme(
    primary = AuraColors.AccentCrimson,
    onPrimary = AuraColors.TextPrimary,
    primaryContainer = AuraColors.AccentCrimsonMuted,
    onPrimaryContainer = AuraColors.TextPrimary,
    background = AuraColors.Background,
    onBackground = AuraColors.TextPrimary,
    surface = AuraColors.SurfaceCard,
    onSurface = AuraColors.TextPrimary,
    surfaceVariant = AuraColors.SurfaceElevated,
    onSurfaceVariant = AuraColors.TextSecondary,
    outline = AuraColors.BorderSubtle,
    outlineVariant = AuraColors.GridLine
)

@Composable
fun AuraEqTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AuraDarkColorScheme,
        typography = AuraTypography,
        content = content
    )
}

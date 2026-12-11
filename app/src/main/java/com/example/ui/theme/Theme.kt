package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColorScheme = darkColorScheme(
    primary = CyanElectric,
    onPrimary = BlueprintSlate950,
    primaryContainer = CyanTint,
    onPrimaryContainer = CyanElectric,
    secondary = AmberForge,
    onSecondary = BlueprintSlate950,
    secondaryContainer = AmberTint,
    onSecondaryContainer = AmberForge,
    tertiary = EmeraldValid,
    onTertiary = BlueprintSlate950,
    background = BlueprintSlate950,
    onBackground = DarkInk,
    surface = BlueprintSlate900,
    onSurface = DarkInk,
    surfaceVariant = BlueprintSlate800,
    onSurfaceVariant = DarkInkMuted,
    surfaceContainerHigh = BlueprintSlate700,
    outline = BlueprintBorderDark,
    error = CoralWarn,
    onError = BlueprintSlate950,
)

private val LightColorScheme = lightColorScheme(
    primary = CyanDeep,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCFFAFE),
    onPrimaryContainer = Color(0xFF083344),
    secondary = AmberDeep,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFEF3C7),
    onSecondaryContainer = Color(0xFF451A03),
    tertiary = Color(0xFF059669),
    onTertiary = Color.White,
    background = LightCanvas,
    onBackground = LightInk,
    surface = LightSurface,
    onSurface = LightInk,
    surfaceVariant = LightSurfaceAlt,
    onSurfaceVariant = LightInkMuted,
    surfaceContainerHigh = Color(0xFFDDE6F4),
    outline = LightOutline,
    error = Color(0xFFBE123C),
    onError = Color.White,
)

@Composable
fun UnityModAdvisorTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        content = content,
    )
}

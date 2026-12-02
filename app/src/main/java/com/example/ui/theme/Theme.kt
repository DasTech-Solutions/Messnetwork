package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val MeshDarkColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = NavyAbyss,
    primaryContainer = CyanContainer,
    onPrimaryContainer = ElectricCyan,
    secondary = SkyPulse,
    onSecondary = NavyAbyss,
    secondaryContainer = NavySurfaceElevated,
    onSecondaryContainer = TextPrimaryDark,
    tertiary = EmeraldLink,
    onTertiary = NavyAbyss,
    tertiaryContainer = EmeraldContainer,
    onTertiaryContainer = EmeraldLink,
    error = RoseAlert,
    onError = Color.White,
    errorContainer = RoseContainer,
    onErrorContainer = RoseAlert,
    background = NavyAbyss,
    onBackground = TextPrimaryDark,
    surface = NavyDeep,
    onSurface = TextPrimaryDark,
    surfaceVariant = NavySurface,
    onSurfaceVariant = TextSecondaryDark,
    surfaceContainerLowest = NavyAbyss,
    surfaceContainerLow = NavyDeep,
    surfaceContainer = NavySurface,
    surfaceContainerHigh = NavySurfaceElevated,
    surfaceContainerHighest = Color(0xFF1D355A),
    outline = NavyOutline,
    outlineVariant = NavyOutlineSubtle,
)

private val MeshLightColorScheme = lightColorScheme(
    primary = LightPrimary,
    onPrimary = Color.White,
    primaryContainer = LightPrimaryContainer,
    onPrimaryContainer = NavyAbyss,
    secondary = LightSecondary,
    onSecondary = Color.White,
    secondaryContainer = LightSurfaceVariant,
    onSecondaryContainer = LightTextPrimary,
    tertiary = EmeraldLink,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFD1FAE5),
    onTertiaryContainer = Color(0xFF065F46),
    error = RoseAlert,
    onError = Color.White,
    errorContainer = Color(0xFFFFE4E6),
    onErrorContainer = Color(0xFF9F1239),
    background = LightCanvas,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightTextSecondary,
    outline = LightOutline,
    outlineVariant = Color(0xFFE2E8F0),
)

@Composable
fun MeshConnectTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) MeshDarkColorScheme else MeshLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content,
    )
}

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = true,
    @Suppress("UNUSED_PARAMETER") dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    MeshConnectTheme(darkTheme = darkTheme, content = content)
}

package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val KotoDarkColorScheme = darkColorScheme(
    primary = VinylAmber,
    onPrimary = Color(0xFF140D00),
    primaryContainer = Color(0xFF2C2210),
    onPrimaryContainer = Color(0xFFFFDF9E),
    secondary = StudioCyan,
    onSecondary = Color(0xFF002438),
    secondaryContainer = Color(0xFF1B2732),
    onSecondaryContainer = Color(0xFFBFEAFF),
    tertiary = OstCoral,
    onTertiary = Color(0xFF3E0013),
    tertiaryContainer = Color(0xFF3A1A25),
    onTertiaryContainer = Color(0xFFFFD9DF),
    background = ObsidianBg,
    onBackground = DarkTextPrimary,
    surface = SlateSurface,
    onSurface = DarkTextPrimary,
    surfaceVariant = SlateSurfaceElevated,
    onSurfaceVariant = DarkTextSecondary,
    surfaceContainerHigh = SlateSurfaceHighest,
    outline = HairlineDivider,
    error = Color(0xFFEF4444),
    onError = Color.White
)

private val KotoLightColorScheme = lightColorScheme(
    primary = VinylAmberDark,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE5B8),
    onPrimaryContainer = Color(0xFF382000),
    secondary = Color(0xFF0284C7),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD6F0FF),
    onSecondaryContainer = Color(0xFF002A42),
    tertiary = Color(0xFFE11D48),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFE0E6),
    onTertiaryContainer = Color(0xFF4C0519),
    background = InkLightBg,
    onBackground = InkTextDark,
    surface = InkLightSurface,
    onSurface = InkTextDark,
    surfaceVariant = InkLightSurfaceVar,
    onSurfaceVariant = InkTextMuted,
    outline = Color(0xFFD1D5DB),
    error = Color(0xFFDC2626),
    onError = Color.White
)

@Composable
fun KotoNoteTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) KotoDarkColorScheme else KotoLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = KotoNoteTypography,
        content = content
    )
}

package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val KotoDarkColorScheme = darkColorScheme(
    primary = VinylAmber,
    onPrimary = NocturneOnAccent,
    primaryContainer = Color(0xFF152F22),          // accent à 14 % sur la surface
    onPrimaryContainer = ConfidenceMint,
    secondary = StudioCyan,
    onSecondary = Color(0xFF04202F),
    secondaryContainer = Color(0xFF152F22),        // sélection = accent (un seul accent, comme Downtify)
    onSecondaryContainer = ConfidenceMint,
    tertiary = OstCoral,
    onTertiary = Color(0xFF3A0F0A),
    tertiaryContainer = Color(0xFF3A1E1B),
    onTertiaryContainer = Color(0xFFFFD9D4),
    background = ObsidianBg,
    onBackground = DarkTextPrimary,
    surface = SlateSurface,
    onSurface = DarkTextPrimary,
    surfaceVariant = SlateSurfaceElevated,
    onSurfaceVariant = DarkTextSecondary,
    surfaceTint = VinylAmber,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = Color(0xFF0F1012),       // --c-side
    surfaceContainer = SlateSurface,
    surfaceContainerHigh = SlateSurfaceElevated,
    surfaceContainerHighest = SlateSurfaceHighest,
    inverseSurface = DarkTextPrimary,
    inverseOnSurface = ObsidianBg,
    inversePrimary = VinylAmberDark,
    outline = HairlineDivider,
    outlineVariant = Color(0xFF1F2025),            // --c-line-2
    error = NocturneDanger,
    onError = Color(0xFF2A0A0A)
)

private val KotoLightColorScheme = lightColorScheme(
    primary = VinylAmberDark,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD5F3E1),
    onPrimaryContainer = Color(0xFF053D1D),
    secondary = Color(0xFF12628F),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD5F3E1),
    onSecondaryContainer = Color(0xFF053D1D),
    tertiary = Color(0xFFA82014),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFDAD5),
    onTertiaryContainer = Color(0xFF410804),
    background = InkLightBg,
    onBackground = InkTextDark,
    surface = InkLightSurface,
    onSurface = InkTextDark,
    surfaceVariant = InkLightSurfaceVar,
    onSurfaceVariant = InkTextMuted,
    surfaceTint = VinylAmberDark,
    surfaceContainerLowest = InkLightSurface,
    surfaceContainerLow = InkLightBg,
    surfaceContainer = InkLightSurface,
    surfaceContainerHigh = InkLightSurfaceVar,
    surfaceContainerHighest = Color(0xFFE4E7EB),
    outline = Color(0xFFD8DCE1),
    outlineVariant = Color(0xFFE6E8EB),
    error = Color(0xFFD0393A),
    onError = Color.White
)

/** Gris Nocturne : la même mise en page sur des gris moyens, pour les longues sessions (texte > 4,5:1). */
private val KotoGreyColorScheme = darkColorScheme(
    primary = Color(0xFF2BD468),
    onPrimary = NocturneOnAccent,
    primaryContainer = Color(0xFF2F4A3B),
    onPrimaryContainer = Color(0xFF52DE8B),
    secondary = Color(0xFF6CC6F6),
    onSecondary = Color(0xFF04202F),
    secondaryContainer = Color(0xFF2F4A3B),
    onSecondaryContainer = Color(0xFF52DE8B),
    tertiary = Color(0xFFFF8A7D),
    onTertiary = Color(0xFF3A0F0A),
    tertiaryContainer = Color(0xFF55403F),
    onTertiaryContainer = Color(0xFFFFD9D4),
    background = Color(0xFF2B2D31),
    onBackground = Color(0xFFE0E1E4),
    surface = Color(0xFF313338),
    onSurface = Color(0xFFE0E1E4),
    surfaceVariant = Color(0xFF383A40),
    onSurfaceVariant = Color(0xFF9A9DA4),
    surfaceTint = Color(0xFF2BD468),
    surfaceContainerLowest = Color(0xFF2B2D31),
    surfaceContainerLow = Color(0xFF26282C),
    surfaceContainer = Color(0xFF313338),
    surfaceContainerHigh = Color(0xFF383A40),
    surfaceContainerHighest = Color(0xFF43454B),
    inverseSurface = Color(0xFFE0E1E4),
    inverseOnSurface = Color(0xFF2B2D31),
    inversePrimary = VinylAmberDark,
    outline = Color(0xFF45474D),
    outlineVariant = Color(0xFF3B3D43),
    error = Color(0xFFF47F7F),
    onError = Color(0xFF2A0A0A)
)

/** Thème choisi : sombre (défaut), gris ou clair. Persisté dans les préférences, lu par [KotoNoteTheme]. */
enum class KotoThemeMode(val label: String) {
    DARK("Sombre"), GREY("Gris"), LIGHT("Clair");
    val isDark: Boolean get() = this != LIGHT
}

object ThemeState {
    private const val PREFS = "kotonote_ui"
    private const val KEY = "theme_mode"
    var mode by mutableStateOf(KotoThemeMode.DARK)
        private set

    fun load(context: Context) {
        val saved = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
        mode = runCatching { KotoThemeMode.valueOf(saved.orEmpty()) }.getOrDefault(KotoThemeMode.DARK)
    }

    fun set(context: Context, newMode: KotoThemeMode) {
        mode = newMode
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, newMode.name).apply()
    }
}

/** Rayons Nocturne : contrôle 10, pochette 12, panneau 18 ; feuilles et dialogues un cran au-dessus. */
val KotoShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),   // --radius-control
    medium = RoundedCornerShape(12.dp),  // --radius-cover
    large = RoundedCornerShape(18.dp),   // --radius-panel
    extraLarge = RoundedCornerShape(26.dp)
)

@Composable
fun KotoNoteTheme(
    mode: KotoThemeMode = ThemeState.mode,
    content: @Composable () -> Unit
) {
    val colorScheme = when (mode) {
        KotoThemeMode.DARK -> KotoDarkColorScheme
        KotoThemeMode.GREY -> KotoGreyColorScheme
        KotoThemeMode.LIGHT -> KotoLightColorScheme
    }
    MaterialTheme(
        colorScheme = colorScheme,
        typography = KotoNoteTypography,
        shapes = KotoShapes,
        content = content
    )
}

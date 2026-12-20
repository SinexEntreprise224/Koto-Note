package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// ── KotoNote « Nocturne » ────────────────────────────────────────────────
// Reprend le système de design de Downtify 3.0 : fonds quasi noirs neutres (OLED), traits fins,
// un seul accent vert, et des teintes de source (bleu, corail, ambre) réservées aux catégories.
// Les noms historiques sont conservés pour ne pas casser les écrans existants ; seules les valeurs changent.
val ObsidianBg = Color(0xFF0B0C0E)            // --c-bg
val SlateSurface = Color(0xFF141518)          // --c-surface
val SlateSurfaceElevated = Color(0xFF1A1B1F)  // --c-surface-2
val SlateSurfaceHighest = Color(0xFF25262B)   // --c-raised
val HairlineDivider = Color(0xFF26272C)       // --c-line-3

/** Accent principal (historiquement « ambre », puis violet) : le vert Nocturne. */
val VinylAmber = Color(0xFF1AD05C)            // --c-accent
val VinylAmberDark = Color(0xFF0E9F48)        // accent du thème clair
val StudioCyan = Color(0xFF5FC0F5)            // --c-src-slskd
val OstCoral = Color(0xFFFF7A6B)              // --c-src-yt
val ConfidenceMint = Color(0xFF48DD87)        // --c-accent-hi
val WarningGold = Color(0xFFE8B04B)           // --c-warn

val InkLightBg = Color(0xFFF6F7F8)
val InkLightSurface = Color(0xFFFFFFFF)
val InkLightSurfaceVar = Color(0xFFEEF0F2)
val InkTextDark = Color(0xFF0E0F11)
val InkTextMuted = Color(0xFF5E636C)
val DarkTextPrimary = Color(0xFFECEDEF)       // --c-text
val DarkTextSecondary = Color(0xFF8B8F98)     // --c-muted
val DarkTextFaint = Color(0xFF5D616A)         // --c-faint

val NocturneDanger = Color(0xFFF26D6D)
val NocturneOnAccent = Color(0xFF04140A)

/** Dégradés de marque : Nocturne est plat, le dégradé reste très discret (accent → accent clair). */
val AuroraStart = Color(0xFF1AD05C)
val AuroraEnd = Color(0xFF48DD87)

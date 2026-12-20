package com.example.ui.theme

import androidx.compose.animation.core.CubicBezierEasing

/**
 * Mouvement Nocturne (Downtify) : ce qui arrive freine doucement, ce qui part accélère,
 * ce qui change sans quitter l'écran va et vient. Jamais l'easing « ease » par défaut.
 */
object KotoMotion {
    val EaseOutSoft = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
    val EaseInSoft = CubicBezierEasing(0.55f, 0f, 1f, 0.45f)
    val EaseInOutSoft = CubicBezierEasing(0.65f, 0f, 0.35f, 1f)
    /** Feuille qui glisse depuis un bord (courbe iOS). */
    val EaseDrawer = CubicBezierEasing(0.32f, 0.72f, 0f, 1f)

    const val DurInstant = 100
    const val DurFast = 150
    const val DurBase = 200
    const val DurSlow = 300
    const val DurSheet = 420
}

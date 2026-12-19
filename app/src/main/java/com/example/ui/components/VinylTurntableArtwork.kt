package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.local.TrackEntity
import com.example.domain.model.RecognitionMode
import com.example.ui.theme.OstCoral
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.VinylAmber
import kotlin.math.PI
import kotlin.math.sin

/**
 * Platine vinyle animée avec pochette réactive :
 * - Rotation continue fluide à inertie (ralentit et s'arrête sans saut d'angle à la pause).
 * - Sillons réalistes dessinés sur Canvas + reflet lumineux fixe.
 * - Halo d'ambiance respirant teinté selon la catégorie du morceau.
 * - Bras de lecture articulé qui se pose sur le disque pendant la lecture.
 * - Réaction tactile (pression, inclinaison au balayage, élévation dynamique).
 */
@Composable
fun VinylTurntableArtwork(
    track: TrackEntity,
    isPlaying: Boolean,
    playbackSpeed: Float = 1.0f,
    swipeOffsetX: Float = 0f,
    swipeThresholdPx: Float = 200f,
    size: Dp = 264.dp,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val accentColor = when (track.recognitionMode) {
        RecognitionMode.ANIME -> StudioCyan
        RecognitionMode.CLASSIC_MUSIC -> VinylAmber
        RecognitionMode.OST -> OstCoral
    }

    val surfaceTone = MaterialTheme.colorScheme.surfaceContainerHigh
    val discBaseColor = MaterialTheme.colorScheme.surfaceContainerLowest
    val discRimColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)
    val grooveColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
    val sheenColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f)
    val armColor = MaterialTheme.colorScheme.onSurfaceVariant
    val armHighlight = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)

    // Persistent angular state & velocity so pausing decelerates naturally without snapping back to 0°
    var rotationDeg by remember(track.id) { mutableFloatStateOf(0f) }
    var angularVelocity by remember(track.id) { mutableFloatStateOf(if (isPlaying) 30f else 0f) }
    var breathPhase by remember(track.id) { mutableFloatStateOf(0f) }

    LaunchedEffect(track.id, isPlaying, playbackSpeed) {
        val targetVelocity = if (isPlaying) {
            (30f * playbackSpeed.coerceIn(0.6f, 1.8f))
        } else {
            0f
        }
        var lastNanos = 0L
        while (isPlaying || angularVelocity > 0.25f) {
            withInfiniteAnimationFrameNanos { frameNanos ->
                if (lastNanos != 0L) {
                    val dt = ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    val smoothing = (dt * if (isPlaying) 4.2f else 2.8f).coerceIn(0f, 1f)
                    angularVelocity += (targetVelocity - angularVelocity) * smoothing
                    rotationDeg = (rotationDeg + angularVelocity * dt) % 360f
                    if (isPlaying) {
                        breathPhase = (breathPhase + dt * 1.9f) % (2f * PI.toFloat())
                    }
                }
                lastNanos = frameNanos
            }
        }
        angularVelocity = 0f
    }

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val reactiveScale by animateFloatAsState(
        targetValue = when {
            isPressed -> 0.94f
            isPlaying -> 1.0f
            else -> 0.93f
        },
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "vinyl_reactive_scale"
    )

    val reactiveElevation by animateDpAsState(
        targetValue = if (isPlaying) 22.dp else 8.dp,
        animationSpec = tween(durationMillis = 360),
        label = "vinyl_reactive_elevation"
    )

    val glowAlpha by animateFloatAsState(
        targetValue = if (isPlaying) 0.34f else 0.09f,
        animationSpec = tween(durationMillis = 420),
        label = "vinyl_glow_alpha"
    )

    val tonearmAngle by animateFloatAsState(
        targetValue = if (isPlaying) 24f else 0f,
        animationSpec = spring(
            dampingRatio = 0.78f,
            stiffness = Spring.StiffnessLow
        ),
        label = "vinyl_tonearm_angle"
    )

    val normalizedDrag = (swipeOffsetX / swipeThresholdPx.coerceAtLeast(1f)).coerceIn(-1.2f, 1.2f)
    val swipeTiltDeg = normalizedDrag * 7f
    val labelSize = size * 0.50f
    val spindleSize = size * 0.068f

    Box(
        modifier = modifier
            .size(size)
            .semantics(mergeDescendants = true) {
                contentDescription = if (isPlaying) {
                    "Vinyle en rotation pour ${track.title}"
                } else {
                    "Pochette vinyle en pause pour ${track.title}"
                }
            }
            .testTag("player_vinyl_artwork")
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        onClick = onClick
                    )
                } else {
                    Modifier
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        // Reactive ambient breathing glow beneath the record
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val pulse = if (isPlaying) 1f + (sin(breathPhase) * 0.04f) else 0.94f
                    scaleX = pulse * reactiveScale
                    scaleY = pulse * reactiveScale
                }
        ) {
            val radius = this.size.minDimension * 0.52f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        accentColor.copy(alpha = glowAlpha),
                        accentColor.copy(alpha = glowAlpha * 0.35f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = radius
                ),
                radius = radius,
                center = center
            )
        }

        // Main rotating vinyl record + circular reactive album art label
        Box(
            modifier = Modifier
                .size(size * 0.90f)
                .graphicsLayer {
                    val breath = if (isPlaying) 1f + (sin(breathPhase) * 0.012f) else 1f
                    scaleX = reactiveScale * breath
                    scaleY = reactiveScale * breath
                    rotationZ = swipeTiltDeg
                }
                .shadow(
                    elevation = reactiveElevation,
                    shape = CircleShape,
                    ambientColor = accentColor.copy(alpha = 0.45f),
                    spotColor = accentColor.copy(alpha = 0.55f)
                )
                .clip(CircleShape)
                .background(discBaseColor)
                .testTag("player_vinyl_disc"),
            contentAlignment = Alignment.Center
        ) {
            // Spinning vinyl grooves + rotating label artwork
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { rotationZ = rotationDeg },
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val outerRadius = this.size.minDimension / 2f
                    // Subtle metallic rim
                    drawCircle(
                        color = discRimColor,
                        radius = outerRadius - 2f,
                        style = Stroke(width = 2.5f)
                    )
                    // Concentric record grooves
                    val grooveFractions = listOf(0.95f, 0.90f, 0.85f, 0.80f, 0.75f, 0.70f, 0.65f, 0.60f)
                    grooveFractions.forEachIndexed { idx, frac ->
                        drawCircle(
                            color = grooveColor.copy(alpha = if (idx % 2 == 0) 0.14f else 0.06f),
                            radius = outerRadius * frac,
                            style = Stroke(width = if (idx % 3 == 0) 1.6f else 1.0f)
                        )
                    }
                    // Accent track ring just outside the label
                    drawCircle(
                        color = accentColor.copy(alpha = 0.28f),
                        radius = outerRadius * 0.57f,
                        style = Stroke(width = 2.4f)
                    )
                }

                // Circular reactive cover art acting as the vinyl center label
                TrackCoverArt(
                    track = track,
                    size = labelSize,
                    cornerRadius = labelSize / 2f,
                    modifier = Modifier.clip(CircleShape)
                )

                // Inner center spindle ring
                Box(
                    modifier = Modifier
                        .size(spindleSize)
                        .clip(CircleShape)
                        .background(surfaceTone.copy(alpha = 0.95f)),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(spindleSize * 0.42f)
                            .clip(CircleShape)
                            .background(discBaseColor)
                    )
                }
            }

            // Fixed studio light specular sheen across the grooves
            Canvas(modifier = Modifier.fillMaxSize()) {
                val r = this.size.minDimension / 2f
                drawCircle(
                    brush = Brush.sweepGradient(
                        0.0f to Color.Transparent,
                        0.08f to sheenColor,
                        0.16f to Color.Transparent,
                        0.50f to Color.Transparent,
                        0.58f to sheenColor.copy(alpha = 0.11f),
                        0.66f to Color.Transparent,
                        1.0f to Color.Transparent
                    ),
                    radius = r
                )
            }
        }

        // Sleek pivoted turntable tonearm in top-right corner
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset(x = (-6).dp, y = 4.dp)
                .size(width = size * 0.26f, height = size * 0.48f)
                .graphicsLayer {
                    transformOrigin = TransformOrigin(0.76f, 0.10f)
                    rotationZ = tonearmAngle
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val pivot = Offset(this.size.width * 0.76f, this.size.height * 0.10f)
                val elbow = Offset(this.size.width * 0.56f, this.size.height * 0.62f)
                val tip = Offset(this.size.width * 0.22f, this.size.height * 0.86f)

                // Pivot base housing
                drawCircle(
                    color = surfaceTone,
                    radius = 12.dp.toPx(),
                    center = pivot
                )
                drawCircle(
                    color = armHighlight,
                    radius = 5.5.dp.toPx(),
                    center = pivot
                )
                // Main arm shaft
                drawLine(
                    color = armColor,
                    start = pivot,
                    end = elbow,
                    strokeWidth = 3.2.dp.toPx(),
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = armHighlight,
                    start = elbow,
                    end = tip,
                    strokeWidth = 2.8.dp.toPx(),
                    cap = StrokeCap.Round
                )
                // Cartridge head shell
                drawRect(
                    color = accentColor.copy(alpha = if (isPlaying) 0.95f else 0.55f),
                    topLeft = Offset(tip.x - 5.dp.toPx(), tip.y - 4.dp.toPx()),
                    size = Size(10.dp.toPx(), 13.dp.toPx())
                )
            }
        }

        // Tiny mode status edge glint when paused to emphasize vinyl sleeve stop
        if (!isPlaying) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .size(width = 36.dp, height = 3.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(accentColor.copy(alpha = 0.45f))
            )
        }
    }
}

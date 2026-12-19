package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.LrcLine
import com.example.domain.model.LrcWord
import com.example.domain.model.LyricsAlignment
import com.example.domain.model.LyricsAppearanceConfig
import com.example.domain.model.LyricsFontPreset
import com.example.domain.model.LyricsHighlightStyle
import com.example.ui.theme.CaveatFontFamily
import com.example.ui.theme.JakartaFontFamily
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LoraFontFamily
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.SpaceGroteskFamily
import com.example.ui.theme.VinylAmber
import kotlinx.coroutines.delay

private val SPLIT_WHITESPACE_REGEX = Regex("\\s+")

fun LyricsFontPreset.toFontFamily(): FontFamily = when (this) {
    LyricsFontPreset.MODERNE -> OutfitFontFamily
    LyricsFontPreset.EDITORIAL -> LoraFontFamily
    LyricsFontPreset.TECHNIQUE -> SpaceGroteskFamily
    LyricsFontPreset.MANUSCRITE -> CaveatFontFamily
    LyricsFontPreset.CLAIRE -> JakartaFontFamily
    LyricsFontPreset.MONOSPACE -> JetBrainsMonoFamily
}

private fun resolveLineWords(line: LrcLine, nextLineTimestampMs: Long?): List<LrcWord> {
    if (line.words.isNotEmpty()) return line.words
    val tokens = line.text.trim().split(SPLIT_WHITESPACE_REGEX).filter { it.isNotEmpty() }
    if (tokens.isEmpty()) return emptyList()
    val startMs = line.timestampMs.coerceAtLeast(0L)
    val endMs = (line.endTimestampMs ?: nextLineTimestampMs ?: (startMs + (tokens.size * 450L).coerceIn(1800L, 5200L)))
        .coerceAtLeast(startMs + tokens.size * 120L)
    val totalWeight = tokens.sumOf { it.length.coerceAtLeast(1) }.coerceAtLeast(1)
    val totalSpan = (endMs - startMs).coerceAtLeast(tokens.size * 100L)
    var cursor = startMs
    return tokens.mapIndexed { idx, token ->
        val share = if (idx == tokens.lastIndex) {
            (endMs - cursor).coerceAtLeast(80L)
        } else {
            ((totalSpan * token.length.coerceAtLeast(1)) / totalWeight.toFloat()).toLong().coerceAtLeast(80L)
        }
        val wStart = cursor
        val wEnd = (wStart + share).coerceAtMost(endMs).coerceAtLeast(wStart + 60L)
        cursor = wEnd
        LrcWord(startMs = wStart, endMs = wEnd, text = token)
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun SmoothKaraokeLyricLine(
    line: LrcLine,
    nextLineTimestampMs: Long?,
    positionMs: Long,
    isActive: Boolean,
    isPast: Boolean,
    appearance: LyricsAppearanceConfig,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val fontFamily = remember(appearance.fontPreset) { appearance.fontPreset.toFontFamily() }
    val fontSize = appearance.fontSizeSp.coerceIn(14f, 32f).sp
    val lineHeight = (appearance.fontSizeSp.coerceIn(14f, 32f) * appearance.lineSpacingMultiplier.coerceIn(1.05f, 1.9f)).sp
    val fontWeight = if (appearance.isBold && isActive) {
        FontWeight.Bold
    } else if (appearance.isBold) {
        FontWeight.SemiBold
    } else if (isActive) {
        FontWeight.Medium
    } else {
        FontWeight.Normal
    }

    val activeColor = MaterialTheme.colorScheme.primary
    val upcomingColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.56f)
    val pastColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
    val lineAlign = if (appearance.alignment == LyricsAlignment.CENTER) TextAlign.Center else TextAlign.Start
    val flowHorizArrangement = if (appearance.alignment == LyricsAlignment.CENTER) {
        Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
    } else {
        Arrangement.spacedBy(6.dp, Alignment.Start)
    }

    val containerBg = if (isActive && appearance.highlightStyle == LyricsHighlightStyle.GLOW_PULSE) {
        activeColor.copy(alpha = 0.10f)
    } else {
        Color.Transparent
    }

    val words = remember(line, nextLineTimestampMs) {
        resolveLineWords(line, nextLineTimestampMs)
    }

    val inactiveOrStaticStyle = remember(fontFamily, appearance.fontSizeSp, lineHeight, fontWeight, isActive, isPast, activeColor, pastColor, upcomingColor, lineAlign) {
        TextStyle(
            fontFamily = fontFamily,
            fontSize = if (isActive) fontSize else (appearance.fontSizeSp * 0.90f).coerceIn(13f, 28f).sp,
            lineHeight = lineHeight,
            fontWeight = fontWeight,
            color = when {
                isActive -> activeColor
                isPast -> pastColor
                else -> upcomingColor
            },
            textAlign = lineAlign
        )
    }

    val upcomingWordStyle = remember(fontFamily, fontSize, lineHeight, fontWeight, upcomingColor) {
        TextStyle(
            fontFamily = fontFamily,
            fontSize = fontSize,
            lineHeight = lineHeight,
            fontWeight = fontWeight,
            color = upcomingColor
        )
    }
    val completedWordStyle = remember(fontFamily, fontSize, lineHeight, fontWeight, activeColor) {
        TextStyle(
            fontFamily = fontFamily,
            fontSize = fontSize,
            lineHeight = lineHeight,
            fontWeight = fontWeight,
            color = activeColor
        )
    }
    val completedGlowWordStyle = remember(fontFamily, fontSize, lineHeight, fontWeight, activeColor) {
        TextStyle(
            fontFamily = fontFamily,
            fontSize = fontSize,
            lineHeight = lineHeight,
            fontWeight = fontWeight,
            color = activeColor,
            shadow = Shadow(color = VinylAmber.copy(alpha = 0.4f), blurRadius = 16f)
        )
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(containerBg)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        if (!isActive || words.isEmpty()) {
            Text(
                text = line.text,
                style = inactiveOrStaticStyle,
                modifier = Modifier.fillMaxWidth()
            )
        } else {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = flowHorizArrangement,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                words.forEach { word ->
                    val span = (word.endMs - word.startMs).coerceAtLeast(80L)
                    val progress = ((positionMs - word.startMs).toFloat() / span.toFloat()).coerceIn(0f, 1f)
                    val wordStyle = when {
                        progress <= 0.01f -> upcomingWordStyle
                        progress >= 0.99f -> if (appearance.highlightStyle == LyricsHighlightStyle.GLOW_PULSE) {
                            completedGlowWordStyle
                        } else {
                            completedWordStyle
                        }
                        else -> when (appearance.highlightStyle) {
                            LyricsHighlightStyle.KARAOKE_FILL -> {
                                val edgeSoft = 0.08f
                                val p0 = (progress - edgeSoft).coerceIn(0f, 1f)
                                val p1 = (progress + edgeSoft).coerceIn(0f, 1f)
                                TextStyle(
                                    fontFamily = fontFamily,
                                    fontSize = fontSize,
                                    lineHeight = lineHeight,
                                    fontWeight = fontWeight,
                                    brush = Brush.horizontalGradient(
                                        0f to activeColor,
                                        p0 to activeColor,
                                        p1 to upcomingColor,
                                        1f to upcomingColor
                                    )
                                )
                            }
                            LyricsHighlightStyle.GLOW_PULSE -> {
                                TextStyle(
                                    fontFamily = fontFamily,
                                    fontSize = fontSize,
                                    lineHeight = lineHeight,
                                    fontWeight = fontWeight,
                                    color = lerp(upcomingColor, activeColor, progress),
                                    shadow = Shadow(color = VinylAmber.copy(alpha = 0.72f), blurRadius = 16f)
                                )
                            }
                            LyricsHighlightStyle.MINIMAL_FOCUS -> {
                                TextStyle(
                                    fontFamily = fontFamily,
                                    fontSize = fontSize,
                                    lineHeight = lineHeight,
                                    fontWeight = fontWeight,
                                    color = lerp(upcomingColor, activeColor, progress)
                                )
                            }
                        }
                    }

                    Text(
                        text = word.text,
                        style = wordStyle
                    )
                }
            }
        }
    }
}

@Composable
fun LyricsAppearanceEditor(
    config: LyricsAppearanceConfig,
    onUpdate: (LyricsAppearanceConfig) -> Unit,
    showLivePreview: Boolean = true,
    testTagPrefix: String = "lyrics_style",
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (showLivePreview) {
            var previewPos by remember { mutableLongStateOf(0L) }
            LaunchedEffect(Unit) {
                while (true) {
                    delay(50L)
                    previewPos = (previewPos + 50L) % 3400L
                }
            }
            val sampleLine = remember {
                LrcLine(
                    timestampMs = 0L,
                    text = "Animation karaoké fluide mot par mot",
                    endTimestampMs = 3000L,
                    words = listOf(
                        LrcWord(0L, 550L, "Animation"),
                        LrcWord(550L, 1200L, "karaoké"),
                        LrcWord(1200L, 1750L, "fluide"),
                        LrcWord(1750L, 2150L, "mot"),
                        LrcWord(2150L, 2500L, "par"),
                        LrcWord(2500L, 3000L, "mot")
                    )
                )
            }
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(modifier = Modifier.padding(vertical = 8.dp)) {
                    SmoothKaraokeLyricLine(
                        line = sampleLine,
                        nextLineTimestampMs = 3400L,
                        positionMs = previewPos,
                        isActive = true,
                        isPast = false,
                        appearance = config,
                        onClick = {}
                    )
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Police des paroles", style = MaterialTheme.typography.labelLarge)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(LyricsFontPreset.entries) { preset ->
                    FilterChip(
                        selected = config.fontPreset == preset,
                        onClick = { onUpdate(config.copy(fontPreset = preset)) },
                        label = {
                            Text(
                                text = preset.labelFr,
                                fontFamily = preset.toFontFamily(),
                                maxLines = 1
                            )
                        },
                        modifier = Modifier.testTag("${testTagPrefix}_font_${preset.name.lowercase()}")
                    )
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Effet karaoké", style = MaterialTheme.typography.labelLarge)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(LyricsHighlightStyle.entries) { style ->
                    FilterChip(
                        selected = config.highlightStyle == style,
                        onClick = { onUpdate(config.copy(highlightStyle = style)) },
                        label = { Text(style.labelFr, maxLines = 1) },
                        modifier = Modifier.testTag("${testTagPrefix}_effect_${style.name.lowercase()}")
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LyricsAlignment.entries.forEach { align ->
                FilterChip(
                    selected = config.alignment == align,
                    onClick = { onUpdate(config.copy(alignment = align)) },
                    label = { Text(align.labelFr, maxLines = 1) },
                    modifier = Modifier.testTag("${testTagPrefix}_align_${align.name.lowercase()}")
                )
            }
            Spacer(Modifier.weight(1f))
            Text("Gras", style = MaterialTheme.typography.bodyMedium)
            Switch(
                checked = config.isBold,
                onCheckedChange = { onUpdate(config.copy(isBold = it)) },
                modifier = Modifier.testTag("${testTagPrefix}_bold_switch")
            )
        }

        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Taille du texte", style = MaterialTheme.typography.bodyMedium)
                Text("${config.fontSizeSp.toInt()} sp", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            }
            Slider(
                value = config.fontSizeSp.coerceIn(14f, 30f),
                onValueChange = { onUpdate(config.copy(fontSizeSp = it)) },
                valueRange = 14f..30f,
                modifier = Modifier.testTag("${testTagPrefix}_size_slider")
            )
        }

        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Espacement des lignes", style = MaterialTheme.typography.bodyMedium)
                Text("${"%.2f".format(config.lineSpacingMultiplier)}×", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            }
            Slider(
                value = config.lineSpacingMultiplier.coerceIn(1.05f, 1.85f),
                onValueChange = { onUpdate(config.copy(lineSpacingMultiplier = it)) },
                valueRange = 1.05f..1.85f,
                modifier = Modifier.testTag("${testTagPrefix}_spacing_slider")
            )
        }
    }
}

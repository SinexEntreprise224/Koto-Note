package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.TrackEntity
import com.example.domain.discover.DiscoverEngine
import com.example.ui.components.AlbumGridCard
import com.example.ui.components.NocturneCard
import com.example.ui.components.SectionHeader
import com.example.ui.theme.SoraFontFamily
import java.util.Calendar

private fun greeting(): String {
    val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    return when {
        h < 5 -> "Bonne nuit"
        h < 12 -> "Bonjour"
        h < 18 -> "Bon après-midi"
        else -> "Bonsoir"
    }
}

/** Accueil façon Downtify : salutation, actions rapides, état de l'identification, grille « Ajoutés récemment ». */
@Composable
fun HomeScreen(
    tracks: List<TrackEntity>,
    reviewCount: Int,
    onPlayTracks: (List<TrackEntity>, Int) -> Unit,
    onOpenLibrary: () -> Unit,
    onOpenIdentify: () -> Unit,
    onOpenDiscover: () -> Unit,
    modifier: Modifier = Modifier
) {
    val recent = remember(tracks) { tracks.sortedByDescending { it.addedAt }.take(8) }
    val replayed = remember(tracks) {
        tracks.filter { it.lastPlayedAt > 0L }.sortedByDescending { it.lastPlayedAt }.take(12)
    }
    val artistCount = remember(tracks) { tracks.map { it.artist.trim().lowercase() }.filter { it.isNotEmpty() }.distinct().size }
    val totalBytes = remember(tracks) { tracks.sumOf { it.sizeBytes } }
    val neverPlayed = remember(tracks) { tracks.count { it.playCount == 0 } }
    val identifiedRatio = if (tracks.isEmpty()) 1f else (1f - reviewCount.toFloat() / tracks.size).coerceIn(0f, 1f)

    LazyColumn(
        modifier = modifier.fillMaxSize().testTag("home_screen"),
        contentPadding = PaddingValues(bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        item {
            HeroCard(
                greeting = greeting(),
                lines = listOf(
                    HeroLine(MaterialTheme.colorScheme.primary, "${tracks.size} morceaux · $artistCount artistes · ${DiscoverEngine.formatBytes(totalBytes)}", onOpenLibrary),
                    HeroLine(Color(0xFFE8B04B), "$reviewCount morceaux à identifier", onOpenIdentify),
                    HeroLine(Color(0xFF5FC0F5), "$neverPlayed jamais écoutés", onOpenDiscover)
                ),
                onPlayAll = { if (tracks.isNotEmpty()) onPlayTracks(tracks, 0) },
                onShuffle = { if (tracks.isNotEmpty()) onPlayTracks(tracks.shuffled(), 0) }
            )
        }

        if (tracks.isNotEmpty()) {
            item {
                NocturneCard(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    onClick = onOpenIdentify
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.AutoAwesome, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "Identification",
                            fontFamily = SoraFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            "${(identifiedRatio * 100).toInt()} %",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    LinearProgressIndicator(
                        progress = { identifiedRatio },
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        if (reviewCount == 0) "Tout est identifié."
                        else "$reviewCount morceaux attendent une identification (reconnaissance en arrière-plan pendant la veille).",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (replayed.isNotEmpty()) {
            item { SectionHeader("Réécoutés") }
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(replayed, key = { it.id }) { t ->
                        AlbumGridCard(
                            track = t,
                            modifier = Modifier.width(140.dp),
                            onClick = { onPlayTracks(replayed, replayed.indexOf(t)) }
                        )
                    }
                }
            }
        }

        if (recent.isNotEmpty()) {
            item { SectionHeader("Ajoutés récemment", actionLabel = "Tout voir", onAction = onOpenLibrary) }
            val rows = recent.chunked(2)
            items(rows.size, key = { "recent_row_$it" }) { r ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    rows[r].forEach { t ->
                        AlbumGridCard(
                            track = t,
                            modifier = Modifier.weight(1f),
                            onClick = { onPlayTracks(recent, recent.indexOf(t)) }
                        )
                    }
                    if (rows[r].size == 1) Spacer(Modifier.weight(1f))
                }
                Spacer(Modifier.height(10.dp))
            }
        } else {
            item {
                Text(
                    "Aucun morceau pour l'instant. Autorise l'accès à tes fichiers audio et lance un scan depuis la bibliothèque.",
                    modifier = Modifier.padding(20.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private data class HeroLine(val dot: Color, val text: String, val onClick: () -> Unit)

@Composable
private fun HeroCard(
    greeting: String,
    lines: List<HeroLine>,
    onPlayAll: () -> Unit,
    onShuffle: () -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.8f)),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Box(
            modifier = Modifier.background(
                Brush.linearGradient(listOf(Color.Transparent, primary.copy(alpha = 0.16f)))
            )
        ) {
            Column(modifier = Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(
                    greeting,
                    fontFamily = SoraFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 34.sp,
                    lineHeight = 40.sp
                )
                Text(
                    "Écoute ta bibliothèque, ou termine l'identification des morceaux restants.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = onPlayAll,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).height(50.dp).testTag("home_play_all_btn"),
                        colors = ButtonDefaults.buttonColors(containerColor = primary, contentColor = MaterialTheme.colorScheme.onPrimary)
                    ) {
                        Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Tout lire", fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                    }
                    OutlinedButton(
                        onClick = onShuffle,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.weight(1f).height(50.dp).testTag("home_shuffle_btn")
                    ) {
                        Icon(Icons.Rounded.Shuffle, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Aléatoire", fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                    }
                }
                lines.forEach { line ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = line.onClick).padding(vertical = 2.dp)
                    ) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(line.dot))
                        Spacer(Modifier.width(10.dp))
                        Text(
                            line.text,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

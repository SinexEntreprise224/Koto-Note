package com.example.ui.screens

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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Size
import com.example.data.local.TrackEntity
import com.example.domain.model.ListeningStatsSummary
import com.example.domain.model.RankedStatItem
import com.example.domain.model.ScrollPositionState
import com.example.domain.model.WorkCategory
import com.example.ui.components.TrackCoverArt
import com.example.ui.components.rememberPersistedLazyListState
import java.io.File

@Composable
fun StatisticsScreen(
    stats: ListeningStatsSummary,
    onPlayTracks: (List<TrackEntity>, Int) -> Unit,
    onResetStats: () -> Unit = {},
    onOpenArtist: ((String) -> Unit)? = null,
    onOpenWork: ((String, WorkCategory?) -> Unit)? = null,
    savedScrollPositions: Map<String, ScrollPositionState> = emptyMap(),
    onSaveScroll: (String, Int, Int) -> Unit = { _, _, _ -> },
    modifier: Modifier = Modifier
) {
    // 0 = Top Titres, 1 = Top Œuvres, 2 = Top Artistes
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var confirmReset by remember { mutableStateOf(false) }
    val listState = rememberPersistedLazyListState(
        scrollKey = "stats_list",
        savedPositions = savedScrollPositions,
        itemCount = stats.topTracks.size + stats.topWorks.size + stats.topArtists.size + 3,
        onSaveScroll = onSaveScroll
    )

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize().testTag("stats_list"),
        contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("stats_summary_card")
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoGraph,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Activité d'écoute", style = MaterialTheme.typography.titleLarge)
                            Text(
                                "Comptabilisé après 30 s ou 50 % d'un morceau",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        StatMetricTile(
                            label = "Écoutes",
                            value = stats.totalPlays.toString(),
                            modifier = Modifier.weight(1f)
                        )
                        StatMetricTile(
                            label = "Temps total",
                            value = formatListeningDuration(stats.totalListeningMs),
                            modifier = Modifier.weight(1f)
                        )
                        StatMetricTile(
                            label = "Titres joués",
                            value = "${stats.playedTracksCount}/${stats.totalTracksCount}",
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (stats.totalPlays > 0) {
                        // Récap : cumul depuis le début (aucun historique par année n'est conservé)
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().testTag("stats_recap")
                        ) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Ton récap", style = MaterialTheme.typography.titleMedium)
                                stats.topTracks.firstOrNull()?.let {
                                    Text("Morceau n°1 : ${it.title} (${it.playCount} écoutes)", style = MaterialTheme.typography.bodyMedium)
                                }
                                stats.topArtists.firstOrNull()?.let {
                                    Text("Artiste n°1 : ${it.name} (${formatListeningDuration(it.totalListeningMs)})", style = MaterialTheme.typography.bodyMedium)
                                }
                                stats.topWorks.firstOrNull()?.let {
                                    Text("Œuvre n°1 : ${it.name} (${it.playCount} écoutes)", style = MaterialTheme.typography.bodyMedium)
                                }
                                if (stats.totalTracksCount > 0) {
                                    Text(
                                        "Tu as écouté ${stats.playedTracksCount * 100 / stats.totalTracksCount} % de ta bibliothèque.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    if (stats.totalPlays > 0 || stats.totalListeningMs > 0L) {
                        OutlinedButton(
                            onClick = { confirmReset = true },
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            ),
                            modifier = Modifier.testTag("stats_reset_btn")
                        ) {
                            Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Réinitialiser les statistiques")
                        }
                    }
                }
            }
        }

        item {
            val tabs = listOf("Top Titres", "Top Œuvres", "Top Artistes")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                tabs.forEachIndexed { idx, label ->
                    FilterChip(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        label = { Text(label) },
                        modifier = Modifier.testTag("stats_tab_$idx")
                    )
                }
            }
        }

        when (selectedTab) {
            0 -> {
                if (stats.topTracks.isEmpty()) {
                    item { EmptyStatsCard("Aucune écoute enregistrée pour l'instant. Lancez un morceau pour voir vos titres favoris apparaître ici.") }
                } else {
                    itemsIndexed(stats.topTracks, key = { _, t -> "top_t_${t.id}" }) { idx, track ->
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { onPlayTracks(stats.topTracks, idx) }
                                .testTag("stats_top_track_${track.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RankBadge(rank = idx + 1)
                                Spacer(Modifier.width(10.dp))
                                TrackCoverArt(track = track, size = 48.dp, cornerRadius = 10.dp)
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = track.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val sub = listOfNotNull(
                                        track.artist.takeIf { it.isNotBlank() },
                                        track.animeTitle?.takeIf { it.isNotBlank() } ?: track.ostWorkTitle?.takeIf { it.isNotBlank() }
                                    ).joinToString(" • ").ifBlank { "Artiste inconnu" }
                                    Text(
                                        text = sub,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${track.playCount} écoute(s) • ${formatListeningDuration(track.totalListeningMs)}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = "Lire",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }

            1 -> {
                if (stats.topWorks.isEmpty()) {
                    item { EmptyStatsCard("Aucune écoute d'œuvre (Animé / Série / Film) enregistrée pour le moment.") }
                } else {
                    itemsIndexed(stats.topWorks, key = { idx, item -> "top_w_${idx}_${item.name}" }) { idx, item ->
                        RankedGroupRow(
                            rank = idx + 1,
                            item = item,
                            fallbackIcon = Icons.Rounded.LiveTv,
                            circular = false,
                            onPlay = {
                                if (item.tracks.isNotEmpty()) {
                                    onPlayTracks(item.tracks, 0)
                                }
                            },
                            onOpen = if (onOpenWork != null) {
                                {
                                    val firstTrack = item.tracks.firstOrNull()
                                    val category = when {
                                        !firstTrack?.animeTitle.isNullOrBlank() -> WorkCategory.ANIME
                                        !firstTrack?.ostWorkTitle.isNullOrBlank() -> when {
                                            firstTrack?.ostWorkType?.contains("série", ignoreCase = true) == true ||
                                                firstTrack?.ostWorkType?.contains("serie", ignoreCase = true) == true -> WorkCategory.SERIES
                                            firstTrack?.ostWorkType?.contains("anim", ignoreCase = true) == true -> WorkCategory.ANIME
                                            else -> WorkCategory.FILM
                                        }
                                        else -> null
                                    }
                                    onOpenWork(item.name, category)
                                }
                            } else {
                                null
                            },
                            modifier = Modifier.testTag("stats_top_work_$idx")
                        )
                    }
                }
            }

            else -> {
                if (stats.topArtists.isEmpty()) {
                    item { EmptyStatsCard("Aucune écoute par artiste enregistrée pour le moment.") }
                } else {
                    itemsIndexed(stats.topArtists, key = { idx, item -> "top_a_${idx}_${item.name}" }) { idx, item ->
                        RankedGroupRow(
                            rank = idx + 1,
                            item = item,
                            fallbackIcon = Icons.Rounded.Person,
                            circular = true,
                            onPlay = {
                                if (item.tracks.isNotEmpty()) {
                                    onPlayTracks(item.tracks, 0)
                                }
                            },
                            onOpen = if (onOpenArtist != null) {
                                { onOpenArtist(item.name) }
                            } else {
                                null
                            },
                            modifier = Modifier.testTag("stats_top_artist_$idx")
                        )
                    }
                }
            }
        }
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("Réinitialiser les statistiques ?") },
            text = {
                Text("Les compteurs d'écoutes et la durée totale seront remis à zéro pour tous vos morceaux. Vos fichiers et playlists ne seront pas modifiés.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmReset = false
                        onResetStats()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("confirm_reset_stats_btn")
                ) {
                    Text("Réinitialiser")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmReset = false }) {
                    Text("Annuler")
                }
            }
        )
    }
}

@Composable
private fun StatMetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun RankBadge(rank: Int) {
    Surface(
        color = if (rank <= 3) MaterialTheme.colorScheme.primary.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.size(32.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = "#$rank",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = if (rank <= 3) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun RankedGroupRow(
    rank: Int,
    item: RankedStatItem,
    fallbackIcon: ImageVector,
    circular: Boolean,
    onPlay: () -> Unit,
    onOpen: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(enabled = onOpen != null || item.tracks.isNotEmpty()) {
                if (onOpen != null) onOpen() else onPlay()
            }
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RankBadge(rank = rank)
            Spacer(Modifier.width(10.dp))
            val shape = if (circular) CircleShape else RoundedCornerShape(12.dp)
            val context = LocalContext.current
            val sizePx = with(LocalDensity.current) { 48.dp.roundToPx().coerceAtLeast(1) }
            val modelData: Any? = remember(item.artworkLocalPath, item.artworkRemoteUrl) {
                when {
                    !item.artworkLocalPath.isNullOrBlank() -> File(item.artworkLocalPath)
                    !item.artworkRemoteUrl.isNullOrBlank() -> item.artworkRemoteUrl
                    else -> null
                }
            }
            var imageFailed by remember(modelData) { mutableStateOf(false) }
            val imageRequest = remember(context, modelData, sizePx) {
                modelData?.let { data ->
                    ImageRequest.Builder(context)
                        .data(data)
                        .size(Size(sizePx, sizePx))
                        .crossfade(false)
                        .build()
                }
            }
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = shape,
                modifier = Modifier
                    .size(48.dp)
                    .clip(shape)
            ) {
                if (imageRequest != null && !imageFailed) {
                    AsyncImage(
                        model = imageRequest,
                        contentDescription = item.name,
                        contentScale = ContentScale.Crop,
                        onError = { imageFailed = true },
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        Icon(
                            imageVector = fallbackIcon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (onOpen != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    textDecoration = if (onOpen != null) TextDecoration.Underline else null,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = item.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${item.playCount} écoute(s) • ${formatListeningDuration(item.totalListeningMs)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            if (item.tracks.isNotEmpty()) {
                IconButton(onClick = onPlay) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "Lire",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyStatsCard(message: String) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.BarChart,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(36.dp)
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

fun formatListeningDuration(ms: Long): String {
    if (ms <= 0L) return "0 min"
    val totalSec = ms / 1000L
    if (totalSec < 60L) return "$totalSec s"
    val totalMin = totalSec / 60L
    val hours = totalMin / 60L
    val mins = totalMin % 60L
    return when {
        hours > 0L && mins > 0L -> "$hours h $mins min"
        hours > 0L -> "$hours h"
        else -> "$totalMin min"
    }
}

package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.ExcludedTrackEntity
import com.example.data.local.TrackEntity
import com.example.domain.discover.DiscoverEngine

/** Découverte locale : proches du dernier titre écouté, jamais écoutés, à redécouvrir. */
@Composable
fun DiscoverScreen(
    tracks: List<TrackEntity>,
    onPlayTracks: (List<TrackEntity>, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val seed = remember(tracks) { DiscoverEngine.pickSeed(tracks) }
    val similar = remember(tracks, seed) { seed?.let { DiscoverEngine.similarTo(it, tracks) }.orEmpty() }
    val fresh = remember(tracks) { DiscoverEngine.neverPlayed(tracks) }
    val rediscover = remember(tracks) { DiscoverEngine.toRediscover(tracks, System.currentTimeMillis()) }

    LazyColumn(
        modifier = modifier.fillMaxSize().testTag("discover_screen"),
        contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 96.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (tracks.none { it.playCount > 0 } && fresh.isEmpty()) {
            item {
                Text(
                    "Écoute quelques morceaux : la découverte se base sur ta bibliothèque et tes écoutes.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        discoverSection("Proches de « ${seed?.title.orEmpty()} »", similar.takeIf { seed != null }.orEmpty(), onPlayTracks)
        discoverSection("Jamais écoutés", fresh, onPlayTracks)
        discoverSection("À redécouvrir", rediscover, onPlayTracks)
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.discoverSection(
    title: String,
    list: List<TrackEntity>,
    onPlayTracks: (List<TrackEntity>, Int) -> Unit
) {
    if (list.isEmpty()) return
    item(key = "h_$title") {
        Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 10.dp, bottom = 2.dp))
    }
    item(key = "play_$title") {
        Text(
            "Tout lire (${list.size})",
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.clickable { onPlayTracks(list, 0) }.padding(vertical = 4.dp)
        )
    }
    items(list.size, key = { "t_${title}_${list[it].id}" }) { idx ->
        val t = list[idx]
        Row(
            modifier = Modifier.fillMaxWidth().clickable { onPlayTracks(list, idx) }.padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(t.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    t.artist.ifBlank { "Artiste inconnu" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(Icons.Rounded.PlayArrow, contentDescription = "Lire", tint = MaterialTheme.colorScheme.primary)
        }
    }
}

/** Espace occupé par format et par dossier, plus la corbeille (morceaux retirés de la bibliothèque, fichiers intacts). */
@Composable
fun StorageScreen(
    tracks: List<TrackEntity>,
    excludedTracks: List<ExcludedTrackEntity>,
    onRestoreExcludedTrack: (ExcludedTrackEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val report = remember(tracks) { DiscoverEngine.storageReport(tracks) }
    LazyColumn(
        modifier = modifier.fillMaxSize().testTag("storage_screen"),
        contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(18.dp)
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Espace occupé", style = MaterialTheme.typography.titleLarge)
                    Text(
                        DiscoverEngine.formatBytes(report.totalBytes),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text("${tracks.size} morceaux", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        item { SliceCard("Par format", report.byFormat, report.totalBytes) }
        item { SliceCard("Dossiers les plus lourds", report.byFolder, report.totalBytes) }
        item {
            Text("Corbeille (${excludedTracks.size})", style = MaterialTheme.typography.titleLarge)
            Text(
                "Morceaux retirés de la bibliothèque. Les fichiers ne sont pas supprimés : restaure-les quand tu veux.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (excludedTracks.isEmpty()) {
            item { Text("La corbeille est vide.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        items(excludedTracks, key = { it.id }) { ex ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        ex.title.ifBlank { ex.filePath.substringAfterLast('/') },
                        style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    if (ex.artist.isNotBlank()) {
                        Text(ex.artist, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                IconButton(onClick = { onRestoreExcludedTrack(ex) }, modifier = Modifier.testTag("trash_restore_${ex.id}")) {
                    Icon(Icons.Rounded.Restore, contentDescription = "Restaurer", tint = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

@Composable
private fun SliceCard(title: String, slices: List<DiscoverEngine.SizeSlice>, total: Long) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            slices.forEach { s ->
                Column {
                    Row(Modifier.fillMaxWidth()) {
                        Text(s.label, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            "${DiscoverEngine.formatBytes(s.bytes)} · ${s.count}",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    LinearProgressIndicator(
                        progress = { if (total > 0) (s.bytes.toFloat() / total).coerceIn(0f, 1f) else 0f },
                        modifier = Modifier.fillMaxWidth().height(6.dp),
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                }
            }
        }
    }
}

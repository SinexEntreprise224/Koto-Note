package com.example.ui.screens

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.data.local.CatalogTrackEntity
import com.example.data.local.TrackEntity
import com.example.domain.model.AnimeThemeType
import com.example.domain.model.NameSimilarity
import com.example.domain.model.ProbableEntityDuplicate
import com.example.ui.components.TrackCoverArt
import com.example.ui.components.formatDurationMs
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.WarningGold

@Composable
fun ProbableArtistDuplicatesDialog(
    candidates: List<ProbableEntityDuplicate>,
    onDismissAsNotDuplicate: (ProbableEntityDuplicate) -> Unit,
    onMergePair: (ProbableEntityDuplicate) -> Unit,
    onClose: () -> Unit
) {
    val safeCandidates = remember(candidates) {
        candidates.distinctBy { it.pairKey }
    }

    Dialog(onDismissRequest = onClose) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = RoundedCornerShape(24.dp),
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 540.dp)
                .testTag("probable_duplicates_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Doublons probables (${safeCandidates.size})",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )

                if (safeCandidates.isEmpty()) {
                    Text(
                        "Aucun doublon probable détecté actuellement.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        itemsIndexed(
                            items = safeCandidates,
                            key = { index, item -> "${index}_${item.pairKey}" }
                        ) { _, pair ->
                            val (kindLabel, kindColor) = when (pair.entityKind) {
                                "ANIME" -> "Animé" to MaterialTheme.colorScheme.primary
                                "SERIES" -> "Série" to MaterialTheme.colorScheme.secondary
                                "FILM" -> "Film" to MaterialTheme.colorScheme.tertiary
                                else -> "Artiste" to MaterialTheme.colorScheme.secondary
                            }
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.CompareArrows,
                                            contentDescription = null,
                                            tint = WarningGold,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = "${pair.similarityPercent}% de proximité",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = WarningGold,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Spacer(Modifier.weight(1f))
                                        Surface(
                                            color = kindColor.copy(alpha = 0.16f),
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text(
                                                text = kindLabel,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = kindColor,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = "${pair.leftName} (${pair.leftTrackCount} son(s))  ↔  ${pair.rightName} (${pair.rightTrackCount} son(s))",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = pair.reasons.joinToString(" • "),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = { onDismissAsNotDuplicate(pair) },
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("dismiss_duplicate_pair_${pair.pairKey}")
                                        ) {
                                            Text("Pas doublons", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        Button(
                                            onClick = { onMergePair(pair) },
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("merge_duplicate_pair_${pair.pairKey}")
                                        ) {
                                            Text("Fusionner", maxLines = 1)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(
                        onClick = onClose,
                        modifier = Modifier.testTag("close_probable_duplicates_dialog_btn")
                    ) {
                        Text("Fermer")
                    }
                }
            }
        }
    }
}

@Composable
fun CatalogAssociationPickerDialog(
    catalogItem: CatalogTrackEntity,
    allLibraryTracks: List<TrackEntity>,
    currentPlayingTrackId: Long?,
    isPlaying: Boolean,
    onTogglePreview: (TrackEntity) -> Unit,
    onAssociateTrack: (TrackEntity) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }

    val rankedTracks = remember(catalogItem, allLibraryTracks, query) {
        val q = query.trim().lowercase()
        val normCatalog = NameSimilarity.normalize(catalogItem.title)
        val filtered = allLibraryTracks.filter { track ->
            q.isEmpty() ||
                track.title.lowercase().contains(q) ||
                track.fileName.lowercase().contains(q) ||
                track.artist.lowercase().contains(q) ||
                (track.animeTitle?.lowercase()?.contains(q) == true) ||
                (track.ostWorkTitle?.lowercase()?.contains(q) == true)
        }
        filtered.map { track ->
            val normTitle = NameSimilarity.normalize(track.title)
            val normFile = NameSimilarity.normalize(track.fileName.substringBeforeLast('.'))
            val titleScore = maxOf(
                NameSimilarity.jaroWinkler(normCatalog, normTitle),
                NameSimilarity.tokenOverlap(normCatalog, normTitle),
                NameSimilarity.jaroWinkler(normCatalog, normFile),
                NameSimilarity.tokenOverlap(normCatalog, normFile)
            )
            val bonus = if (catalogItem.matchedTrackId == track.id) 1.0 else 0.0
            track to (titleScore + bonus)
        }.sortedByDescending { it.second }.map { it.first }
    }

    val rolePrefix = when (catalogItem.themeType) {
        AnimeThemeType.OPENING -> catalogItem.themeNumber?.let { "OP$it • " } ?: "OP • "
        AnimeThemeType.ENDING -> catalogItem.themeNumber?.let { "ED$it • " } ?: "ED • "
        AnimeThemeType.INSERT_SONG -> "Insert • "
        AnimeThemeType.OST -> "OST • "
        null -> ""
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Associer un fichier local",
                    style = MaterialTheme.typography.titleLarge
                )
                Text(
                    text = "$rolePrefix${catalogItem.title}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = StudioCyan,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Nom de fichier, titre, artiste…") },
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Effacer")
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("catalog_assoc_search_input")
                )

                if (rankedTracks.isEmpty()) {
                    Text(
                        text = "Aucun fichier audio local ne correspond à cette recherche.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 300.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(rankedTracks, key = { it.id }) { track ->
                            val isAlreadyLinked = track.id == catalogItem.matchedTrackId
                            val isTrackPlaying = currentPlayingTrackId == track.id && isPlaying
                            Surface(
                                color = if (isAlreadyLinked) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onAssociateTrack(track) }
                                    .testTag("catalog_assoc_pick_${track.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    TrackCoverArt(track = track, size = 38.dp, cornerRadius = 8.dp)
                                    Spacer(Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = track.title,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = track.fileName,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${track.artist.ifBlank { "Artiste inconnu" }} • ${formatDurationMs(track.durationMs)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    IconButton(
                                        onClick = { onTogglePreview(track) },
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isTrackPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                            contentDescription = "Écouter un extrait"
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("catalog_assoc_close_btn")
            ) {
                Text("Fermer")
            }
        }
    )
}

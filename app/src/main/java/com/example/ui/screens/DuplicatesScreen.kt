package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.TrackEntity
import com.example.domain.model.DuplicateCategory
import com.example.domain.model.DuplicateGroup
import com.example.domain.model.ProbableEntityDuplicate
import com.example.domain.model.ScrollPositionState
import com.example.ui.components.ConfirmPermanentDeleteDialog
import com.example.ui.components.formatDurationMs
import com.example.ui.components.formatFileSize
import com.example.ui.components.rememberPersistedLazyListState
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.VinylAmber
import com.example.ui.theme.WarningGold

@Composable
fun DuplicatesScreen(
    groups: List<DuplicateGroup>,
    probableArtistDuplicates: List<ProbableEntityDuplicate>,
    isAnalyzing: Boolean,
    currentPlayingTrackId: Long?,
    isPlaying: Boolean,
    onTogglePlayPreview: (TrackEntity) -> Unit,
    onAnalyze: () -> Unit,
    onDeletePermanently: (List<TrackEntity>) -> Unit,
    onDismissProbableDuplicate: (ProbableEntityDuplicate) -> Unit,
    onMergeProbableDuplicate: (ProbableEntityDuplicate) -> Unit,
    onEditTrack: (TrackEntity) -> Unit = {},
    savedScrollPositions: Map<String, ScrollPositionState> = emptyMap(),
    onSaveScroll: (String, Int, Int) -> Unit = { _, _, _ -> },
    modifier: Modifier = Modifier
) {
    val selectedKeepers = remember { mutableStateMapOf<String, Long>() }
    var pendingDeleteGroup by remember { mutableStateOf<List<TrackEntity>?>(null) }
    var showProbableDuplicatesDialog by remember { mutableStateOf(false) }

    val safeGroups = remember(groups) {
        groups.filter { it.tracks.isNotEmpty() }.distinctBy { it.id }
    }
    val safeProbableDuplicates = remember(probableArtistDuplicates) {
        probableArtistDuplicates.distinctBy { it.pairKey }
    }

    LaunchedEffect(Unit) {
        onAnalyze()
    }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Écoutez chaque fichier avant de choisir lequel conserver",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onAnalyze, enabled = !isAnalyzing) {
                if (isAnalyzing) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Réanalyser")
                }
            }
        }

        OutlinedButton(
            onClick = { showProbableDuplicatesDialog = true },
            shape = RoundedCornerShape(999.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .testTag("show_probable_duplicates_btn")
        ) {
            Icon(Icons.Rounded.CompareArrows, null, tint = WarningGold, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                text = "Afficher les doublons probables (${safeProbableDuplicates.size})",
                color = WarningGold
            )
        }

        if (safeGroups.isEmpty() && !isAnalyzing) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(Icons.Rounded.ContentCopy, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(48.dp))
                Spacer(Modifier.height(10.dp))
                Text("Aucun doublon détecté", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Votre bibliothèque locale est propre : aucun doublon exact ni variante redondante détecté.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            val listState = rememberPersistedLazyListState(
                scrollKey = "duplicates_list",
                savedPositions = savedScrollPositions,
                itemCount = safeGroups.size,
                onSaveScroll = onSaveScroll
            )
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 96.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                items(safeGroups, key = { it.id }) { group ->
                    val keeperId = selectedKeepers[group.id] ?: group.tracks.firstOrNull()?.id ?: 0L
                    val accent = when (group.category) {
                        DuplicateCategory.EXACT_DUPLICATE -> MaterialTheme.colorScheme.error
                        DuplicateCategory.FORMAT_QUALITY_VARIANT -> VinylAmber
                        DuplicateCategory.PROBABLE_SIMILAR -> WarningGold
                        DuplicateCategory.DISTINCT_VERSION -> StudioCyan
                    }

                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(18.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                color = accent.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = group.category.labelFr,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = accent,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                            Text(group.title, style = MaterialTheme.typography.titleLarge)
                            Text(
                                group.subtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            if (group.category == DuplicateCategory.DISTINCT_VERSION) {
                                Surface(
                                    color = WarningGold.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Rounded.Warning, null, tint = WarningGold, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            "Versions distinctes (TV Size / Full / Instrumental / Remaster). KotoNote ne les marque pas comme doublons à supprimer.",
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                    }
                                }
                            }

                            group.tracks.forEach { candidate ->
                                val isKeeper = candidate.id == keeperId
                                val isThisPlaying = currentPlayingTrackId == candidate.id && isPlaying
                                val isThisLoaded = currentPlayingTrackId == candidate.id

                                Surface(
                                    color = if (isKeeper) MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)
                                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                    border = if (isThisLoaded) BorderStroke(1.dp, MaterialTheme.colorScheme.secondary) else null,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { selectedKeepers[group.id] = candidate.id }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        RadioButton(
                                            selected = isKeeper,
                                            onClick = { selectedKeepers[group.id] = candidate.id }
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                candidate.fileName,
                                                style = MaterialTheme.typography.titleMedium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                buildString {
                                                    append("${candidate.format} • ${formatFileSize(candidate.sizeBytes)} • ${formatDurationMs(candidate.durationMs)}")
                                                    if (candidate.bitrateKbps > 0) append(" • ${candidate.bitrateKbps} kbps")
                                                },
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                candidate.folderPath,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (isKeeper) {
                                                Text(
                                                    "CONSERVER",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                        Spacer(Modifier.width(4.dp))
                                        IconButton(
                                            onClick = { onEditTrack(candidate) },
                                            modifier = Modifier
                                                .size(48.dp)
                                                .testTag("duplicate_edit_${candidate.id}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Edit,
                                                contentDescription = "Modifier les infos",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        IconButton(
                                            onClick = { onTogglePlayPreview(candidate) },
                                            modifier = Modifier
                                                .size(48.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (isThisPlaying) MaterialTheme.colorScheme.primary
                                                    else MaterialTheme.colorScheme.surface
                                                )
                                                .testTag("duplicate_play_${candidate.id}")
                                        ) {
                                            Icon(
                                                imageVector = if (isThisPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                                contentDescription = if (isThisPlaying) "Pause" else "Écouter ce fichier",
                                                tint = if (isThisPlaying) MaterialTheme.colorScheme.onPrimary
                                                else MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }
                            }

                            if (group.category != DuplicateCategory.DISTINCT_VERSION) {
                                val others = group.tracks.filter { it.id != keeperId }
                                Button(
                                    onClick = { pendingDeleteGroup = others },
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Rounded.DeleteForever, null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Supprimer les ${others.size} autre(s) fichier(s)")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    pendingDeleteGroup?.let { toDelete ->
        ConfirmPermanentDeleteDialog(
            tracks = toDelete,
            onConfirm = {
                onDeletePermanently(toDelete)
                pendingDeleteGroup = null
            },
            onDismiss = { pendingDeleteGroup = null }
        )
    }

    if (showProbableDuplicatesDialog) {
        ProbableArtistDuplicatesDialog(
            candidates = safeProbableDuplicates,
            onDismissAsNotDuplicate = onDismissProbableDuplicate,
            onMergePair = onMergeProbableDuplicate,
            onClose = { showProbableDuplicatesDialog = false }
        )
    }
}

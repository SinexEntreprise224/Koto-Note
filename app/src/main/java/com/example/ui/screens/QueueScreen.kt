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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.QueueItemWithTrack
import com.example.data.local.TrackEntity
import com.example.domain.model.ScrollPositionState
import com.example.ui.components.TrackCoverArt
import com.example.ui.components.formatDurationMs
import com.example.ui.components.rememberPersistedLazyListState

@Composable
fun QueueScreen(
    queueItems: List<QueueItemWithTrack>,
    currentTrackId: Long?,
    onPlayAtIndex: (Int) -> Unit,
    onMoveItem: (Int, Int) -> Unit,
    onRemoveItem: (Long) -> Unit,
    onClearQueue: () -> Unit,
    onEditTrack: (TrackEntity) -> Unit = {},
    savedScrollPositions: Map<String, ScrollPositionState> = emptyMap(),
    onSaveScroll: (String, Int, Int) -> Unit = { _, _, _ -> },
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "${queueItems.size} morceau(x) • Temporaire et indépendante",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            if (queueItems.isNotEmpty()) {
                TextButton(
                    onClick = onClearQueue,
                    modifier = Modifier.testTag("queue_clear_btn")
                ) {
                    Icon(Icons.Rounded.DeleteSweep, null)
                    Spacer(Modifier.width(4.dp))
                    Text("Vider")
                }
            }
        }

        if (queueItems.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    Icons.AutoMirrored.Rounded.QueueMusic,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(48.dp)
                )
                Spacer(Modifier.height(10.dp))
                Text("File d'attente vide", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Ajoutez des morceaux depuis la bibliothèque sans créer de playlist permanente.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            val listState = rememberPersistedLazyListState(
                scrollKey = "queue_list",
                savedPositions = savedScrollPositions,
                itemCount = queueItems.size,
                onSaveScroll = onSaveScroll
            )
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 96.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(queueItems, key = { _, item -> item.queueItem.queueId }) { index, item ->
                    val isCurrent = item.track.id == currentTrackId
                    Surface(
                        color = if (isCurrent) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                        else MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(14.dp),
                        tonalElevation = if (isCurrent) 3.dp else 1.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onPlayAtIndex(index) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (isCurrent) {
                                Icon(
                                    Icons.Rounded.GraphicEq,
                                    contentDescription = "En cours",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.width(28.dp)
                                )
                            } else {
                                Text(
                                    text = "${index + 1}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.width(28.dp)
                                )
                            }
                            TrackCoverArt(track = item.track, size = 44.dp, cornerRadius = 10.dp)
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.track.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${item.track.artist.ifBlank { "Inconnu" }} • ${formatDurationMs(item.track.durationMs)}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                            Box {
                                var menuExpanded by remember { mutableStateOf(false) }
                                IconButton(
                                    onClick = { menuExpanded = true },
                                    modifier = Modifier.testTag("queue_menu_${item.track.id}")
                                ) {
                                    Icon(Icons.Rounded.MoreVert, contentDescription = "Options du morceau")
                                }
                                DropdownMenu(
                                    expanded = menuExpanded,
                                    onDismissRequest = { menuExpanded = false }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Modifier les infos") },
                                        leadingIcon = { Icon(Icons.Rounded.Edit, null) },
                                        onClick = {
                                            menuExpanded = false
                                            onEditTrack(item.track)
                                        },
                                        modifier = Modifier.testTag("queue_edit_${item.track.id}")
                                    )
                                    if (index > 0) {
                                        DropdownMenuItem(
                                            text = { Text("Monter") },
                                            leadingIcon = { Icon(Icons.Rounded.ArrowUpward, null) },
                                            onClick = {
                                                menuExpanded = false
                                                onMoveItem(index, index - 1)
                                            }
                                        )
                                    }
                                    if (index < queueItems.lastIndex) {
                                        DropdownMenuItem(
                                            text = { Text("Descendre") },
                                            leadingIcon = { Icon(Icons.Rounded.ArrowDownward, null) },
                                            onClick = {
                                                menuExpanded = false
                                                onMoveItem(index, index + 1)
                                            }
                                        )
                                    }
                                    DropdownMenuItem(
                                        text = { Text("Retirer de la file", color = MaterialTheme.colorScheme.error) },
                                        leadingIcon = { Icon(Icons.Rounded.Close, null, tint = MaterialTheme.colorScheme.error) },
                                        onClick = {
                                            menuExpanded = false
                                            onRemoveItem(item.queueItem.queueId)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

package com.example.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FolderOff
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.FolderSpecial
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.AnalysisLogEntity
import com.example.data.local.ExcludedTrackEntity
import com.example.data.local.FolderRuleEntity
import com.example.data.local.TrackEntity
import com.example.domain.model.FolderRuleType
import com.example.domain.model.ScrollPositionState
import com.example.ui.components.FolderTileIcon
import com.example.ui.components.OneUiContentSheet
import com.example.ui.components.folderDisplayName
import com.example.ui.components.formatDisplayFolderPath
import com.example.ui.components.rememberPersistedLazyListState
import com.example.ui.theme.ConfidenceMint
import com.example.ui.theme.OstCoral

private data class DetectedFolderItem(
    val rawPath: String,
    val name: String,
    val displayPath: String,
    val count: Int,
    val sampleTrack: TrackEntity?
)

@Composable
fun SourcesScreen(
    tracks: List<TrackEntity>,
    rules: List<FolderRuleEntity>,
    excludedTracks: List<ExcludedTrackEntity>,
    logs: List<AnalysisLogEntity>,
    onPickSafFolder: () -> Unit,
    onAddCustomRule: (String, String, FolderRuleType) -> Unit,
    onToggleExcludeFolder: (String, String) -> Unit,
    onDeleteRule: (Long) -> Unit,
    onRestoreExcludedTrack: (ExcludedTrackEntity) -> Unit,
    savedScrollPositions: Map<String, ScrollPositionState> = emptyMap(),
    onSaveScroll: (String, Int, Int) -> Unit = { _, _, _ -> },
    modifier: Modifier = Modifier
) {
    var showAddDialog by remember { mutableStateOf(false) }

    val detectedFolders = remember(tracks) {
        tracks.groupBy { it.folderPath }
            .entries
            .map { (rawPath, list) ->
                DetectedFolderItem(
                    rawPath = rawPath,
                    name = folderDisplayName(rawPath),
                    displayPath = formatDisplayFolderPath(rawPath),
                    count = list.size,
                    sampleTrack = list.firstOrNull { !it.artworkLocalPath.isNullOrBlank() || !it.artworkRemoteUrl.isNullOrBlank() }
                        ?: list.firstOrNull()
                )
            }
            .sortedBy { it.name.lowercase() }
    }
    val listState = rememberPersistedLazyListState(
        scrollKey = "sources_list",
        savedPositions = savedScrollPositions,
        itemCount = detectedFolders.size + rules.size + excludedTracks.size + 4,
        onSaveScroll = onSaveScroll
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Spacer(Modifier.height(6.dp))
        OneUiContentSheet {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(top = 16.dp, bottom = 104.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onPickSafFolder,
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("sources_pick_saf_btn")
                        ) {
                            Icon(Icons.Rounded.FolderOpen, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Ajouter un dossier")
                        }
                        OutlinedButton(
                            onClick = { showAddDialog = true },
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("sources_add_rule_btn")
                        ) {
                            Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Règle manuelle")
                        }
                    }
                }

                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.FolderSpecial, null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(
                                    "Telegram inclus automatiquement",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    "Telegram Audio, Documents et Download/Telegram sont inclus ; vocaux et caches restent masqués.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                if (detectedFolders.isNotEmpty()) {
                    item {
                        Text(
                            text = "Dossiers détectés (${detectedFolders.size})",
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                        )
                    }

                    items(detectedFolders, key = { "det_${it.rawPath}" }) { folder ->
                        Column {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FolderTileIcon(sampleTrack = folder.sampleTrack, size = 48.dp)
                                Spacer(Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = folder.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = "(${folder.count})",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        text = folder.displayPath,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = { onToggleExcludeFolder(folder.rawPath, folder.name) },
                                    modifier = Modifier.testTag("sources_exclude_${folder.name}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.FolderOff,
                                        contentDescription = "Masquer ce dossier",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.65f),
                                thickness = 0.5.dp,
                                modifier = Modifier.padding(start = 78.dp, end = 16.dp)
                            )
                        }
                    }
                }

                item {
                    Text(
                        text = "Règles actives (${rules.size})",
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 2.dp)
                    )
                }

                items(rules, key = { it.id }) { rule ->
                    val isInclude = rule.ruleType == FolderRuleType.INCLUDE
                    val formattedPath = remember(rule.pathOrUri) {
                        if (rule.pathOrUri.startsWith("content://")) "Accès dossier autorisé"
                        else formatDisplayFolderPath(rule.pathOrUri)
                    }
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                color = (if (isInclude) ConfidenceMint else OstCoral).copy(alpha = 0.14f),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = if (isInclude) "INCLUS" else "EXCLU",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isInclude) ConfidenceMint else OstCoral,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = rule.displayName,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = formattedPath,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(onClick = { onDeleteRule(rule.id) }) {
                                Icon(
                                    imageVector = Icons.Rounded.Delete,
                                    contentDescription = "Supprimer règle",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.65f),
                            thickness = 0.5.dp,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                }

                if (excludedTracks.isNotEmpty()) {
                    item {
                        Text(
                            text = "Morceaux retirés de la bibliothèque (${excludedTracks.size})",
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 2.dp)
                        )
                    }
                    items(excludedTracks, key = { "excl_${it.id}_${it.contentUri}" }) { excluded ->
                        Column {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = excluded.title.ifBlank { "Morceau retiré" },
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = formatDisplayFolderPath(excluded.filePath.ifBlank { excluded.contentUri }),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                OutlinedButton(
                                    onClick = { onRestoreExcludedTrack(excluded) },
                                    shape = RoundedCornerShape(999.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                    modifier = Modifier.testTag("restore_excluded_${excluded.id}")
                                ) {
                                    Text("Réintégrer")
                                }
                            }
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.65f),
                                thickness = 0.5.dp,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        var pathPattern by remember { mutableStateOf("") }
        var label by remember { mutableStateOf("") }
        var type by remember { mutableStateOf(FolderRuleType.EXCLUDE) }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Nouvelle règle de dossier") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = type == FolderRuleType.INCLUDE,
                            onClick = { type = FolderRuleType.INCLUDE },
                            label = { Text("Inclure") }
                        )
                        FilterChip(
                            selected = type == FolderRuleType.EXCLUDE,
                            onClick = { type = FolderRuleType.EXCLUDE },
                            label = { Text("Exclure") }
                        )
                    }
                    OutlinedTextField(
                        value = pathPattern,
                        onValueChange = { pathPattern = it },
                        label = { Text("Chemin ou mot-clé (ex: /Music/Anime)") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = label,
                        onValueChange = { label = it },
                        label = { Text("Nom affiché") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onAddCustomRule(pathPattern, label, type)
                        showAddDialog = false
                    },
                    enabled = pathPattern.isNotBlank()
                ) { Text("Ajouter") }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text("Annuler") }
            }
        )
    }
}

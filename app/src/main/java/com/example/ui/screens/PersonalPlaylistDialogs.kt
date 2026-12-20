package com.example.ui.screens

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.PersonalPlaylistEntity
import com.example.data.local.TrackEntity
import com.example.domain.model.NameSimilarity
import com.example.domain.model.SortOption
import com.example.ui.components.SortMenuPill
import com.example.ui.components.TrackCoverArt
import com.example.ui.components.formatDurationMs
import com.example.ui.components.sortTracksByOption
import com.example.ui.theme.WarningGold
import kotlinx.coroutines.launch

@Composable
fun PersonalPlaylistEditDialog(
    initialPlaylist: PersonalPlaylistEntity?,
    existingNames: List<String>,
    onCopyLocalImage: suspend (Uri, String) -> String?,
    onSave: (
        playlistId: Long?,
        name: String,
        imageUrl: String?,
        localImagePath: String?,
        removeImage: Boolean
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var name by remember(initialPlaylist) { mutableStateOf(initialPlaylist?.name ?: "") }
    var imageUrl by remember(initialPlaylist) { mutableStateOf(initialPlaylist?.imageRemoteUrl ?: "") }
    var localImagePath by remember(initialPlaylist) { mutableStateOf(initialPlaylist?.imageLocalPath) }
    var removeImage by remember(initialPlaylist) { mutableStateOf(false) }
    var duplicateConfirmPrompt by remember { mutableStateOf<com.example.domain.model.NameSimilarityMatch?>(null) }

    val originalKey = initialPlaylist?.name?.trim()?.lowercase()
    val similarityMatch = remember(name, existingNames, originalKey) {
        NameSimilarity.findClosestMatch(
            query = name,
            existingNames = existingNames,
            ignoreExactKey = originalKey
        )
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val copied = onCopyLocalImage(uri, "personal_playlist")
                if (copied != null) {
                    localImagePath = copied
                    removeImage = false
                }
            }
        }
    }

    fun performSave() {
        onSave(
            initialPlaylist?.id,
            name.trim(),
            if (removeImage) null else imageUrl.trim().takeIf { it.isNotBlank() },
            if (removeImage) null else localImagePath,
            removeImage
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (initialPlaylist == null) "Nouvelle playlist personnelle" else "Modifier la playlist")
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nom de la playlist *") },
                    singleLine = true,
                    isError = similarityMatch?.isExactDuplicate == true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("personal_edit_name_input")
                )

                similarityMatch?.let { match ->
                    Surface(
                        color = if (match.isExactDuplicate) {
                            MaterialTheme.colorScheme.error.copy(alpha = 0.14f)
                        } else {
                            WarningGold.copy(alpha = 0.14f)
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = if (match.isExactDuplicate) MaterialTheme.colorScheme.error else WarningGold,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (match.isExactDuplicate) {
                                    "« ${match.existingName} » existe déjà. Veuillez modifier ce nom."
                                } else {
                                    "Nom très proche : « ${match.existingName} » (${match.similarityPercent}% similaire)."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (match.isExactDuplicate) MaterialTheme.colorScheme.error else WarningGold
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ProfileCoverArt(
                        localPath = if (removeImage) null else localImagePath,
                        remoteUrl = if (removeImage) null else imageUrl.takeIf { it.isNotBlank() },
                        fallbackIcon = Icons.Rounded.Album,
                        contentDescription = name.ifBlank { "Playlist" },
                        size = 72.dp,
                        cornerRadius = 16.dp
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                photoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            shape = RoundedCornerShape(999.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("personal_pick_local_image_btn")
                        ) {
                            Icon(Icons.Rounded.PhotoLibrary, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Image locale", maxLines = 1)
                        }
                        if (!removeImage && (!localImagePath.isNullOrBlank() || imageUrl.isNotBlank())) {
                            TextButton(
                                onClick = {
                                    removeImage = true
                                    localImagePath = null
                                    imageUrl = ""
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Icon(Icons.Rounded.Delete, null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Retirer l'image", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = imageUrl,
                    onValueChange = {
                        imageUrl = it
                        if (it.isNotBlank()) removeImage = false
                    },
                    label = { Text("Ou URL de l'image de présentation") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val m = similarityMatch
                    if (m != null && !m.isExactDuplicate) {
                        duplicateConfirmPrompt = m
                    } else {
                        performSave()
                    }
                },
                enabled = name.isNotBlank() && similarityMatch?.isExactDuplicate != true,
                modifier = Modifier.testTag("personal_edit_save_btn")
            ) {
                Text("Enregistrer")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Annuler") }
        }
    )

    duplicateConfirmPrompt?.let { match ->
        AlertDialog(
            onDismissRequest = { duplicateConfirmPrompt = null },
            title = { Text("Nom proche détecté") },
            text = {
                Text(
                    "« ${name.trim()} » ressemble beaucoup à « ${match.existingName} » (${match.similarityPercent}%). Modifier le nom ?"
                )
            },
            confirmButton = {
                Button(onClick = { duplicateConfirmPrompt = null }) { Text("Modifier le nom") }
            },
            dismissButton = {
                TextButton(onClick = {
                    duplicateConfirmPrompt = null
                    performSave()
                }) { Text("Enregistrer quand même") }
            }
        )
    }
}

@Composable
fun AddTracksToPersonalPlaylistDialog(
    playlistName: String,
    allLibraryTracks: List<TrackEntity>,
    alreadyAddedTrackIds: Set<Long>,
    currentPlayingTrackId: Long?,
    isPlaying: Boolean,
    onTogglePreview: (TrackEntity) -> Unit,
    onAddTracks: (List<TrackEntity>) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    var sortOption by remember { mutableStateOf(SortOption.A_TO_Z) }
    var selectedTracks by remember { mutableStateOf<Map<Long, TrackEntity>>(emptyMap()) }

    val eligibleTracks = remember(allLibraryTracks, alreadyAddedTrackIds) {
        allLibraryTracks.filter { it.id !in alreadyAddedTrackIds }
    }

    val filteredTracks = remember(eligibleTracks, query, sortOption) {
        val q = query.trim().lowercase()
        val filtered = eligibleTracks.filter { track ->
            q.isEmpty() ||
                track.title.lowercase().contains(q) ||
                track.artist.lowercase().contains(q) ||
                track.fileName.lowercase().contains(q) ||
                (track.animeTitle?.lowercase()?.contains(q) == true) ||
                (track.ostWorkTitle?.lowercase()?.contains(q) == true)
        }
        sortTracksByOption(filtered, sortOption)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("Ajouter des sons à $playlistName")
                Text(
                    "${eligibleTracks.size} morceau(x) disponible(s)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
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
                    placeholder = { Text("Rechercher un morceau local…") },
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
                        .testTag("add_personal_track_search")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SortMenuPill(
                        currentOption = sortOption,
                        onSelectOption = { sortOption = it },
                        testTag = "add_personal_track_sort"
                    )
                    if (selectedTracks.isNotEmpty()) {
                        Text(
                            text = "${selectedTracks.size} sélectionné(s)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                if (filteredTracks.isEmpty()) {
                    Text(
                        text = if (eligibleTracks.isEmpty()) {
                            "Tous vos morceaux sont déjà dans cette playlist."
                        } else {
                            "Aucun morceau ne correspond à cette recherche."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 16.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 280.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(filteredTracks, key = { it.id }) { track ->
                            val isSelected = selectedTracks.containsKey(track.id)
                            val isTrackPlaying = currentPlayingTrackId == track.id && isPlaying
                            Surface(
                                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                else MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .then(
                                        if (isSelected) Modifier.border(
                                            1.dp,
                                            MaterialTheme.colorScheme.primary,
                                            RoundedCornerShape(12.dp)
                                        ) else Modifier
                                    )
                                    .clickable {
                                        selectedTracks = if (isSelected) {
                                            selectedTracks - track.id
                                        } else {
                                            selectedTracks + (track.id to track)
                                        }
                                    }
                                    .testTag("pick_personal_track_${track.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = isSelected,
                                        onCheckedChange = { checked ->
                                            selectedTracks = if (checked) {
                                                selectedTracks + (track.id to track)
                                            } else {
                                                selectedTracks - track.id
                                            }
                                        },
                                        modifier = Modifier.size(32.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    TrackCoverArt(track = track, size = 36.dp, cornerRadius = 8.dp)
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
                                            text = "${track.artist.ifBlank { "Artiste inconnu" }} • ${formatDurationMs(track.durationMs)}",
                                            style = MaterialTheme.typography.bodySmall,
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
        confirmButton = {
            Button(
                onClick = { onAddTracks(selectedTracks.values.toList()) },
                enabled = selectedTracks.isNotEmpty(),
                modifier = Modifier.testTag("confirm_add_track_to_personal_btn")
            ) {
                Text(if (selectedTracks.isEmpty()) "Ajouter" else "Ajouter (${selectedTracks.size})")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Fermer") }
        }
    )
}

package com.example.ui.screens

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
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
import androidx.compose.ui.unit.dp
import com.example.domain.model.AnimePlaylistGroup
import com.example.domain.model.ArtistPlaylistGroup
import com.example.domain.model.NameSimilarity
import com.example.domain.model.WorkCategory
import com.example.ui.theme.WarningGold
import kotlinx.coroutines.launch

@Composable
fun WorkProfileEditDialog(
    initialGroup: AnimePlaylistGroup?,
    workCategory: WorkCategory,
    existingNames: List<String>,
    onCopyLocalImage: suspend (Uri, String) -> String?,
    onSave: (
        originalKey: String?,
        name: String,
        imageUrl: String?,
        localImagePath: String?,
        removeImage: Boolean,
        mediaType: String?,
        autoSearchMissing: Boolean
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var name by remember(initialGroup) { mutableStateOf(initialGroup?.animeTitle ?: "") }
    var imageUrl by remember(initialGroup) { mutableStateOf(initialGroup?.imageRemoteUrl ?: "") }
    var localImagePath by remember(initialGroup) { mutableStateOf(initialGroup?.imageLocalPath) }
    var removeImage by remember(initialGroup) { mutableStateOf(false) }
    var mediaType by remember(initialGroup) { mutableStateOf(initialGroup?.mediaType ?: workCategory.singularFr) }
    var autoSearch by remember(initialGroup) { mutableStateOf(true) }
    var duplicateConfirmPrompt by remember { mutableStateOf<com.example.domain.model.NameSimilarityMatch?>(null) }

    val originalKey = initialGroup?.animeTitle?.trim()?.lowercase()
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
                val copied = onCopyLocalImage(uri, "work_${workCategory.name.lowercase()}")
                if (copied != null) {
                    localImagePath = copied
                    removeImage = false
                }
            }
        }
    }

    fun performSave() {
        onSave(
            originalKey,
            name.trim(),
            if (removeImage) null else imageUrl.trim().takeIf { it.isNotBlank() },
            if (removeImage) null else localImagePath,
            removeImage,
            mediaType.trim().takeIf { it.isNotBlank() },
            autoSearch
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (initialGroup == null) {
                    "Ajouter : ${workCategory.singularFr}"
                } else {
                    "Modifier : ${workCategory.singularFr}"
                }
            )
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
                    label = { Text("Nom (${workCategory.singularFr}) *") },
                    singleLine = true,
                    isError = similarityMatch?.isExactDuplicate == true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("anime_edit_name_input")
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
                                    "Nom très proche détecté : « ${match.existingName} » (${match.similarityPercent}% similaire)."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (match.isExactDuplicate) MaterialTheme.colorScheme.error else WarningGold
                            )
                        }
                    }
                }

                // Cover image preview & local upload
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ProfileCoverArt(
                        localPath = if (removeImage) null else localImagePath,
                        remoteUrl = if (removeImage) null else imageUrl.takeIf { it.isNotBlank() },
                        fallbackIcon = Icons.Rounded.AutoAwesome,
                        contentDescription = name.ifBlank { workCategory.singularFr },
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
                                .testTag("work_pick_local_image_btn")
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

                OutlinedTextField(
                    value = mediaType,
                    onValueChange = { mediaType = it },
                    label = { Text("Format (TV, Film, OAV, Série…)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { autoSearch = !autoSearch }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(checked = autoSearch, onCheckedChange = { autoSearch = it })
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Compléter automatiquement en ligne si l'image manque",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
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
                modifier = Modifier.testTag("anime_edit_save_btn")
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
            title = { Text("Doublon potentiel détecté") },
            text = {
                Text(
                    "« ${name.trim()} » ressemble beaucoup à « ${match.existingName} » (${match.similarityPercent}% de proximité). Souhaitez-vous modifier le nom pour éviter un doublon ?"
                )
            },
            confirmButton = {
                Button(onClick = { duplicateConfirmPrompt = null }) {
                    Text("Modifier le nom")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    duplicateConfirmPrompt = null
                    performSave()
                }) {
                    Text("Enregistrer quand même")
                }
            }
        )
    }
}

@Composable
fun ArtistProfileEditDialog(
    initialGroup: ArtistPlaylistGroup?,
    existingNames: List<String>,
    onCopyLocalImage: suspend (Uri, String) -> String?,
    onSave: (
        originalKey: String?,
        name: String,
        imageUrl: String?,
        localImagePath: String?,
        removeImage: Boolean,
        autoSearchMissing: Boolean
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var name by remember(initialGroup) { mutableStateOf(initialGroup?.artistName ?: "") }
    var imageUrl by remember(initialGroup) { mutableStateOf(initialGroup?.imageRemoteUrl ?: "") }
    var localImagePath by remember(initialGroup) { mutableStateOf(initialGroup?.imageLocalPath) }
    var removeImage by remember(initialGroup) { mutableStateOf(false) }
    var autoSearch by remember(initialGroup) { mutableStateOf(true) }
    var duplicateConfirmPrompt by remember { mutableStateOf<com.example.domain.model.NameSimilarityMatch?>(null) }

    val originalKey = initialGroup?.artistName?.trim()?.lowercase()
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
                val copied = onCopyLocalImage(uri, "artist_profile")
                if (copied != null) {
                    localImagePath = copied
                    removeImage = false
                }
            }
        }
    }

    fun performSave() {
        onSave(
            originalKey,
            name.trim(),
            if (removeImage) null else imageUrl.trim().takeIf { it.isNotBlank() },
            if (removeImage) null else localImagePath,
            removeImage,
            autoSearch
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (initialGroup == null) "Ajouter un artiste" else "Modifier l'artiste")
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
                    label = { Text("Nom de l'artiste *") },
                    singleLine = true,
                    isError = similarityMatch?.isExactDuplicate == true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("artist_edit_name_input")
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
                                    "Nom très proche détecté : « ${match.existingName} » (${match.similarityPercent}% similaire)."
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
                        fallbackIcon = Icons.Rounded.Person,
                        contentDescription = name.ifBlank { "Artiste" },
                        size = 72.dp,
                        cornerRadius = 36.dp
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
                                .testTag("artist_pick_local_image_btn")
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
                    label = { Text("Ou URL de l'image / photo") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { autoSearch = !autoSearch }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(checked = autoSearch, onCheckedChange = { autoSearch = it })
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Compléter automatiquement en ligne si l'image manque",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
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
                modifier = Modifier.testTag("artist_edit_save_btn")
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
            title = { Text("Doublon potentiel détecté") },
            text = {
                Text(
                    "« ${name.trim()} » ressemble beaucoup à « ${match.existingName} » (${match.similarityPercent}% de proximité). Souhaitez-vous modifier le nom pour éviter un doublon ?"
                )
            },
            confirmButton = {
                Button(onClick = { duplicateConfirmPrompt = null }) {
                    Text("Modifier le nom")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    duplicateConfirmPrompt = null
                    performSave()
                }) {
                    Text("Enregistrer quand même")
                }
            }
        )
    }
}

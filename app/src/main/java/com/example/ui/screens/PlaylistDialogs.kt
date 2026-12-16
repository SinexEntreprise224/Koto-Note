package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Scale
import com.example.data.local.CatalogTrackEntity
import com.example.data.local.PersonalPlaylistEntity
import com.example.data.local.TrackEntity
import com.example.data.recognition.ProfileEnrichmentEngine
import com.example.domain.model.AnimePlaylistGroup
import com.example.domain.model.AnimeThemeType
import com.example.domain.model.AnimeTrackDraft
import com.example.domain.model.ArtistPlaylistGroup
import com.example.domain.model.NameSimilarity
import com.example.domain.model.ProbableEntityDuplicate
import com.example.domain.model.ProfileCompleteness
import com.example.domain.model.SortOption
import com.example.domain.model.WorkCategory
import com.example.ui.components.SortMenuPill
import com.example.ui.components.TrackCoverArt
import com.example.ui.components.formatDurationMs
import com.example.ui.components.sortTracksByOption
import com.example.ui.theme.ConfidenceMint
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.WarningGold
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun ProfileCoverArt(
    localPath: String?,
    remoteUrl: String?,
    fallbackIcon: ImageVector,
    contentDescription: String,
    size: Dp? = 60.dp,
    cornerRadius: Dp = 14.dp,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val targetPx = remember(size, density) {
        with(density) { (size ?: 180.dp).roundToPx().coerceAtLeast(64) }
    }
    val cleanLocal = localPath?.takeIf { it.isNotBlank() }
    val cleanRemote = remoteUrl?.takeIf { it.isNotBlank() }
    val artData: Any? = remember(cleanLocal, cleanRemote) {
        cleanLocal?.let { File(it) } ?: cleanRemote
    }
    var imageFailed by remember(artData) { mutableStateOf(false) }
    val imageRequest = remember(artData, targetPx, context) {
        artData?.let { data ->
            ImageRequest.Builder(context)
                .data(data)
                .size(targetPx)
                .scale(Scale.FILL)
                .crossfade(false)
                .build()
        }
    }

    val sizedModifier = if (size != null) modifier.size(size) else modifier
    val iconSize = size?.times(0.45f) ?: 44.dp

    Box(
        modifier = sizedModifier
            .clip(RoundedCornerShape(cornerRadius))
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF1A2436), Color(0xFF1D1D24))
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        if (imageRequest != null && !imageFailed) {
            AsyncImage(
                model = imageRequest,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                onError = { imageFailed = true },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                imageVector = fallbackIcon,
                contentDescription = contentDescription,
                tint = Color(0xFFB0B0B8),
                modifier = Modifier.size(iconSize)
            )
        }
    }
}

@Composable
fun ProfileCompletenessBadge(
    completeness: ProfileCompleteness,
    isSearching: Boolean,
    modifier: Modifier = Modifier
) {
    val color = when {
        completeness.isComplete -> ConfidenceMint
        completeness.completedCount == 1 -> WarningGold
        else -> MaterialTheme.colorScheme.error
    }
    Surface(
        color = color.copy(alpha = 0.85f),
        shape = RoundedCornerShape(999.dp),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (isSearching) {
                CircularProgressIndicator(
                    modifier = Modifier.size(10.dp),
                    strokeWidth = 1.6.dp,
                    color = Color.Black
                )
            }
            Text(
                text = if (isSearching) "Recherche…" else "${completeness.percent}%",
                style = MaterialTheme.typography.labelSmall,
                color = Color.Black,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileCompletenessGauge(
    completeness: ProfileCompleteness,
    isSearching: Boolean,
    modifier: Modifier = Modifier
) {
    val accentColor = when {
        completeness.isComplete -> ConfidenceMint
        completeness.completedCount >= 1 -> WarningGold
        else -> MaterialTheme.colorScheme.error
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (completeness.isComplete) ConfidenceMint.copy(alpha = 0.08f)
                else MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.65f)
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Complétude : ${completeness.percent}% (${completeness.completedCount}/${completeness.totalCount})",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (isSearching) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(12.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = "Recherche…",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            } else {
                Text(
                    text = if (completeness.isComplete) "Complet" else "Recherche auto active",
                    style = MaterialTheme.typography.labelSmall,
                    color = accentColor,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        LinearProgressIndicator(
            progress = { completeness.progress },
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(999.dp)),
            color = accentColor,
            trackColor = MaterialTheme.colorScheme.outline
        )

        val criteria = listOf(
            "Nom" to completeness.hasName,
            "Image" to completeness.hasImage
        )

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            criteria.forEach { (label, ok) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                        contentDescription = if (ok) "$label validé" else "$label manquant",
                        tint = if (ok) ConfidenceMint else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (ok) ConfidenceMint else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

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

@Composable
fun EditAnimeTrackRoleDialog(
    track: TrackEntity,
    onSave: (role: AnimeThemeType, number: Int?) -> Unit,
    onDismiss: () -> Unit
) {
    var role by remember(track.id) { mutableStateOf(track.animeThemeType ?: AnimeThemeType.OPENING) }
    var numberText by remember(track.id) { mutableStateOf(track.animeThemeNumber?.toString() ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Type & numéro dans l'animé") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        AnimeThemeType.OPENING to "OP",
                        AnimeThemeType.ENDING to "ED",
                        AnimeThemeType.INSERT_SONG to "Insert",
                        AnimeThemeType.OST to "OST"
                    ).forEach { (itemRole, shortLabel) ->
                        FilterChip(
                            selected = role == itemRole,
                            onClick = { role = itemRole },
                            label = { Text(shortLabel) },
                            modifier = Modifier.testTag("edit_role_chip_${shortLabel.lowercase()}")
                        )
                    }
                }
                if (role == AnimeThemeType.OPENING || role == AnimeThemeType.ENDING) {
                    OutlinedTextField(
                        value = numberText,
                        onValueChange = { v ->
                            if (v.all { it.isDigit() } && v.length <= 2) {
                                numberText = v
                            }
                        },
                        label = { Text("Numéro d'${role.labelFr} (ex: 1, 2, 3)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("edit_role_number_input")
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val num = if (role == AnimeThemeType.OST || role == AnimeThemeType.INSERT_SONG) null else numberText.toIntOrNull()
                    onSave(role, num)
                },
                modifier = Modifier.testTag("edit_role_save_btn")
            ) {
                Text("Enregistrer")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Annuler") }
        }
    )
}

@Composable
fun AddTrackToAnimeDialog(
    animeName: String,
    ostOnly: Boolean = false,
    allLibraryTracks: List<TrackEntity>,
    alreadyAddedTrackIds: Set<Long>,
    currentPlayingTrackId: Long?,
    isPlaying: Boolean,
    onFetchSuggestions: suspend (String) -> Set<String>,
    onTogglePreview: (TrackEntity) -> Unit,
    onAddTracks: (List<AnimeTrackDraft>) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    var sortOption by remember { mutableStateOf(SortOption.A_TO_Z) }
    var selections by remember { mutableStateOf<Map<Long, AnimeTrackDraft>>(emptyMap()) }
    var focusedTrackId by remember { mutableStateOf<Long?>(null) }
    var activeRole by remember { mutableStateOf(if (ostOnly) AnimeThemeType.OST else AnimeThemeType.OPENING) }
    var numberText by remember { mutableStateOf("") }
    var suggestedTitles by remember(animeName) { mutableStateOf<Set<String>>(emptySet()) }

    LaunchedEffect(animeName) {
        suggestedTitles = runCatching { onFetchSuggestions(animeName) }.getOrDefault(emptySet())
    }

    val eligibleTracks = remember(allLibraryTracks, alreadyAddedTrackIds) {
        allLibraryTracks.filter { it.id !in alreadyAddedTrackIds }
    }

    val animeLower = animeName.trim().lowercase()
    val rankedTracks = remember(eligibleTracks, query, animeLower, suggestedTitles, sortOption) {
        val q = query.trim().lowercase()
        val filtered = eligibleTracks.filter { track ->
            q.isEmpty() ||
                track.title.lowercase().contains(q) ||
                track.artist.lowercase().contains(q) ||
                track.fileName.lowercase().contains(q) ||
                track.folderPath.lowercase().contains(q)
        }
        val sortedByOption = sortTracksByOption(filtered, sortOption)
        val withSuggestion = sortedByOption.map { track ->
            val haystack = "${track.title} ${track.fileName} ${track.folderPath} ${track.animeTitle.orEmpty()} ${track.ostWorkTitle.orEmpty()}".lowercase()
            val titleLower = track.title.lowercase()
            val matchesAnime = animeLower.isNotBlank() && haystack.contains(animeLower)
            val matchesOfficialSong = suggestedTitles.any { s ->
                s.length >= 3 && (titleLower.contains(s) || track.fileName.lowercase().contains(s))
            }
            track to (matchesAnime || matchesOfficialSong)
        }
        withSuggestion.filter { it.second } + withSuggestion.filterNot { it.second }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("Ajouter des sons à $animeName")
                Text(
                    "${eligibleTracks.size} morceau(x) disponible(s) (hors déjà assignés à une œuvre)",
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
                    placeholder = { Text("Rechercher dans vos fichiers locaux…") },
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
                        .testTag("add_anime_track_search")
                )

                if (!ostOnly) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        listOf(
                            AnimeThemeType.OPENING to "OP",
                            AnimeThemeType.ENDING to "ED",
                            AnimeThemeType.INSERT_SONG to "Insert",
                            AnimeThemeType.OST to "OST"
                        ).forEach { (role, shortLabel) ->
                            FilterChip(
                                selected = activeRole == role,
                                onClick = {
                                    activeRole = role
                                    val fid = focusedTrackId
                                    if (fid != null) {
                                        selections[fid]?.let { existing ->
                                            val updatedNum = if (role == AnimeThemeType.OST || role == AnimeThemeType.INSERT_SONG) null else existing.themeNumber
                                            selections = selections + (fid to existing.copy(role = role, themeNumber = updatedNum))
                                        }
                                    }
                                },
                                label = { Text(shortLabel) },
                                modifier = Modifier.testTag("anime_role_chip_${shortLabel.lowercase()}")
                            )
                        }
                        if (activeRole == AnimeThemeType.OPENING || activeRole == AnimeThemeType.ENDING) {
                            OutlinedTextField(
                                value = numberText,
                                onValueChange = { value ->
                                    if (value.all { it.isDigit() } && value.length <= 2) {
                                        numberText = value
                                        val fid = focusedTrackId
                                        if (fid != null) {
                                            selections[fid]?.let { existing ->
                                                selections = selections + (fid to existing.copy(themeNumber = value.toIntOrNull()))
                                            }
                                        }
                                    }
                                },
                                label = { Text("N°") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.width(64.dp)
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SortMenuPill(
                        currentOption = sortOption,
                        onSelectOption = { sortOption = it },
                        testTag = "add_anime_track_sort"
                    )
                    if (selections.isNotEmpty()) {
                        val summaryText = if (ostOnly) {
                            "${selections.size} OST"
                        } else {
                            val opCount = selections.values.count { it.role == AnimeThemeType.OPENING }
                            val edCount = selections.values.count { it.role == AnimeThemeType.ENDING }
                            val insCount = selections.values.count { it.role == AnimeThemeType.INSERT_SONG }
                            val ostCount = selections.values.count { it.role == AnimeThemeType.OST }
                            val summary = listOfNotNull(
                                opCount.takeIf { it > 0 }?.let { "$it OP" },
                                edCount.takeIf { it > 0 }?.let { "$it ED" },
                                insCount.takeIf { it > 0 }?.let { "$it Insert" },
                                ostCount.takeIf { it > 0 }?.let { "$it OST" }
                            ).joinToString(" • ")
                            "${selections.size} ($summary)"
                        }
                        Text(
                            text = summaryText,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                if (rankedTracks.isEmpty()) {
                    Text(
                        text = if (eligibleTracks.isEmpty()) {
                            "Tous vos morceaux locaux sont déjà assignés à une œuvre."
                        } else {
                            "Aucun morceau local disponible ne correspond à cette recherche."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 16.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(rankedTracks, key = { it.first.id }) { (track, isSuggested) ->
                            val draft = selections[track.id]
                            val isSelected = draft != null
                            val isFocused = focusedTrackId == track.id
                            val isTrackPlaying = currentPlayingTrackId == track.id && isPlaying
                            Surface(
                                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.52f)
                                else MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .then(
                                        if (isSelected) Modifier.border(
                                            if (isFocused) 1.5.dp else 1.dp,
                                            MaterialTheme.colorScheme.primary,
                                            RoundedCornerShape(12.dp)
                                        ) else Modifier
                                    )
                                    .clickable {
                                        if (draft == null) {
                                            val inferred = if (ostOnly) {
                                                AnimeThemeType.OST
                                            } else {
                                                ProfileEnrichmentEngine.inferSuggestedRoleForAnime(track)
                                            }
                                            val num = if (inferred == AnimeThemeType.OST || ostOnly) null else track.animeThemeNumber
                                            selections = selections + (track.id to AnimeTrackDraft(track, inferred, num))
                                            focusedTrackId = track.id
                                            activeRole = inferred
                                            numberText = num?.toString() ?: ""
                                        } else {
                                            focusedTrackId = track.id
                                            activeRole = draft.role
                                            numberText = draft.themeNumber?.toString() ?: ""
                                        }
                                    }
                                    .testTag("pick_anime_track_${track.id}")
                            ) {
                                Column(modifier = Modifier.padding(8.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Checkbox(
                                            checked = isSelected,
                                            onCheckedChange = { checked ->
                                                if (checked) {
                                                    val inferred = if (ostOnly) {
                                                        AnimeThemeType.OST
                                                    } else {
                                                        ProfileEnrichmentEngine.inferSuggestedRoleForAnime(track)
                                                    }
                                                    val num = if (inferred == AnimeThemeType.OST || ostOnly) null else track.animeThemeNumber
                                                    selections = selections + (track.id to AnimeTrackDraft(track, inferred, num))
                                                    focusedTrackId = track.id
                                                    activeRole = inferred
                                                    numberText = num?.toString() ?: ""
                                                } else {
                                                    selections = selections - track.id
                                                    if (focusedTrackId == track.id) focusedTrackId = null
                                                }
                                            },
                                            modifier = Modifier.size(32.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        TrackCoverArt(track = track, size = 36.dp, cornerRadius = 8.dp)
                                        Spacer(Modifier.width(8.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(
                                                    text = track.title,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f, fill = false)
                                                )
                                                if (isSuggested) {
                                                    Spacer(Modifier.width(6.dp))
                                                    Surface(
                                                        color = StudioCyan.copy(alpha = 0.16f),
                                                        shape = RoundedCornerShape(6.dp)
                                                    ) {
                                                        Row(
                                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                                            verticalAlignment = Alignment.CenterVertically
                                                        ) {
                                                            Icon(
                                                                Icons.Rounded.AutoAwesome,
                                                                null,
                                                                tint = StudioCyan,
                                                                modifier = Modifier.size(10.dp)
                                                            )
                                                            Spacer(Modifier.width(2.dp))
                                                            Text(
                                                                "Suggéré",
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = StudioCyan
                                                            )
                                                        }
                                                    }
                                                }
                                            }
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

                                    if (draft != null && !ostOnly) {
                                        Spacer(Modifier.height(6.dp))
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(start = 36.dp),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            listOf(
                                                AnimeThemeType.OPENING to "OP",
                                                AnimeThemeType.ENDING to "ED",
                                                AnimeThemeType.INSERT_SONG to "Insert",
                                                AnimeThemeType.OST to "OST"
                                            ).forEach { (role, shortLabel) ->
                                                val roleSelected = draft.role == role
                                                Surface(
                                                    color = if (roleSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                                                    shape = RoundedCornerShape(999.dp),
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(999.dp))
                                                        .clickable {
                                                            val updatedNum = if (role == AnimeThemeType.OST || role == AnimeThemeType.INSERT_SONG) null else draft.themeNumber
                                                            selections = selections + (track.id to draft.copy(role = role, themeNumber = updatedNum))
                                                            focusedTrackId = track.id
                                                            activeRole = role
                                                            numberText = updatedNum?.toString() ?: ""
                                                        }
                                                ) {
                                                    Text(
                                                        text = if (roleSelected && draft.themeNumber != null && (role == AnimeThemeType.OPENING || role == AnimeThemeType.ENDING)) {
                                                            "$shortLabel${draft.themeNumber}"
                                                        } else {
                                                            shortLabel
                                                        },
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = if (roleSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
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
            }
        },
        confirmButton = {
            Button(
                onClick = { onAddTracks(selections.values.toList()) },
                enabled = selections.isNotEmpty(),
                modifier = Modifier.testTag("confirm_add_track_to_anime_btn")
            ) {
                Text(
                    if (selections.isEmpty()) "Ajouter" else "Ajouter (${selections.size})"
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Fermer") }
        }
    )
}

@Composable
fun AddTrackToArtistDialog(
    artistName: String,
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

    val artistLower = artistName.trim().lowercase()
    val rankedTracks = remember(eligibleTracks, query, artistLower, sortOption) {
        val q = query.trim().lowercase()
        val filtered = eligibleTracks.filter { track ->
            q.isEmpty() ||
                track.title.lowercase().contains(q) ||
                track.artist.lowercase().contains(q) ||
                track.fileName.lowercase().contains(q)
        }
        val sortedByOption = sortTracksByOption(filtered, sortOption)
        val withSuggestion = sortedByOption.map { track ->
            val haystack = "${track.artist} ${track.title} ${track.fileName}".lowercase()
            val matches = artistLower.isNotBlank() && haystack.contains(artistLower)
            track to matches
        }
        withSuggestion.filter { it.second } + withSuggestion.filterNot { it.second }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("Ajouter des sons à $artistName")
                Text(
                    "${eligibleTracks.size} morceau(x) disponible(s) (hors déjà associés à un artiste)",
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
                        .testTag("add_artist_track_search")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SortMenuPill(
                        currentOption = sortOption,
                        onSelectOption = { sortOption = it },
                        testTag = "add_artist_track_sort"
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

                if (rankedTracks.isEmpty()) {
                    Text(
                        text = if (eligibleTracks.isEmpty()) {
                            "Tous vos morceaux locaux sont déjà associés à un artiste."
                        } else {
                            "Aucun morceau local disponible ne correspond à cette recherche."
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
                        items(rankedTracks, key = { it.first.id }) { (track, isSuggested) ->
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
                                    .testTag("pick_artist_track_${track.id}")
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
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = track.title,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            if (isSuggested) {
                                                Spacer(Modifier.width(6.dp))
                                                Surface(
                                                    color = StudioCyan.copy(alpha = 0.16f),
                                                    shape = RoundedCornerShape(6.dp)
                                                ) {
                                                    Text(
                                                        "Suggéré",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = StudioCyan,
                                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                                    )
                                                }
                                            }
                                        }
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
                modifier = Modifier.testTag("confirm_add_track_to_artist_btn")
            ) {
                Text(
                    if (selectedTracks.isEmpty()) "Associer" else "Associer (${selectedTracks.size})"
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Fermer") }
        }
    )
}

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




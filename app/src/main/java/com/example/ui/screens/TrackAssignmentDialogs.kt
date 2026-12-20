package com.example.ui.screens

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.TrackEntity
import com.example.data.recognition.ProfileEnrichmentEngine
import com.example.domain.model.AnimeThemeType
import com.example.domain.model.AnimeTrackDraft
import com.example.domain.model.SortOption
import com.example.ui.components.SortMenuPill
import com.example.ui.components.TrackCoverArt
import com.example.ui.components.formatDurationMs
import com.example.ui.components.sortTracksByOption
import com.example.ui.theme.StudioCyan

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

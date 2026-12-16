package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.TrackEntity
import com.example.data.local.computeCompleteness
import com.example.data.lyrics.SyncedLyricsCodec
import com.example.data.recognition.SourceFieldCategory
import com.example.data.recognition.SourceRotationCodec
import com.example.domain.model.AnimeThemeType
import com.example.domain.model.ConfidenceStatus
import com.example.domain.model.IdentificationField
import com.example.domain.model.IdentificationFilter
import com.example.domain.model.LyricsFormat
import com.example.domain.model.RecognitionMode
import com.example.domain.model.ScrollPositionState
import com.example.domain.model.WorkCategory
import com.example.ui.components.CompletenessProgressGauge
import com.example.ui.components.ConfidencePill
import com.example.ui.components.IdentificationFilterBar
import com.example.ui.components.ModeBadge
import com.example.ui.components.OneUiContentSheet
import com.example.ui.components.TrackCoverArt
import com.example.ui.components.formatDurationMs
import com.example.ui.components.matchesIdentificationFilter
import com.example.ui.components.rememberPersistedLazyListState
import com.example.ui.theme.ConfidenceMint
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.WarningGold
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun IdentificationScreen(
    tracks: List<TrackEntity>,
    existingArtistNames: List<String>,
    identifyingIds: Set<Long>,
    autoResearchActive: Boolean,
    focusedTrackId: Long?,
    currentPlayingTrackId: Long?,
    isPlaying: Boolean,
    persistedFilterKey: String? = null,
    onPersistFilterKey: (String) -> Unit = {},
    savedScrollPositions: Map<String, ScrollPositionState> = emptyMap(),
    onSaveScroll: (String, Int, Int) -> Unit = { _, _, _ -> },
    onTogglePlayPreview: (TrackEntity) -> Unit,
    onReIdentify: (TrackEntity, RecognitionMode?) -> Unit,
    onReIdentifyField: (TrackEntity, IdentificationField) -> Unit,
    onReIdentifyAllIncomplete: () -> Unit,
    onCopyLocalImage: suspend (Uri, String) -> String?,
    onSaveAndConfirm: (TrackEntity, Boolean) -> Unit,
    onSaveAndConfirmChoice: (TrackEntity, Boolean, Boolean) -> Unit = { t, w, _ -> onSaveAndConfirm(t, w) },
    onExportLrc: (TrackEntity) -> Unit = {},
    onExportLyrics: (TrackEntity, LyricsFormat) -> Unit = { t, _ -> onExportLrc(t) },
    onImportSyncedLyrics: (TrackEntity) -> Unit = {},
    onOpenArtist: (String) -> Unit = {},
    onOpenWork: (String, WorkCategory?) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val persistedFilter = remember(persistedFilterKey) {
        persistedFilterKey?.let { key ->
            runCatching { IdentificationFilter.valueOf(key) }.getOrNull()
        } ?: IdentificationFilter.ALL
    }
    var localFilter by rememberSaveable { mutableStateOf(persistedFilter) }
    LaunchedEffect(persistedFilterKey) {
        if (persistedFilterKey != null) {
            localFilter = persistedFilter
        }
    }
    val selectedFilter = if (persistedFilterKey != null) persistedFilter else localFilter

    val incompleteTracks = remember(tracks) {
        tracks.filter { !it.computeCompleteness().isComplete }
    }
    val displayList = remember(tracks, selectedFilter) {
        tracks.filter { it.matchesIdentificationFilter(selectedFilter) }
    }
    val listState = rememberPersistedLazyListState(
        scrollKey = "identification_list",
        savedPositions = savedScrollPositions,
        itemCount = displayList.size,
        onSaveScroll = onSaveScroll
    )

    var editingTrack by remember { mutableStateOf<TrackEntity?>(null) }
    var handledFocusedId by rememberSaveable { mutableStateOf<Long?>(null) }

    LaunchedEffect(focusedTrackId, tracks) {
        if (focusedTrackId != null && focusedTrackId != handledFocusedId) {
            val target = tracks.firstOrNull { it.id == focusedTrackId }
            if (target != null) {
                localFilter = IdentificationFilter.ALL
                onPersistFilterKey(IdentificationFilter.ALL.name)
                editingTrack = target
                handledFocusedId = focusedTrackId
            }
        }
    }

    LaunchedEffect(focusedTrackId, displayList.size) {
        if (focusedTrackId != null) {
            val idx = displayList.indexOfFirst { it.id == focusedTrackId }
            if (idx >= 0) {
                listState.scrollToItem(idx)
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                "Touchez un morceau pour l'écouter, relancer tout ou un seul champ, ou corriger manuellement.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Button(
                onClick = onReIdentifyAllIncomplete,
                enabled = incompleteTracks.isNotEmpty() && !autoResearchActive,
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("relaunch_all_research_btn")
            ) {
                if (autoResearchActive) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Recherche en cours…")
                } else {
                    Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (incompleteTracks.isNotEmpty()) {
                            "Compléter les fiches (${incompleteTracks.size})"
                        } else {
                            "Toutes les fiches sont complètes"
                        }
                    )
                }
            }
        }

        IdentificationFilterBar(
            selectedFilter = selectedFilter,
            onSelectFilter = {
                localFilter = it
                onPersistFilterKey(it.name)
            },
            modifier = Modifier.padding(bottom = 6.dp),
            testTagPrefix = "id_screen_filter"
        )

        OneUiContentSheet {
            if (displayList.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(Icons.Rounded.AutoAwesome, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(40.dp))
                    Spacer(Modifier.height(8.dp))
                    Text("Aucun morceau dans cette catégorie", style = MaterialTheme.typography.titleMedium)
                }
            } else {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(16.dp, 12.dp, 16.dp, 96.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(displayList, key = { it.id }) { track ->
                        val isBusy = track.id in identifyingIds
                        val isThisTrackPlaying = currentPlayingTrackId == track.id && isPlaying
                        val isThisTrackLoaded = currentPlayingTrackId == track.id
                        val completeness = track.computeCompleteness()

                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = if (isThisTrackLoaded) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)
                                } else MaterialTheme.colorScheme.surfaceVariant
                            ),
                            border = if (isThisTrackLoaded) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .clickable { onTogglePlayPreview(track) }
                                .testTag("id_card_${track.id}")
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    TrackCoverArt(track = track, size = 56.dp)
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(track.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            if (track.artist.isNotBlank()) {
                                                Text(
                                                    text = track.artist,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    textDecoration = TextDecoration.Underline,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(4.dp))
                                                        .clickable { onOpenArtist(track.artist) }
                                                        .weight(1f, fill = false)
                                                )
                                            } else {
                                                Text(
                                                    text = "Artiste inconnu",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Text(
                                                text = "• ${formatDurationMs(track.durationMs)}",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        val workTarget: Pair<String, WorkCategory?>? = when (track.recognitionMode) {
                                            RecognitionMode.ANIME -> track.animeTitle?.takeIf { it.isNotBlank() }?.let {
                                                it to WorkCategory.ANIME
                                            }
                                            RecognitionMode.OST -> track.ostWorkTitle?.takeIf { it.isNotBlank() }?.let { ost ->
                                                val cat = when {
                                                    track.ostWorkType.equals("Film", ignoreCase = true) -> WorkCategory.FILM
                                                    track.ostWorkType.equals("Série", ignoreCase = true) -> WorkCategory.SERIES
                                                    else -> null
                                                }
                                                ost to cat
                                            }
                                            RecognitionMode.CLASSIC_MUSIC -> null
                                        }
                                        val workOrigin = when (track.recognitionMode) {
                                            RecognitionMode.ANIME -> track.animeTitle?.let { anime ->
                                                val suffix = track.animeThemeType?.let { t ->
                                                    " • ${t.labelFr}${track.animeThemeNumber?.let { " $it" } ?: ""}"
                                                }.orEmpty()
                                                "Animé : $anime$suffix"
                                            }
                                            RecognitionMode.OST -> track.ostWorkTitle?.let { "Œuvre : $it" }
                                            RecognitionMode.CLASSIC_MUSIC -> null
                                        }
                                        if (!workOrigin.isNullOrBlank() && workTarget != null) {
                                            Text(
                                                text = workOrigin,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.primary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(4.dp))
                                                    .clickable { onOpenWork(workTarget.first, workTarget.second) }
                                            )
                                        }
                                        Spacer(Modifier.height(4.dp))
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            ModeBadge(track.recognitionMode)
                                            ConfidencePill(track.confidenceStatus, track.confidenceScore)
                                        }
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    IconButton(
                                        onClick = { onTogglePlayPreview(track) },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (isThisTrackPlaying) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.surfaceVariant
                                            )
                                            .testTag("id_play_btn_${track.id}")
                                    ) {
                                        Icon(
                                            imageVector = if (isThisTrackPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                            contentDescription = if (isThisTrackPlaying) "Mettre en pause" else "Écouter pour vérifier",
                                            tint = if (isThisTrackPlaying) MaterialTheme.colorScheme.onPrimary
                                            else MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }

                                CompletenessProgressGauge(
                                    completeness = completeness,
                                    isSearching = isBusy,
                                    attempts = track.researchAttempts,
                                    selectedMode = track.recognitionMode,
                                    modifier = Modifier.testTag("completeness_gauge_${track.id}")
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            onReIdentify(
                                                track,
                                                if (track.modeValidated) track.recognitionMode else null
                                            )
                                        },
                                        enabled = !isBusy,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("relaunch_track_btn_${track.id}")
                                    ) {
                                        if (isBusy) {
                                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                        } else {
                                            Icon(Icons.Rounded.Search, null, modifier = Modifier.size(16.dp))
                                        }
                                        Spacer(Modifier.width(6.dp))
                                        Text("Relancer")
                                    }
                                    OutlinedButton(
                                        onClick = { editingTrack = track },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("edit_track_btn_${track.id}")
                                    ) {
                                        Icon(Icons.Rounded.Edit, null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Corriger")
                                    }
                                    if (!completeness.isComplete || track.confidenceStatus != ConfidenceStatus.CONFIRMED_USER) {
                                        Button(
                                            onClick = {
                                                if (completeness.isComplete) {
                                                    onSaveAndConfirmChoice(track.copy(modeValidated = true), true, false)
                                                } else {
                                                    editingTrack = track
                                                }
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("confirm_track_btn_${track.id}")
                                        ) {
                                            Icon(Icons.Rounded.Check, null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(if (completeness.isComplete) "Valider" else "Compléter")
                                        }
                                    }
                                }

                                // Per-field quick single-element relaunch row
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    IdentificationField.entries.forEach { field ->
                                        Surface(
                                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                                            shape = RoundedCornerShape(999.dp),
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(999.dp))
                                                .clickable(enabled = !isBusy) { onReIdentifyField(track, field) }
                                                .testTag("relaunch_field_${track.id}_${field.name.lowercase()}")
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Icon(
                                                    Icons.Rounded.Refresh,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(12.dp)
                                                )
                                                Text(
                                                    text = field.labelFr,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurface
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
    }

    editingTrack?.let { target ->
        val isTargetPlaying = currentPlayingTrackId == target.id && isPlaying
        TrackEditDialog(
            track = target,
            existingArtistNames = existingArtistNames,
            isPlaying = isTargetPlaying,
            onTogglePlay = { onTogglePlayPreview(target) },
            onCopyLocalImage = onCopyLocalImage,
            onSearchWithMode = { updatedDraft, mode ->
                onReIdentify(updatedDraft, mode)
                editingTrack = null
            },
            onReIdentifyField = { updatedDraft, field ->
                onReIdentifyField(updatedDraft, field)
                editingTrack = null
            },
            onSave = { updated, writeToFile, resetAssociated ->
                onSaveAndConfirmChoice(updated, writeToFile, resetAssociated)
                editingTrack = null
            },
            onImportSyncedLyrics = { onImportSyncedLyrics(target) },
            onExportLyrics = onExportLyrics,
            onDismiss = { editingTrack = null }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TrackEditDialog(
    track: TrackEntity,
    existingArtistNames: List<String>,
    isPlaying: Boolean,
    onTogglePlay: () -> Unit,
    onCopyLocalImage: suspend (Uri, String) -> String?,
    onSearchWithMode: (TrackEntity, RecognitionMode?) -> Unit,
    onReIdentifyField: (TrackEntity, IdentificationField) -> Unit,
    onSave: (TrackEntity, Boolean, Boolean) -> Unit,
    onImportSyncedLyrics: () -> Unit,
    onExportLyrics: (TrackEntity, LyricsFormat) -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var mode by remember { mutableStateOf(track.recognitionMode) }
    var modeValidated by remember { mutableStateOf(track.modeValidated) }
    var title by remember { mutableStateOf(track.title) }
    var artist by remember { mutableStateOf(track.artist) }
    var animeTitle by remember { mutableStateOf(track.animeTitle.orEmpty()) }
    var animeType by remember { mutableStateOf(track.animeThemeType ?: AnimeThemeType.OPENING) }
    var animeNumStr by remember { mutableStateOf(track.animeThemeNumber?.toString().orEmpty()) }
    var ostWork by remember { mutableStateOf(track.ostWorkTitle.orEmpty()) }
    var ostType by remember { mutableStateOf(track.ostWorkType ?: "Série / Film") }
    var versionTag by remember { mutableStateOf(track.versionTag.orEmpty()) }
    var localArtPath by remember { mutableStateOf(track.artworkLocalPath) }
    var removeArtwork by remember { mutableStateOf(false) }
    var removeLyrics by remember { mutableStateOf(false) }
    var writeToFile by remember { mutableStateOf(true) }
    var showRenameResetChoice by remember { mutableStateOf(false) }
    var showExportMenu by remember { mutableStateOf(false) }

    val artPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val copied = onCopyLocalImage(uri, "track_${track.id}")
                if (copied != null) {
                    localArtPath = copied
                    removeArtwork = false
                }
            }
        }
    }

    val titleChanged = title.trim().isNotBlank() && !title.trim().equals(track.title.trim(), ignoreCase = true)

    val matchingArtists = remember(artist, existingArtistNames) {
        val q = artist.trim().lowercase()
        existingArtistNames.filter { name ->
            q.isEmpty() || name.lowercase().contains(q)
        }.take(12)
    }
    val isNewArtist = remember(artist, existingArtistNames) {
        val trimmed = artist.trim()
        trimmed.isNotBlank() && existingArtistNames.none { it.equals(trimmed, ignoreCase = true) }
    }

    val draftTrack = track.copy(
        recognitionMode = mode,
        modeValidated = true,
        title = title.trim().ifBlank { track.title },
        artist = artist.trim(),
        singer = "",
        album = "",
        year = null,
        plainLyrics = null,
        syncedLyricsLrc = if (removeLyrics) null else track.syncedLyricsLrc,
        lyricsSource = if (removeLyrics) null else track.lyricsSource,
        versionTag = versionTag.trim().ifBlank { null },
        artworkLocalPath = if (removeArtwork) null else localArtPath,
        artworkRemoteUrl = if (removeArtwork) null else track.artworkRemoteUrl,
        animeTitle = if (mode == RecognitionMode.ANIME) animeTitle.trim().ifBlank { null } else null,
        animeSeasonOrArc = null,
        animeThemeType = if (mode == RecognitionMode.ANIME) animeType else if (mode == RecognitionMode.OST) AnimeThemeType.OST else null,
        animeThemeNumber = if (mode == RecognitionMode.ANIME && (animeType == AnimeThemeType.OPENING || animeType == AnimeThemeType.ENDING)) {
            animeNumStr.trim().toIntOrNull()
        } else null,
        ostWorkTitle = if (mode == RecognitionMode.OST) ostWork.trim().ifBlank { null } else null,
        ostWorkType = if (mode == RecognitionMode.OST) ostType.trim().ifBlank { null } else null
    ).let { base ->
        var rotated = SourceRotationCodec.pruneExpiredRejections(base)
        if (removeArtwork) {
            rotated = SourceRotationCodec.withRejectedCurrentSource(rotated, SourceFieldCategory.ARTWORK)
        }
        if (removeLyrics) {
            rotated = SourceRotationCodec.withRejectedCurrentSource(rotated, SourceFieldCategory.LYRICS)
        }
        rotated
    }
    val draftCompleteness = draftTrack.computeCompleteness()
    val hasSyncedLyrics = !removeLyrics && SyncedLyricsCodec.hasValidSyncedTimecodes(track.syncedLyricsLrc)
    val syncedLineCount = remember(track.syncedLyricsLrc, removeLyrics) {
        if (hasSyncedLyrics) SyncedLyricsCodec.parseSynced(track.syncedLyricsLrc).size else 0
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Écouter, Modifier & Compléter") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onTogglePlay,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_dialog_play_btn")
                ) {
                    Icon(
                        if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = null
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(if (isPlaying) "Mettre en pause" else "Écouter ce morceau")
                }

                CompletenessProgressGauge(
                    completeness = draftCompleteness,
                    isSearching = false,
                    attempts = track.researchAttempts,
                    selectedMode = mode
                )

                // Local track artwork picker
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    TrackCoverArt(
                        track = draftTrack,
                        size = 64.dp,
                        cornerRadius = 14.dp
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                artPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            shape = RoundedCornerShape(999.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("track_edit_pick_local_image_btn")
                        ) {
                            Icon(Icons.Rounded.PhotoLibrary, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Image locale")
                        }
                        if (!removeArtwork && (!localArtPath.isNullOrBlank() || !track.artworkRemoteUrl.isNullOrBlank())) {
                            TextButton(
                                onClick = {
                                    removeArtwork = true
                                    localArtPath = null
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

                Text(
                    if (modeValidated) "Type (validé)" else "Type (à confirmer : Animé, Musique ou OST)",
                    style = MaterialTheme.typography.labelLarge
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    RecognitionMode.entries.forEach { m ->
                        FilterChip(
                            selected = mode == m,
                            onClick = {
                                mode = m
                                modeValidated = true
                            },
                            label = { Text(m.shortLabel) }
                        )
                    }
                }

                OutlinedButton(
                    onClick = { onSearchWithMode(draftTrack, null) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dialog_relaunch_auto_btn")
                ) {
                    Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Relancer toute la recherche")
                }
                OutlinedButton(
                    onClick = { onSearchWithMode(draftTrack, mode) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dialog_relaunch_mode_btn")
                ) {
                    Icon(Icons.Rounded.Search, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Relancer en ${mode.shortLabel}")
                }

                Text(
                    text = "Relancer un seul élément :",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IdentificationField.entries.forEach { field ->
                        OutlinedButton(
                            onClick = { onReIdentifyField(draftTrack, field) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier.testTag("dialog_relaunch_field_${field.name.lowercase()}")
                        ) {
                            Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(field.labelFr, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Titre") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("track_edit_title_input")
                )

                if (titleChanged) {
                    Surface(
                        color = StudioCyan.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.Info, null, tint = StudioCyan, modifier = Modifier.size(16.dp))
                            Text(
                                text = "Titre modifié : vous pourrez choisir de conserver ou réinitialiser les infos associées lors de l'enregistrement.",
                                style = MaterialTheme.typography.bodySmall,
                                color = StudioCyan
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = artist,
                    onValueChange = { artist = it },
                    label = { Text("Artiste (existant ou nouveau)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("track_edit_artist_input")
                )

                if (matchingArtists.isNotEmpty()) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(matchingArtists) { candidate ->
                            FilterChip(
                                selected = artist.trim().equals(candidate, ignoreCase = true),
                                onClick = { artist = candidate },
                                label = { Text(candidate, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                            )
                        }
                    }
                }

                if (isNewArtist) {
                    Text(
                        text = "Nouvel artiste « ${artist.trim()} » sera créé automatiquement avec ce morceau.",
                        style = MaterialTheme.typography.labelSmall,
                        color = StudioCyan
                    )
                }

                // Synced lyrics import & export card
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                            Text(
                                text = when {
                                    hasSyncedLyrics -> "Paroles synchronisées : $syncedLineCount ligne(s) horodatée(s)"
                                    removeLyrics -> "Paroles retirées — la relance cherchera sur d'autres pistes."
                                    else -> "Aucune parole synchronisée (seuls les formats horodatés sont acceptés)"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = when {
                                    hasSyncedLyrics -> ConfidenceMint
                                    removeLyrics -> WarningGold
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        removeLyrics = false
                                        onImportSyncedLyrics()
                                    },
                                    shape = RoundedCornerShape(999.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("identify_import_lyrics_btn")
                                ) {
                                    Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Importer")
                                }
                                if (hasSyncedLyrics) {
                                    Box(modifier = Modifier.weight(1f)) {
                                        OutlinedButton(
                                            onClick = { showExportMenu = true },
                                            shape = RoundedCornerShape(999.dp),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("identify_export_lrc_btn")
                                        ) {
                                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Exporter")
                                        }
                                        DropdownMenu(
                                            expanded = showExportMenu,
                                            onDismissRequest = { showExportMenu = false }
                                        ) {
                                            LyricsFormat.entries.forEach { format ->
                                                DropdownMenuItem(
                                                    text = { Text(format.labelFr) },
                                                    onClick = {
                                                        showExportMenu = false
                                                        onExportLyrics(draftTrack, format)
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            if (hasSyncedLyrics) {
                                TextButton(
                                    onClick = { removeLyrics = true },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier.testTag("track_edit_remove_lyrics_btn")
                                ) {
                                    Icon(
                                        Icons.Rounded.Delete,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = "Retirer les paroles",
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }

                if (mode == RecognitionMode.ANIME) {
                    OutlinedTextField(value = animeTitle, onValueChange = { animeTitle = it }, label = { Text("Anime concerné") }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AnimeThemeType.entries.forEach { t ->
                            FilterChip(
                                selected = animeType == t,
                                onClick = { animeType = t },
                                label = { Text(t.labelFr) }
                            )
                        }
                    }
                    if (animeType == AnimeThemeType.OPENING || animeType == AnimeThemeType.ENDING) {
                        OutlinedTextField(value = animeNumStr, onValueChange = { animeNumStr = it }, label = { Text("Numéro OP/ED") }, singleLine = true)
                    }
                }

                if (mode == RecognitionMode.OST) {
                    OutlinedTextField(value = ostWork, onValueChange = { ostWork = it }, label = { Text("Œuvre d'origine (Film ou Série)") }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Film", "Série").forEach { kind ->
                            FilterChip(
                                selected = ostType.equals(kind, ignoreCase = true),
                                onClick = { ostType = kind },
                                label = { Text(kind) }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = versionTag,
                    onValueChange = { versionTag = it },
                    label = { Text("Version (TV Size, Remix, Sped Up…)") },
                    singleLine = true
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable { writeToFile = !writeToFile }
                ) {
                    Checkbox(checked = writeToFile, onCheckedChange = { writeToFile = it })
                    Text("Écrire directement dans le fichier audio si possible", style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (titleChanged) {
                        showRenameResetChoice = true
                    } else {
                        onSave(draftTrack, writeToFile, false)
                    }
                },
                modifier = Modifier.testTag("edit_dialog_confirm_btn")
            ) {
                Text(
                    when {
                        titleChanged -> "Continuer"
                        draftCompleteness.isComplete -> "Valider 100%"
                        else -> "Enregistrer (${draftCompleteness.percent}%)"
                    }
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Annuler") }
        }
    )

    if (showRenameResetChoice) {
        AlertDialog(
            onDismissRequest = { showRenameResetChoice = false },
            title = { Text("Titre modifié") },
            text = {
                Text(
                    "Souhaitez-vous conserver les informations actuelles associées à ce morceau (pochette, artiste, œuvre, paroles) ou tout réinitialiser pour relancer la recherche ?"
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showRenameResetChoice = false
                        onSave(draftTrack, writeToFile, false)
                    },
                    modifier = Modifier.testTag("rename_keep_metadata_btn")
                ) {
                    Text("Conserver les infos")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(
                        onClick = { showRenameResetChoice = false },
                        modifier = Modifier.testTag("rename_cancel_choice_btn")
                    ) {
                        Text("Annuler")
                    }
                    OutlinedButton(
                        onClick = {
                            showRenameResetChoice = false
                            onSave(draftTrack, writeToFile, true)
                        },
                        modifier = Modifier.testTag("rename_reset_metadata_btn")
                    ) {
                        Text("Réinitialiser")
                    }
                }
            }
        )
    }
}

package com.example.ui.screens

import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material.icons.rounded.Close
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.border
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
import androidx.compose.material3.ButtonDefaults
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
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                    contentColor = MaterialTheme.colorScheme.primary,
                    disabledContainerColor = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.05f)
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .testTag("relaunch_all_research_btn")
            ) {
                if (autoResearchActive) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.primary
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
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.09f)
                                } else androidx.compose.ui.graphics.Color.White.copy(alpha = 0.045f)
                            ),
                            border = BorderStroke(
                                1.dp,
                                if (isThisTrackLoaded) MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                                else androidx.compose.ui.graphics.Color.White.copy(alpha = 0.06f)
                            ),
                            shape = RoundedCornerShape(18.dp),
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

                                var showFields by remember(track.id) { mutableStateOf(false) }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IdActionPill(
                                        label = "Relancer",
                                        icon = if (isBusy) null else Icons.Rounded.Search,
                                        busy = isBusy,
                                        enabled = !isBusy,
                                        tag = "relaunch_track_btn_${track.id}",
                                        modifier = Modifier.weight(1f)
                                    ) { onReIdentify(track, if (track.modeValidated) track.recognitionMode else null) }
                                    IdActionPill(
                                        label = "Corriger",
                                        icon = Icons.Rounded.Edit,
                                        tag = "edit_track_btn_${track.id}",
                                        modifier = Modifier.weight(1f)
                                    ) { editingTrack = track }
                                    if (!completeness.isComplete || track.confidenceStatus != ConfidenceStatus.CONFIRMED_USER) {
                                        IdActionPill(
                                            label = if (completeness.isComplete) "Valider" else "Compléter",
                                            icon = Icons.Rounded.Check,
                                            filled = true,
                                            tag = "confirm_track_btn_${track.id}",
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            if (completeness.isComplete) {
                                                onSaveAndConfirmChoice(track.copy(modeValidated = true), true, false)
                                            } else {
                                                editingTrack = track
                                            }
                                        }
                                    }
                                    IconButton(
                                        onClick = { showFields = !showFields },
                                        modifier = Modifier.size(36.dp).testTag("id_fields_toggle_${track.id}")
                                    ) {
                                        Icon(
                                            Icons.Rounded.Tune,
                                            contentDescription = "Relancer un seul champ",
                                            tint = if (showFields) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }

                                // Relance d'un seul champ : repliée par défaut pour alléger la liste
                                androidx.compose.animation.AnimatedVisibility(visible = showFields) {
                                    FlowRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        IdentificationField.entries.forEach { field ->
                                            Row(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(999.dp))
                                                    .background(androidx.compose.ui.graphics.Color.White.copy(alpha = 0.06f))
                                                    .clickable(enabled = !isBusy) { onReIdentifyField(track, field) }
                                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                                                    .testTag("relaunch_field_${track.id}_${field.name.lowercase()}"),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Icon(Icons.Rounded.Refresh, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(12.dp))
                                                Text(field.labelFr, style = MaterialTheme.typography.labelSmall)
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

@OptIn(ExperimentalLayoutApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)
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

    val accent = MaterialTheme.colorScheme.primary
    val fieldShape = RoundedCornerShape(14.dp)
    val fieldColors = OutlinedTextFieldDefaults.colors(
        unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
        focusedBorderColor = accent,
        unfocusedContainerColor = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.04f),
        focusedContainerColor = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.06f)
    )
    val confirmLabel = when {
        titleChanged -> "Continuer"
        draftCompleteness.isComplete -> "Valider 100%"
        else -> "Enregistrer (${draftCompleteness.percent}%)"
    }

    androidx.compose.material3.ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.background,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        dragHandle = null
    ) {
        Surface(
            color = MaterialTheme.colorScheme.background,
            modifier = Modifier.fillMaxHeight().fillMaxWidth().testTag("track_edit_sheet")
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Barre du haut : fermer + titre
                Row(
                    modifier = Modifier.fillMaxWidth().statusBarsPadding().height(60.dp).padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onDismiss, modifier = Modifier.testTag("track_edit_close_btn")) {
                        Icon(Icons.Rounded.Close, contentDescription = "Fermer")
                    }
                    Text(
                        "Modifier le morceau",
                        fontFamily = com.example.ui.theme.SoraFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp,
                        modifier = Modifier.weight(1f).padding(start = 4.dp)
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // En-tête : pochette, aperçu, lecture, jauge
                    EditSection {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            TrackCoverArt(track = draftTrack, size = 72.dp, cornerRadius = 16.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(draftTrack.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(
                                    draftTrack.artist.ifBlank { "Artiste inconnu" },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = onTogglePlay,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(accent)
                                    .testTag("edit_dialog_play_btn")
                            ) {
                                Icon(
                                    if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (isPlaying) "Mettre en pause" else "Écouter ce morceau",
                                    tint = MaterialTheme.colorScheme.onPrimary
                                )
                            }
                        }
                        CompletenessProgressGauge(
                            completeness = draftCompleteness,
                            isSearching = false,
                            attempts = track.researchAttempts,
                            selectedMode = mode
                        )
                    }

                    // Type
                    EditSection(title = if (modeValidated) "Type" else "Type · à confirmer") {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            RecognitionMode.entries.forEach { m ->
                                val selected = mode == m
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(40.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (selected) accent.copy(alpha = 0.18f) else androidx.compose.ui.graphics.Color.White.copy(alpha = 0.05f))
                                        .border(1.dp, if (selected) accent else androidx.compose.ui.graphics.Color.Transparent, RoundedCornerShape(12.dp))
                                        .clickable { mode = m; modeValidated = true }
                                        .testTag("track_edit_mode_${m.name.lowercase()}"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(m.shortLabel, color = if (selected) accent else MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                }
                            }
                        }
                    }

                    // Informations
                    EditSection(title = "Informations") {
                        OutlinedTextField(
                            value = title,
                            onValueChange = { title = it },
                            label = { Text("Titre") },
                            singleLine = true,
                            shape = fieldShape,
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth().testTag("track_edit_title_input")
                        )
                        androidx.compose.animation.AnimatedVisibility(visible = titleChanged) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(StudioCyan.copy(alpha = 0.12f))
                                    .padding(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.Info, null, tint = StudioCyan, modifier = Modifier.size(16.dp))
                                Text(
                                    "Titre modifié : tu choisiras de conserver ou réinitialiser les infos associées à l'enregistrement.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = StudioCyan
                                )
                            }
                        }
                        OutlinedTextField(
                            value = artist,
                            onValueChange = { artist = it },
                            label = { Text("Artiste (existant ou nouveau)") },
                            singleLine = true,
                            shape = fieldShape,
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth().testTag("track_edit_artist_input")
                        )
                        if (matchingArtists.isNotEmpty()) {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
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
                                "« ${artist.trim()} » sera créé comme nouvel artiste.",
                                style = MaterialTheme.typography.labelSmall,
                                color = StudioCyan
                            )
                        }
                        if (mode == RecognitionMode.ANIME) {
                            OutlinedTextField(
                                value = animeTitle, onValueChange = { animeTitle = it }, label = { Text("Anime concerné") },
                                singleLine = true, shape = fieldShape, colors = fieldColors, modifier = Modifier.fillMaxWidth()
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(AnimeThemeType.entries.toList()) { t ->
                                    FilterChip(selected = animeType == t, onClick = { animeType = t }, label = { Text(t.labelFr) })
                                }
                            }
                            if (animeType == AnimeThemeType.OPENING || animeType == AnimeThemeType.ENDING) {
                                OutlinedTextField(
                                    value = animeNumStr, onValueChange = { animeNumStr = it }, label = { Text("Numéro OP/ED") },
                                    singleLine = true, shape = fieldShape, colors = fieldColors, modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                        if (mode == RecognitionMode.OST) {
                            OutlinedTextField(
                                value = ostWork, onValueChange = { ostWork = it }, label = { Text("Œuvre d'origine (Film ou Série)") },
                                singleLine = true, shape = fieldShape, colors = fieldColors, modifier = Modifier.fillMaxWidth()
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf("Film", "Série").forEach { kind ->
                                    FilterChip(selected = ostType.equals(kind, ignoreCase = true), onClick = { ostType = kind }, label = { Text(kind) })
                                }
                            }
                        }
                        OutlinedTextField(
                            value = versionTag,
                            onValueChange = { versionTag = it },
                            label = { Text("Version (TV Size, Remix, Sped Up…)") },
                            singleLine = true,
                            shape = fieldShape,
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    // Pochette
                    EditSection(title = "Pochette") {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedButton(
                                onClick = {
                                    artPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                },
                                shape = RoundedCornerShape(999.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                modifier = Modifier.testTag("track_edit_pick_local_image_btn")
                            ) {
                                Icon(Icons.Rounded.PhotoLibrary, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Image locale")
                            }
                            if (!removeArtwork && (!localArtPath.isNullOrBlank() || !track.artworkRemoteUrl.isNullOrBlank())) {
                                TextButton(onClick = { removeArtwork = true; localArtPath = null }) {
                                    Icon(Icons.Rounded.Delete, null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.error)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Retirer", color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }

                    // Paroles
                    EditSection(title = "Paroles") {
                        Text(
                            text = when {
                                hasSyncedLyrics -> "$syncedLineCount ligne(s) synchronisée(s)"
                                removeLyrics -> "Paroles retirées — la relance cherchera ailleurs."
                                else -> "Aucune parole synchronisée (formats horodatés uniquement)"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = when {
                                hasSyncedLyrics -> ConfidenceMint
                                removeLyrics -> WarningGold
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = { removeLyrics = false; onImportSyncedLyrics() },
                                shape = RoundedCornerShape(999.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.testTag("identify_import_lyrics_btn")
                            ) {
                                Icon(Icons.Rounded.UploadFile, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Importer")
                            }
                            if (hasSyncedLyrics) {
                                Box {
                                    OutlinedButton(
                                        onClick = { showExportMenu = true },
                                        shape = RoundedCornerShape(999.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        modifier = Modifier.testTag("identify_export_lrc_btn")
                                    ) {
                                        Icon(Icons.Rounded.Download, null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Exporter")
                                    }
                                    DropdownMenu(expanded = showExportMenu, onDismissRequest = { showExportMenu = false }) {
                                        LyricsFormat.entries.forEach { format ->
                                            DropdownMenuItem(
                                                text = { Text(format.labelFr) },
                                                onClick = { showExportMenu = false; onExportLyrics(draftTrack, format) }
                                            )
                                        }
                                    }
                                }
                                TextButton(
                                    onClick = { removeLyrics = true },
                                    modifier = Modifier.testTag("track_edit_remove_lyrics_btn")
                                ) {
                                    Icon(Icons.Rounded.Delete, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Retirer", color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }

                    // Relancer la recherche
                    EditSection(title = "Relancer la recherche") {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = { onSearchWithMode(draftTrack, null) },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f).testTag("dialog_relaunch_auto_btn")
                            ) {
                                Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Tout", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = { onSearchWithMode(draftTrack, mode) },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f).testTag("dialog_relaunch_mode_btn")
                            ) {
                                Icon(Icons.Rounded.Search, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("En ${mode.shortLabel}", maxLines = 1)
                            }
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            IdentificationField.entries.forEach { field ->
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(androidx.compose.ui.graphics.Color.White.copy(alpha = 0.06f))
                                        .clickable { onReIdentifyField(draftTrack, field) }
                                        .padding(horizontal = 12.dp, vertical = 7.dp)
                                        .testTag("dialog_relaunch_field_${field.name.lowercase()}"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(Icons.Rounded.Refresh, null, tint = accent, modifier = Modifier.size(13.dp))
                                    Text(field.labelFr, style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { writeToFile = !writeToFile }
                    ) {
                        Checkbox(checked = writeToFile, onCheckedChange = { writeToFile = it })
                        Text("Écrire aussi dans le fichier audio si possible", style = MaterialTheme.typography.bodyMedium)
                    }
                    Spacer(Modifier.height(8.dp))
                }

                // Barre d'actions fixe
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.92f))
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) { Text("Annuler") }
                    Button(
                        onClick = {
                            if (titleChanged) showRenameResetChoice = true else onSave(draftTrack, writeToFile, false)
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("edit_dialog_confirm_btn")
                    ) { Text(confirmLabel, fontWeight = FontWeight.SemiBold) }
                }
            }
        }
    }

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


/** Bloc translucide d'un formulaire d'édition : titre discret + contenu. */
@Composable
private fun EditSection(title: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(androidx.compose.ui.graphics.Color.White.copy(alpha = 0.045f))
            .border(1.dp, androidx.compose.ui.graphics.Color.White.copy(alpha = 0.06f), RoundedCornerShape(18.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (title != null) {
            Text(
                title.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                letterSpacing = 1.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        content()
    }
}


/** Bouton d'action compact et translucide des cartes d'identification. */
@Composable
private fun IdActionPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector?,
    tag: String,
    modifier: Modifier = Modifier,
    filled: Boolean = false,
    busy: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val accent = MaterialTheme.colorScheme.primary
    Row(
        modifier = modifier
            .height(36.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (filled) accent.copy(alpha = 0.20f) else androidx.compose.ui.graphics.Color.White.copy(alpha = 0.06f))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 4.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (busy) CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
        if (busy) Spacer(Modifier.width(5.dp))
        Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false, color = if (filled) accent else MaterialTheme.colorScheme.onSurface)
    }
}

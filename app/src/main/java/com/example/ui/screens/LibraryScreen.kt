package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FolderOff
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.PersonalPlaylistEntity
import com.example.data.local.TrackEntity
import com.example.domain.model.AnimePlaylistGroup
import com.example.domain.model.AnimeThemeType
import com.example.domain.model.AnimeTrackDraft
import com.example.domain.model.ArtistPlaylistGroup
import com.example.domain.model.CatalogOwnerType
import com.example.domain.model.FolderGroup
import com.example.domain.model.IdentificationFilter
import com.example.domain.model.ProbableEntityDuplicate
import com.example.domain.model.ScrollPositionState
import com.example.domain.model.SmartPlaylistGroup
import com.example.domain.model.SortOption
import com.example.domain.model.WorkCategory
import com.example.ui.components.AddToPlaylistDialog
import com.example.ui.components.AlphabetIndexBar
import com.example.ui.components.ConfirmPermanentDeleteDialog
import com.example.ui.components.FolderTileIcon
import com.example.ui.components.IdentificationFilterBar
import com.example.ui.components.OneUiCategoryTabs
import com.example.ui.components.OneUiContentSheet
import com.example.ui.components.ScrollToTopButton
import com.example.ui.components.SortMenuPill
import com.example.ui.components.TrackListRow
import com.example.ui.components.folderDisplayName
import com.example.ui.components.formatDisplayFolderPath
import com.example.ui.components.matchesIdentificationFilter
import com.example.ui.components.rememberPersistedLazyListState
import com.example.ui.components.sortTracksByOption
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

@Composable
fun LibraryScreen(
    tracks: List<TrackEntity>,
    allLibraryTracks: List<TrackEntity>,
    currentPlayingId: Long?,
    isPlaying: Boolean,
    searchQuery: String,
    hasAudioPermission: Boolean,
    isScanning: Boolean,
    profileResearchActive: Boolean,
    searchingProfileKeys: Set<String>,
    personalPlaylists: List<PersonalPlaylistEntity>,
    probableArtistDuplicates: List<ProbableEntityDuplicate>,
    animeGroups: List<AnimePlaylistGroup>,
    seriesGroups: List<AnimePlaylistGroup>,
    filmGroups: List<AnimePlaylistGroup>,
    artistGroups: List<ArtistPlaylistGroup>,
    observePersonalTracks: (Long) -> Flow<List<TrackEntity>>,
    onCopyLocalProfileImage: suspend (Uri, String) -> String?,
    onUpdateTrackLocalArtwork: (TrackEntity, Uri) -> Unit,
    onRequestAudioPermission: () -> Unit,
    onSearchChange: (String) -> Unit,
    onScanNow: () -> Unit,
    onPlayFromIndex: (List<TrackEntity>, Int) -> Unit,
    onTogglePlayPreview: (TrackEntity) -> Unit,
    onAddToQueue: (TrackEntity) -> Unit,
    onAddMultipleToQueue: (List<TrackEntity>) -> Unit,
    onAddToPersonalPlaylist: (Long, Long) -> Unit,
    onCreatePlaylistAndAdd: (String, Long) -> Unit,
    onSavePersonalPlaylistProfile: (Long?, String, String?, String?, Boolean) -> Unit,
    onAddTracksToPersonalPlaylist: (Long, List<Long>) -> Unit,
    onCreatePersonalPlaylist: (String) -> Unit,
    onRenamePersonalPlaylist: (Long, String) -> Unit,
    onDeletePersonalPlaylist: (Long) -> Unit,
    onDeletePersonalPlaylists: (List<Long>) -> Unit,
    onRemoveFromPersonalPlaylist: (Long, Long) -> Unit,
    onReorderPersonalPlaylist: (Long, List<Long>) -> Unit,
    onReIdentifyWork: (String, WorkCategory) -> Unit,
    onReIdentifyArtist: (String) -> Unit,
    onReIdentifyAllWorks: (WorkCategory) -> Unit,
    onReIdentifyAllArtists: () -> Unit,
    onSaveManualWork: (String?, String, String?, String?, Boolean, String?, WorkCategory, Boolean) -> Unit,
    onSaveManualArtist: (String?, String, String?, String?, Boolean, Boolean) -> Unit,
    onDeleteWorkProfiles: (List<String>) -> Unit,
    onDeleteArtistProfiles: (List<String>) -> Unit,
    onAssignTrackToWork: (TrackEntity, String, AnimeThemeType, Int?, WorkCategory) -> Unit,
    onAssignTracksToWork: (List<AnimeTrackDraft>, String, WorkCategory) -> Unit,
    onRemoveTrackFromWork: (TrackEntity) -> Unit,
    onAssignTracksToArtist: (List<TrackEntity>, String) -> Unit,
    onRemoveTrackFromArtist: (TrackEntity, String) -> Unit,
    onFetchAnimeSongSuggestions: suspend (String) -> Set<String>,
    onDismissProbableDuplicate: (ProbableEntityDuplicate) -> Unit,
    onMergeProbableDuplicate: (ProbableEntityDuplicate) -> Unit,
    onOpenIdentify: (TrackEntity) -> Unit,
    onRemoveFromLibrary: (TrackEntity) -> Unit,
    onDeletePermanently: (TrackEntity) -> Unit,
    onPickSafFolder: () -> Unit,
    onExcludeFolder: (String, String) -> Unit,
    onOpenSources: () -> Unit,
    favoriteTrackIds: Set<Long> = emptySet(),
    onToggleFavorite: (Long) -> Unit = {},
    probableWorkDuplicates: List<ProbableEntityDuplicate> = emptyList(),
    smartPlaylists: List<SmartPlaylistGroup> = emptyList(),
    onOpenStatistics: () -> Unit = {},
    persistedActiveTab: Int? = null,
    onSelectActiveTab: ((Int) -> Unit)? = null,
    persistedTrackSortOption: SortOption? = null,
    onSelectTrackSortOption: ((SortOption) -> Unit)? = null,
    persistedFolderSortOption: SortOption? = null,
    onSelectFolderSortOption: ((SortOption) -> Unit)? = null,
    persistedIdentificationFilter: IdentificationFilter? = null,
    onSelectIdentificationFilter: ((IdentificationFilter) -> Unit)? = null,
    persistedPlaylistsTab: Int? = null,
    onSelectPlaylistsTab: ((Int) -> Unit)? = null,
    persistedWorkSortOption: SortOption? = null,
    onSelectWorkSortOption: ((SortOption) -> Unit)? = null,
    persistedArtistSortOption: SortOption? = null,
    onSelectArtistSortOption: ((SortOption) -> Unit)? = null,
    persistedPersonalSortOption: SortOption? = null,
    onSelectPersonalSortOption: ((SortOption) -> Unit)? = null,
    persistedWorkIdentificationFilter: IdentificationFilter? = null,
    onSelectWorkIdentificationFilter: ((IdentificationFilter) -> Unit)? = null,
    externalSelectedWorkKey: Pair<WorkCategory, String>? = null,
    externalSelectedArtistKey: String? = null,
    onSelectWorkDetail: ((WorkCategory, String?) -> Unit)? = null,
    onSelectArtistDetail: ((String?) -> Unit)? = null,
    syncingCatalogKeys: Set<String> = emptySet(),
    onRefreshCatalog: ((CatalogOwnerType, String) -> Unit)? = null,
    onLinkCatalogToTrack: ((Long, Long) -> Unit)? = null,
    onUnlinkCatalog: ((Long) -> Unit)? = null,
    onOpenArtist: ((String) -> Unit)? = null,
    onOpenWork: ((String, WorkCategory?) -> Unit)? = null,
    savedScrollPositions: Map<String, ScrollPositionState> = emptyMap(),
    onSaveScroll: (String, Int, Int) -> Unit = { _, _, _ -> },
    personalPlaylistTrackCounts: Map<Long, Int> = emptyMap(),
    onPlayAllPersonalPlaylists: (() -> Unit)? = null,
    precomputedSortedTracks: List<TrackEntity>? = null,
    precomputedFolderGroups: List<FolderGroup>? = null,
    modifier: Modifier = Modifier
) {
    var playlistTargetTrack by remember { mutableStateOf<TrackEntity?>(null) }
    var deleteTargetTrack by remember { mutableStateOf<TrackEntity?>(null) }
    var pendingLocalArtworkTrack by remember { mutableStateOf<TrackEntity?>(null) }

    val trackArtworkPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        val target = pendingLocalArtworkTrack
        pendingLocalArtworkTrack = null
        if (uri != null && target != null) {
            onUpdateTrackLocalArtwork(target, uri)
        }
    }

    // Top scrolling tabs: 0 = Morceaux, 1 = Playlists, 2 = Dossiers
    var localActiveTab by rememberSaveable { mutableIntStateOf(persistedActiveTab ?: 0) }
    LaunchedEffect(persistedActiveTab) {
        if (persistedActiveTab != null) localActiveTab = persistedActiveTab
    }
    val activeTab = localActiveTab
    fun updateActiveTab(tab: Int) {
        localActiveTab = tab
        onSelectActiveTab?.invoke(tab)
    }

    var selectedFolderPath by rememberSaveable { mutableStateOf<String?>(null) }

    var localFolderSortOption by rememberSaveable { mutableStateOf(persistedFolderSortOption ?: SortOption.A_TO_Z) }
    LaunchedEffect(persistedFolderSortOption) {
        if (persistedFolderSortOption != null) localFolderSortOption = persistedFolderSortOption
    }
    val folderSortOption = localFolderSortOption
    fun updateFolderSortOption(opt: SortOption) {
        localFolderSortOption = opt
        onSelectFolderSortOption?.invoke(opt)
    }

    var localTrackSortOption by rememberSaveable { mutableStateOf(persistedTrackSortOption ?: SortOption.A_TO_Z) }
    LaunchedEffect(persistedTrackSortOption) {
        if (persistedTrackSortOption != null) localTrackSortOption = persistedTrackSortOption
    }
    val trackSortOption = localTrackSortOption
    fun updateTrackSortOption(opt: SortOption) {
        localTrackSortOption = opt
        onSelectTrackSortOption?.invoke(opt)
    }

    var localIdentificationFilter by rememberSaveable { mutableStateOf(persistedIdentificationFilter ?: IdentificationFilter.ALL) }
    LaunchedEffect(persistedIdentificationFilter) {
        if (persistedIdentificationFilter != null) localIdentificationFilter = persistedIdentificationFilter
    }
    val identificationFilter = localIdentificationFilter
    fun updateIdentificationFilter(filter: IdentificationFilter) {
        localIdentificationFilter = filter
        onSelectIdentificationFilter?.invoke(filter)
    }

    val scope = rememberCoroutineScope()

    val usePrecomputedTracks = precomputedSortedTracks != null &&
        trackSortOption == (persistedTrackSortOption ?: SortOption.A_TO_Z) &&
        identificationFilter == (persistedIdentificationFilter ?: IdentificationFilter.ALL)

    val sortedTracks = if (usePrecomputedTracks) {
        precomputedSortedTracks!!
    } else {
        remember(tracks, trackSortOption, identificationFilter) {
            val filtered = tracks.filter { it.matchesIdentificationFilter(identificationFilter) }
            sortTracksByOption(filtered, trackSortOption)
        }
    }

    val usePrecomputedFolders = precomputedFolderGroups != null &&
        folderSortOption == (persistedFolderSortOption ?: SortOption.A_TO_Z) &&
        trackSortOption == (persistedTrackSortOption ?: SortOption.A_TO_Z) &&
        identificationFilter == (persistedIdentificationFilter ?: IdentificationFilter.ALL)

    val folderGroups = if (usePrecomputedFolders) {
        precomputedFolderGroups!!
    } else {
        remember(allLibraryTracks, searchQuery, folderSortOption, trackSortOption, identificationFilter) {
            val q = searchQuery.trim().lowercase()
            val grouped = allLibraryTracks
                .groupBy { it.folderPath }
                .mapNotNull { (rawPath, list) ->
                    val filteredList = list.filter { it.matchesIdentificationFilter(identificationFilter) }
                    if (identificationFilter != IdentificationFilter.ALL && filteredList.isEmpty()) {
                        null
                    } else {
                        val name = folderDisplayName(rawPath)
                        val displayPath = formatDisplayFolderPath(rawPath)
                        val sample = filteredList.firstOrNull { !it.artworkLocalPath.isNullOrBlank() || !it.artworkRemoteUrl.isNullOrBlank() }
                            ?: filteredList.firstOrNull()
                        val latestTs = filteredList.maxOfOrNull { maxOf(it.dateModifiedSec, it.addedAt / 1000L) } ?: 0L
                        FolderGroup(
                            rawPath = rawPath,
                            name = name,
                            displayPath = displayPath,
                            latestTimestampSec = latestTs,
                            tracks = sortTracksByOption(filteredList, trackSortOption),
                            sampleTrack = sample
                        )
                    }
                }
                .filter { g ->
                    q.isEmpty() || g.name.lowercase().contains(q) || g.displayPath.lowercase().contains(q)
                }
            when (folderSortOption) {
                SortOption.A_TO_Z -> grouped.sortedBy { it.name.lowercase() }
                SortOption.Z_TO_A -> grouped.sortedByDescending { it.name.lowercase() }
                SortOption.RECENT_FIRST -> grouped.sortedWith(
                    compareByDescending<FolderGroup> { it.latestTimestampSec }
                        .thenBy { it.name.lowercase() }
                )
            }
        }
    }

    val activeFolderGroup = remember(folderGroups, selectedFolderPath) {
        selectedFolderPath?.let { path -> folderGroups.firstOrNull { it.rawPath == path } }
    }

    val trackListState = rememberPersistedLazyListState(
        scrollKey = "library_tracks",
        savedPositions = savedScrollPositions,
        itemCount = sortedTracks.size,
        onSaveScroll = onSaveScroll
    )
    val folderListState = rememberPersistedLazyListState(
        scrollKey = "library_folders",
        savedPositions = savedScrollPositions,
        itemCount = folderGroups.size,
        onSaveScroll = onSaveScroll
    )
    val folderTracksListState = rememberPersistedLazyListState(
        scrollKey = "library_folder_detail_${selectedFolderPath.orEmpty()}",
        savedPositions = savedScrollPositions,
        itemCount = activeFolderGroup?.tracks?.size ?: 0,
        onSaveScroll = onSaveScroll
    )

    if (activeTab == 2 && selectedFolderPath != null) {
        BackHandler { selectedFolderPath = null }
    } else if (activeTab != 0) {
        BackHandler {
            updateActiveTab(0)
            selectedFolderPath = null
        }
    }

    // Défilement à la Samsung Music : on glisse horizontalement pour passer d'un onglet à l'autre.
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .pointerInput(activeTab, selectedFolderPath) {
                if (selectedFolderPath != null) return@pointerInput
                var dragX = 0f
                detectHorizontalDragGestures(
                    onDragStart = { dragX = 0f },
                    onDragEnd = {
                        val target = when {
                            dragX < -140f -> activeTab + 1
                            dragX > 140f -> activeTab - 1
                            else -> activeTab
                        }.coerceIn(0, 2)
                        if (target != activeTab) {
                            updateActiveTab(target)
                            selectedFolderPath = null
                        }
                    }
                ) { _, delta -> dragX += delta }
            }
    ) {
        val libStatsLine = remember(allLibraryTracks) {
            val artists = allLibraryTracks.map { it.artist.trim().lowercase() }.filter { it.isNotEmpty() }.distinct().size
            val bytes = allLibraryTracks.sumOf { it.sizeBytes }
            "${allLibraryTracks.size} morceaux · $artists artistes · ${com.example.domain.discover.DiscoverEngine.formatBytes(bytes)}"
        }
        com.example.ui.components.PageHeader(title = "Bibliothèque", subtitle = libStatsLine)
        OneUiCategoryTabs(
            tabs = listOf("Morceaux", "Playlists", "Dossiers"),
            counts = listOf(allLibraryTracks.size, personalPlaylists.size + animeGroups.size + seriesGroups.size + filmGroups.size + artistGroups.size, null),
            selectedIndex = activeTab,
            onSelect = { idx ->
                updateActiveTab(idx)
                selectedFolderPath = null
            },
            testTagPrefix = "lib_tab"
        )

        OneUiContentSheet {
            if (!hasAudioPermission) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Storage,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Accès audio requis",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "Autorisez la lecture des dossiers locaux sans copier vos fichiers.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = onRequestAudioPermission,
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier.testTag("grant_audio_permission_btn")
                        ) {
                            Text("Autoriser")
                        }
                    }
                }
            }

            when (activeTab) {
                1 -> {
                    PlaylistsSheetContent(
                        animeGroups = animeGroups,
                        seriesGroups = seriesGroups,
                        filmGroups = filmGroups,
                        artistGroups = artistGroups,
                        personalPlaylists = personalPlaylists,
                        probableArtistDuplicates = probableArtistDuplicates,
                        probableWorkDuplicates = probableWorkDuplicates,
                        allLibraryTracks = allLibraryTracks,
                        currentPlayingTrackId = currentPlayingId,
                        isPlaying = isPlaying,
                        profileResearchActive = profileResearchActive,
                        searchingProfileKeys = searchingProfileKeys,
                        observePersonalTracks = observePersonalTracks,
                        onCopyLocalProfileImage = onCopyLocalProfileImage,
                        onPlayTracks = onPlayFromIndex,
                        onTogglePlayPreview = onTogglePlayPreview,
                        onReIdentifyWork = onReIdentifyWork,
                        onReIdentifyArtist = onReIdentifyArtist,
                        onReIdentifyAllWorks = onReIdentifyAllWorks,
                        onReIdentifyAllArtists = onReIdentifyAllArtists,
                        onSaveManualWork = onSaveManualWork,
                        onSaveManualArtist = onSaveManualArtist,
                        onDeleteWorkProfiles = onDeleteWorkProfiles,
                        onDeleteArtistProfiles = onDeleteArtistProfiles,
                        onAssignTrackToWork = onAssignTrackToWork,
                        onAssignTracksToWork = onAssignTracksToWork,
                        onRemoveTrackFromWork = onRemoveTrackFromWork,
                        onAssignTracksToArtist = onAssignTracksToArtist,
                        onRemoveTrackFromArtist = onRemoveTrackFromArtist,
                        onFetchAnimeSongSuggestions = onFetchAnimeSongSuggestions,
                        onDismissProbableDuplicate = onDismissProbableDuplicate,
                        onMergeProbableDuplicate = onMergeProbableDuplicate,
                        onSavePersonalPlaylistProfile = onSavePersonalPlaylistProfile,
                        onAddTracksToPersonalPlaylist = onAddTracksToPersonalPlaylist,
                        onCreatePersonalPlaylist = onCreatePersonalPlaylist,
                        onRenamePersonalPlaylist = onRenamePersonalPlaylist,
                        onDeletePersonalPlaylist = onDeletePersonalPlaylist,
                        onDeletePersonalPlaylists = onDeletePersonalPlaylists,
                        onRemoveFromPersonalPlaylist = onRemoveFromPersonalPlaylist,
                        onReorderPersonalPlaylist = onReorderPersonalPlaylist,
                        onEditTrackInfo = onOpenIdentify,
                        smartPlaylists = smartPlaylists,
                        favoriteTrackIds = favoriteTrackIds,
                        onToggleFavorite = onToggleFavorite,
                        onOpenStatistics = onOpenStatistics,
                        persistedTab = persistedPlaylistsTab,
                        onSelectTab = onSelectPlaylistsTab,
                        persistedWorkSortOption = persistedWorkSortOption,
                        onSelectWorkSortOption = onSelectWorkSortOption,
                        persistedArtistSortOption = persistedArtistSortOption,
                        onSelectArtistSortOption = onSelectArtistSortOption,
                        persistedPersonalSortOption = persistedPersonalSortOption,
                        onSelectPersonalSortOption = onSelectPersonalSortOption,
                        persistedIdentificationFilter = persistedWorkIdentificationFilter,
                        onSelectIdentificationFilter = onSelectWorkIdentificationFilter,
                        externalSelectedWorkKey = externalSelectedWorkKey,
                        externalSelectedArtistKey = externalSelectedArtistKey,
                        onSelectWorkDetail = onSelectWorkDetail,
                        onSelectArtistDetail = onSelectArtistDetail,
                        syncingCatalogKeys = syncingCatalogKeys,
                        onRefreshCatalog = onRefreshCatalog,
                        onLinkCatalogToTrack = onLinkCatalogToTrack,
                        onUnlinkCatalog = onUnlinkCatalog,
                        onOpenArtist = onOpenArtist,
                        onOpenWork = onOpenWork,
                        savedScrollPositions = savedScrollPositions,
                        onSaveScroll = onSaveScroll,
                        personalPlaylistTrackCounts = personalPlaylistTrackCounts,
                        onPlayAllPersonalPlaylists = onPlayAllPersonalPlaylists
                    )
                }

                2 -> {
                    if (activeFolderGroup != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 8.dp, end = 12.dp, top = 12.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = { selectedFolderPath = null },
                                modifier = Modifier.testTag("folder_back_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = "Retour aux dossiers"
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = activeFolderGroup.name,
                                    style = MaterialTheme.typography.titleLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${activeFolderGroup.displayPath} • ${activeFolderGroup.tracks.size} morceaux",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = { onPlayFromIndex(activeFolderGroup.tracks, 0) },
                                modifier = Modifier.testTag("folder_play_all_btn")
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = "Tout lire", tint = MaterialTheme.colorScheme.primary)
                            }
                            IconButton(
                                onClick = { onAddMultipleToQueue(activeFolderGroup.tracks) },
                                modifier = Modifier.testTag("folder_queue_all_btn")
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.QueueMusic, contentDescription = "Tout en file")
                            }
                        }
                        IdentificationFilterBar(
                            selectedFilter = identificationFilter,
                            onSelectFilter = ::updateIdentificationFilter,
                            testTagPrefix = "folder_detail_id_filter"
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f), thickness = 0.5.dp)

                        val showFolderTracksTop by remember {
                            derivedStateOf { folderTracksListState.firstVisibleItemIndex > 2 }
                        }
                        Box(modifier = Modifier.fillMaxSize()) {
                            LazyColumn(
                                state = folderTracksListState,
                                contentPadding = PaddingValues(top = 4.dp, bottom = 104.dp, end = 24.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                itemsIndexed(
                                    items = activeFolderGroup.tracks,
                                    key = { _, t -> t.id },
                                    contentType = { _, _ -> "track_row" }
                                ) { index, track ->
                                    TrackListRow(
                                        track = track,
                                        isPlayingNow = track.id == currentPlayingId,
                                        onPlay = { onPlayFromIndex(activeFolderGroup.tracks, index) },
                                        onAddToQueue = { onAddToQueue(track) },
                                        onAddToPlaylist = { playlistTargetTrack = track },
                                        onOpenIdentify = { onOpenIdentify(track) },
                                        onRemoveFromLibrary = { onRemoveFromLibrary(track) },
                                        onDeletePermanently = { deleteTargetTrack = track },
                                        onPickLocalArtwork = {
                                            pendingLocalArtworkTrack = track
                                            trackArtworkPicker.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                            )
                                        },
                                        isFavorite = track.id in favoriteTrackIds,
                                        onToggleFavorite = { onToggleFavorite(track.id) },
                                        onArtistClick = onOpenArtist,
                                        onWorkClick = onOpenWork
                                    )
                                }
                            }
                            ScrollToTopButton(
                                visible = showFolderTracksTop,
                                onClick = { scope.launch { folderTracksListState.animateScrollToItem(0) } },
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 18.dp)
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 18.dp, end = 12.dp, top = 12.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SortMenuPill(
                                currentOption = folderSortOption,
                                prefixText = "Dossiers",
                                onSelectOption = ::updateFolderSortOption,
                                testTag = "folder_sort_btn"
                            )
                            Spacer(Modifier.weight(1f))
                            TextButton(
                                onClick = onPickSafFolder,
                                modifier = Modifier.testTag("folders_add_saf_btn")
                            ) {
                                Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Dossier")
                            }
                            IconButton(
                                onClick = onOpenSources,
                                modifier = Modifier.testTag("folders_open_sources_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Tune,
                                    contentDescription = "Règles de dossiers",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        IdentificationFilterBar(
                            selectedFilter = identificationFilter,
                            onSelectFilter = ::updateIdentificationFilter,
                            testTagPrefix = "folders_id_filter"
                        )

                        if (folderGroups.isEmpty()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(32.dp),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    Icons.Rounded.FolderOpen,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(44.dp)
                                )
                                Spacer(Modifier.height(10.dp))
                                Text("Aucun dossier musical", style = MaterialTheme.typography.titleLarge)
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    "Ajoutez un dossier ou lancez une analyse pour afficher vos répertoires.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            val letters = remember(folderGroups) {
                                folderGroups.mapNotNull { it.name.firstOrNull()?.uppercaseChar() }
                                    .distinct()
                                    .sorted()
                            }
                            val showFolderTop by remember {
                                derivedStateOf { folderListState.firstVisibleItemIndex > 3 }
                            }
                            Box(modifier = Modifier.fillMaxSize()) {
                                LazyColumn(
                                    state = folderListState,
                                    contentPadding = PaddingValues(top = 4.dp, bottom = 104.dp, end = 24.dp),
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    itemsIndexed(
                                        items = folderGroups,
                                        key = { _, g -> g.rawPath },
                                        contentType = { _, _ -> "folder_row" }
                                    ) { _, group ->
                                        FolderRowItem(
                                            group = group,
                                            onClick = { selectedFolderPath = group.rawPath },
                                            onPlayFolder = { onPlayFromIndex(group.tracks, 0) },
                                            onExcludeFolder = { onExcludeFolder(group.rawPath, group.name) },
                                            onOpenSources = onOpenSources
                                        )
                                    }
                                }
                                if (folderSortOption != SortOption.RECENT_FIRST && letters.size >= 4) {
                                    AlphabetIndexBar(
                                        letters = letters,
                                        onLetterSelected = { ch ->
                                            val idx = folderGroups.indexOfFirst {
                                                it.name.firstOrNull()?.uppercaseChar() == ch
                                            }
                                            if (idx >= 0) {
                                                scope.launch { folderListState.animateScrollToItem(idx) }
                                            }
                                        },
                                        modifier = Modifier
                                            .align(Alignment.CenterEnd)
                                            .padding(end = 4.dp)
                                    )
                                }
                                ScrollToTopButton(
                                    visible = showFolderTop,
                                    onClick = { scope.launch { folderListState.animateScrollToItem(0) } },
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .padding(bottom = 18.dp)
                                )
                            }
                        }
                    }
                }

                else -> {
                    // Morceaux Track List inside One UI Sheet
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(12.dp),
                                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(46.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Search,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Box(modifier = Modifier.weight(1f)) {
                                        if (searchQuery.isEmpty()) {
                                            Text(
                                                text = "Filtrer la bibliothèque…",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        BasicTextField(
                                            value = searchQuery,
                                            onValueChange = onSearchChange,
                                            singleLine = true,
                                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                                color = MaterialTheme.colorScheme.onSurface
                                            ),
                                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("library_search_input")
                                        )
                                    }
                                    if (searchQuery.isNotEmpty()) {
                                        IconButton(
                                            onClick = { onSearchChange("") },
                                            modifier = Modifier.size(28.dp)
                                        ) {
                                            Icon(
                                                Icons.Rounded.Close,
                                                contentDescription = "Effacer",
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            IconButton(
                                onClick = onScanNow,
                                modifier = Modifier
                                    .size(42.dp)
                                    .testTag("library_scan_btn")
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = "Actualiser")
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SortMenuPill(
                                currentOption = trackSortOption,
                                prefixText = "${sortedTracks.size} titres",
                                onSelectOption = ::updateTrackSortOption,
                                testTag = "library_sort_btn",
                                modifier = Modifier.weight(1f)
                            )
                            if (sortedTracks.isNotEmpty()) {
                                TextButton(
                                    onClick = { onAddMultipleToQueue(sortedTracks) },
                                    modifier = Modifier.testTag("library_queue_all_btn")
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.QueueMusic, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("En file", maxLines = 1, softWrap = false)
                                }
                            }
                        }
                        if (sortedTracks.isNotEmpty()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = { onPlayFromIndex(sortedTracks, 0) },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f).height(48.dp).testTag("library_play_all_btn")
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(20.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Tout lire", fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                                }
                                androidx.compose.material3.OutlinedButton(
                                    onClick = { onPlayFromIndex(sortedTracks.shuffled(), 0) },
                                    shape = RoundedCornerShape(12.dp),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                    modifier = Modifier.weight(1f).height(48.dp).testTag("library_shuffle_btn")
                                ) {
                                    Icon(Icons.Rounded.Shuffle, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Aléatoire", fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                                }
                            }
                        }
                    }

                    IdentificationFilterBar(
                        selectedFilter = identificationFilter,
                        onSelectFilter = ::updateIdentificationFilter,
                        testTagPrefix = "library_id_filter"
                    )

                    if (sortedTracks.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(32.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("Aucun morceau trouvé", style = MaterialTheme.typography.titleLarge)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "Vérifiez vos filtres ou lancez un scan local pour découvrir votre musique.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        val trackLetters = remember(sortedTracks) {
                            sortedTracks.mapNotNull { it.title.firstOrNull()?.uppercaseChar() }
                                .distinct()
                                .sorted()
                        }
                        val showTrackTop by remember {
                            derivedStateOf { trackListState.firstVisibleItemIndex > 4 }
                        }
                        Box(modifier = Modifier.fillMaxSize()) {
                            LazyColumn(
                                state = trackListState,
                                contentPadding = PaddingValues(bottom = 104.dp, end = 26.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                itemsIndexed(
                                    items = sortedTracks,
                                    key = { _, t -> t.id },
                                    contentType = { _, _ -> "track_row" }
                                ) { index, track ->
                                    TrackListRow(
                                        track = track,
                                        isPlayingNow = track.id == currentPlayingId,
                                        onPlay = { onPlayFromIndex(sortedTracks, index) },
                                        onAddToQueue = { onAddToQueue(track) },
                                        onAddToPlaylist = { playlistTargetTrack = track },
                                        onOpenIdentify = { onOpenIdentify(track) },
                                        onRemoveFromLibrary = { onRemoveFromLibrary(track) },
                                        onDeletePermanently = { deleteTargetTrack = track },
                                        onPickLocalArtwork = {
                                            pendingLocalArtworkTrack = track
                                            trackArtworkPicker.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                            )
                                        },
                                        isFavorite = track.id in favoriteTrackIds,
                                        onToggleFavorite = { onToggleFavorite(track.id) },
                                        onArtistClick = onOpenArtist,
                                        onWorkClick = onOpenWork
                                    )
                                }
                            }
                            if (trackSortOption != SortOption.RECENT_FIRST && trackLetters.size >= 5) {
                                AlphabetIndexBar(
                                    letters = trackLetters,
                                    onLetterSelected = { ch ->
                                        val idx = sortedTracks.indexOfFirst {
                                            it.title.firstOrNull()?.uppercaseChar() == ch
                                        }
                                        if (idx >= 0) {
                                            scope.launch { trackListState.animateScrollToItem(idx) }
                                        }
                                    },
                                    modifier = Modifier
                                        .align(Alignment.CenterEnd)
                                        .padding(end = 4.dp)
                                )
                            }
                            ScrollToTopButton(
                                visible = showTrackTop,
                                onClick = { scope.launch { trackListState.animateScrollToItem(0) } },
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 18.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    playlistTargetTrack?.let { target ->
        AddToPlaylistDialog(
            playlists = personalPlaylists,
            onSelectPlaylist = { plId ->
                onAddToPersonalPlaylist(plId, target.id)
                playlistTargetTrack = null
            },
            onCreateAndAdd = { name ->
                onCreatePlaylistAndAdd(name, target.id)
                playlistTargetTrack = null
            },
            onDismiss = { playlistTargetTrack = null }
        )
    }

    deleteTargetTrack?.let { target ->
        ConfirmPermanentDeleteDialog(
            tracks = listOf(target),
            onConfirm = {
                onDeletePermanently(target)
                deleteTargetTrack = null
            },
            onDismiss = { deleteTargetTrack = null }
        )
    }
}

@Composable
private fun FolderRowItem(
    group: FolderGroup,
    onClick: () -> Unit,
    onPlayFolder: () -> Unit,
    onExcludeFolder: () -> Unit,
    onOpenSources: () -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("folder_row_${group.name}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FolderTileIcon(sampleTrack = group.sampleTrack, size = 52.dp)
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = group.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "(${group.tracks.size})",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = group.displayPath,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Box {
                IconButton(
                    onClick = { menuOpen = true },
                    modifier = Modifier.testTag("folder_menu_${group.name}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "Options du dossier",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                DropdownMenu(
                    expanded = menuOpen,
                    onDismissRequest = { menuOpen = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("Ouvrir le dossier") },
                        leadingIcon = { Icon(Icons.Rounded.FolderOpen, null) },
                        onClick = {
                            menuOpen = false
                            onClick()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Lire le dossier") },
                        leadingIcon = { Icon(Icons.Rounded.PlayArrow, null) },
                        onClick = {
                            menuOpen = false
                            onPlayFolder()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Masquer / Exclure ce dossier") },
                        leadingIcon = { Icon(Icons.Rounded.FolderOff, null) },
                        onClick = {
                            menuOpen = false
                            onExcludeFolder()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Gérer les sources") },
                        leadingIcon = { Icon(Icons.Rounded.Tune, null) },
                        onClick = {
                            menuOpen = false
                            onOpenSources()
                        }
                    )
                }
            }
        }
        HorizontalDivider(
            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.65f),
            thickness = 0.5.dp,
            modifier = Modifier.padding(start = 82.dp, end = 16.dp)
        )
    }
}

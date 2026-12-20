package com.example.ui.screens

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.CatalogTrackEntity
import com.example.data.local.PersonalPlaylistEntity
import com.example.data.local.TrackEntity
import com.example.data.local.computeCompleteness
import com.example.domain.model.AnimePlaylistGroup
import com.example.domain.model.AnimeThemeType
import com.example.domain.model.AnimeTrackDraft
import com.example.domain.model.ArtistPlaylistGroup
import com.example.domain.model.CatalogOwnerType
import com.example.domain.model.IdentificationFilter
import com.example.domain.model.ProbableEntityDuplicate
import com.example.domain.model.ScrollPositionState
import com.example.domain.model.SmartPlaylistGroup
import com.example.domain.model.SortOption
import com.example.domain.model.WorkCategory
import com.example.ui.components.IdentificationFilterBar
import com.example.ui.components.SortMenuPill
import com.example.ui.components.matchesProfileIdentificationFilter
import com.example.ui.components.rememberPersistedLazyGridState
import com.example.ui.components.rememberPersistedLazyListState
import com.example.ui.theme.WarningGold
import kotlinx.coroutines.flow.Flow

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PlaylistsSheetContent(
    animeGroups: List<AnimePlaylistGroup>,
    seriesGroups: List<AnimePlaylistGroup>,
    filmGroups: List<AnimePlaylistGroup>,
    artistGroups: List<ArtistPlaylistGroup>,
    personalPlaylists: List<PersonalPlaylistEntity>,
    probableArtistDuplicates: List<ProbableEntityDuplicate>,
    probableWorkDuplicates: List<ProbableEntityDuplicate> = emptyList(),
    allLibraryTracks: List<TrackEntity>,
    currentPlayingTrackId: Long?,
    isPlaying: Boolean,
    profileResearchActive: Boolean,
    searchingProfileKeys: Set<String>,
    observePersonalTracks: (Long) -> Flow<List<TrackEntity>>,
    onCopyLocalProfileImage: suspend (Uri, String) -> String?,
    onPlayTracks: (List<TrackEntity>, Int) -> Unit,
    onTogglePlayPreview: (TrackEntity) -> Unit,
    onReIdentifyWork: (String, WorkCategory) -> Unit,
    onReIdentifyArtist: (String) -> Unit,
    onReIdentifyAllWorks: (WorkCategory) -> Unit,
    onReIdentifyAllArtists: () -> Unit,
    onSaveManualWork: (
        originalKey: String?,
        name: String,
        imageUrl: String?,
        localImagePath: String?,
        removeImage: Boolean,
        mediaType: String?,
        workCategory: WorkCategory,
        autoSearchMissing: Boolean
    ) -> Unit,
    onSaveManualArtist: (
        originalKey: String?,
        name: String,
        imageUrl: String?,
        localImagePath: String?,
        removeImage: Boolean,
        autoSearchMissing: Boolean
    ) -> Unit,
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
    onSavePersonalPlaylistProfile: (
        playlistId: Long?,
        name: String,
        imageUrl: String?,
        localImagePath: String?,
        removeImage: Boolean
    ) -> Unit,
    onAddTracksToPersonalPlaylist: (Long, List<Long>) -> Unit,
    onCreatePersonalPlaylist: (String) -> Unit,
    onRenamePersonalPlaylist: (Long, String) -> Unit,
    onDeletePersonalPlaylist: (Long) -> Unit,
    onDeletePersonalPlaylists: (List<Long>) -> Unit,
    onRemoveFromPersonalPlaylist: (Long, Long) -> Unit,
    onReorderPersonalPlaylist: (Long, List<Long>) -> Unit,
    onEditTrackInfo: (TrackEntity) -> Unit = {},
    smartPlaylists: List<SmartPlaylistGroup> = emptyList(),
    favoriteTrackIds: Set<Long> = emptySet(),
    onToggleFavorite: (Long) -> Unit = {},
    onOpenStatistics: () -> Unit = {},
    persistedTab: Int? = null,
    onSelectTab: ((Int) -> Unit)? = null,
    persistedWorkSortOption: SortOption? = null,
    onSelectWorkSortOption: ((SortOption) -> Unit)? = null,
    persistedArtistSortOption: SortOption? = null,
    onSelectArtistSortOption: ((SortOption) -> Unit)? = null,
    persistedPersonalSortOption: SortOption? = null,
    onSelectPersonalSortOption: ((SortOption) -> Unit)? = null,
    persistedIdentificationFilter: IdentificationFilter? = null,
    onSelectIdentificationFilter: ((IdentificationFilter) -> Unit)? = null,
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
    modifier: Modifier = Modifier
) {
    // 0 = Animes, 1 = Artistes, 2 = Séries, 3 = Films, 4 = Personnelles
    var localSelectedTab by rememberSaveable { mutableIntStateOf(persistedTab ?: 0) }
    LaunchedEffect(persistedTab) {
        if (persistedTab != null) localSelectedTab = persistedTab
    }
    val selectedTab = localSelectedTab
    fun updateTab(tab: Int) {
        localSelectedTab = tab
        onSelectTab?.invoke(tab)
    }
    val tabs = listOf("Animes", "Artistes", "Séries", "Films", "Personnelles")

    var localSelectedWorkKey by rememberSaveable { mutableStateOf<String?>(null) }
    var localSelectedArtistKey by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedPersonalId by rememberSaveable { mutableStateOf<Long?>(null) }
    var selectedSmartTypeName by rememberSaveable { mutableStateOf<String?>(null) }

    var animeSearchQuery by rememberSaveable { mutableStateOf("") }
    var artistSearchQuery by rememberSaveable { mutableStateOf("") }
    var seriesSearchQuery by rememberSaveable { mutableStateOf("") }
    var filmSearchQuery by rememberSaveable { mutableStateOf("") }
    var personalSearchQuery by rememberSaveable { mutableStateOf("") }

    var localWorkSortOption by rememberSaveable { mutableStateOf(persistedWorkSortOption ?: SortOption.A_TO_Z) }
    LaunchedEffect(persistedWorkSortOption) {
        if (persistedWorkSortOption != null) localWorkSortOption = persistedWorkSortOption
    }
    val workSortOption = localWorkSortOption
    fun updateWorkSort(opt: SortOption) {
        localWorkSortOption = opt
        onSelectWorkSortOption?.invoke(opt)
    }

    var localArtistSortOption by rememberSaveable { mutableStateOf(persistedArtistSortOption ?: SortOption.A_TO_Z) }
    LaunchedEffect(persistedArtistSortOption) {
        if (persistedArtistSortOption != null) localArtistSortOption = persistedArtistSortOption
    }
    val artistSortOption = localArtistSortOption
    fun updateArtistSort(opt: SortOption) {
        localArtistSortOption = opt
        onSelectArtistSortOption?.invoke(opt)
    }

    var localPersonalSortOption by rememberSaveable { mutableStateOf(persistedPersonalSortOption ?: SortOption.A_TO_Z) }
    LaunchedEffect(persistedPersonalSortOption) {
        if (persistedPersonalSortOption != null) localPersonalSortOption = persistedPersonalSortOption
    }
    val personalSortOption = localPersonalSortOption
    fun updatePersonalSort(opt: SortOption) {
        localPersonalSortOption = opt
        onSelectPersonalSortOption?.invoke(opt)
    }

    var localIdentificationFilter by rememberSaveable {
        mutableStateOf(persistedIdentificationFilter ?: IdentificationFilter.ALL)
    }
    LaunchedEffect(persistedIdentificationFilter) {
        if (persistedIdentificationFilter != null) localIdentificationFilter = persistedIdentificationFilter
    }
    val identificationFilter = localIdentificationFilter
    fun updateIdentificationFilter(filter: IdentificationFilter) {
        localIdentificationFilter = filter
        onSelectIdentificationFilter?.invoke(filter)
    }

    // Multi-select deletion states
    var workSelectionMode by remember { mutableStateOf(false) }
    var selectedWorkNamesForDelete by remember { mutableStateOf<Set<String>>(emptySet()) }
    var confirmDeleteWorksList by remember { mutableStateOf<List<String>?>(null) }

    var artistSelectionMode by remember { mutableStateOf(false) }
    var selectedArtistNamesForDelete by remember { mutableStateOf<Set<String>>(emptySet()) }
    var confirmDeleteArtistsList by remember { mutableStateOf<List<String>?>(null) }

    var personalSelectionMode by remember { mutableStateOf(false) }
    var selectedPersonalIdsForDelete by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var confirmDeletePersonalIds by remember { mutableStateOf<List<Long>?>(null) }

    var showPersonalEditDialog by remember { mutableStateOf(false) }
    var editingPersonalPlaylist by remember { mutableStateOf<PersonalPlaylistEntity?>(null) }
    var addTrackToPersonalTarget by remember { mutableStateOf<PersonalPlaylistEntity?>(null) }
    var probableDuplicatesFilterKind by remember { mutableStateOf<String?>(null) }

    var workEditDialogState by remember { mutableStateOf<Pair<WorkCategory, AnimePlaylistGroup?>?>(null) }
    var addTrackToWorkTarget by remember { mutableStateOf<AnimePlaylistGroup?>(null) }
    var editingRoleTrackPair by remember { mutableStateOf<Pair<AnimePlaylistGroup, TrackEntity>?>(null) }

    var showArtistEditDialog by remember { mutableStateOf(false) }
    var editingArtistGroup by remember { mutableStateOf<ArtistPlaylistGroup?>(null) }
    var addTrackToArtistTarget by remember { mutableStateOf<ArtistPlaylistGroup?>(null) }
    var catalogAssociationTarget by remember { mutableStateOf<CatalogTrackEntity?>(null) }

    val activeCategory: WorkCategory? = when (selectedTab) {
        0 -> WorkCategory.ANIME
        2 -> WorkCategory.SERIES
        3 -> WorkCategory.FILM
        else -> null
    }

    val currentCategoryGroups: List<AnimePlaylistGroup> = when (activeCategory) {
        WorkCategory.ANIME -> animeGroups
        WorkCategory.SERIES -> seriesGroups
        WorkCategory.FILM -> filmGroups
        null -> emptyList()
    }

    val currentWorkSearch = when (activeCategory) {
        WorkCategory.ANIME -> animeSearchQuery
        WorkCategory.SERIES -> seriesSearchQuery
        WorkCategory.FILM -> filmSearchQuery
        null -> ""
    }

    val filteredSortedWorkGroups = remember(
        currentCategoryGroups,
        currentWorkSearch,
        workSortOption,
        identificationFilter
    ) {
        val q = currentWorkSearch.trim().lowercase()
        val filtered = currentCategoryGroups
            .distinctBy { "${it.workCategory.name}_${it.animeTitle.trim().lowercase()}" }
            .filter { g ->
                val matchesQ = q.isEmpty() || g.animeTitle.lowercase().contains(q)
                val matchesId = matchesProfileIdentificationFilter(g.completeness, g.allTracks, identificationFilter)
                matchesQ && matchesId
            }
        when (workSortOption) {
            SortOption.A_TO_Z -> filtered.sortedBy { it.animeTitle.lowercase() }
            SortOption.Z_TO_A -> filtered.sortedByDescending { it.animeTitle.lowercase() }
            SortOption.RECENT_FIRST -> filtered.sortedWith(
                compareByDescending<AnimePlaylistGroup> { g ->
                    g.allTracks.maxOfOrNull { maxOf(it.dateModifiedSec, it.addedAt / 1000L) } ?: g.profileId
                }.thenBy { it.animeTitle.lowercase() }
            )
        }
    }

    val filteredSortedArtistGroups = remember(
        artistGroups,
        artistSearchQuery,
        artistSortOption,
        identificationFilter
    ) {
        val q = artistSearchQuery.trim().lowercase()
        val filtered = artistGroups
            .distinctBy { it.artistName.trim().lowercase() }
            .filter { g ->
                val matchesQ = q.isEmpty() || g.artistName.lowercase().contains(q)
                val matchesId = matchesProfileIdentificationFilter(g.completeness, g.tracks, identificationFilter)
                matchesQ && matchesId
            }
        when (artistSortOption) {
            SortOption.A_TO_Z -> filtered.sortedBy { it.artistName.lowercase() }
            SortOption.Z_TO_A -> filtered.sortedByDescending { it.artistName.lowercase() }
            SortOption.RECENT_FIRST -> filtered.sortedWith(
                compareByDescending<ArtistPlaylistGroup> { g ->
                    g.tracks.maxOfOrNull { maxOf(it.dateModifiedSec, it.addedAt / 1000L) } ?: g.profileId
                }.thenBy { it.artistName.lowercase() }
            )
        }
    }

    val filteredSortedPersonalPlaylists = remember(
        personalPlaylists,
        personalSearchQuery,
        personalSortOption,
        identificationFilter
    ) {
        val q = personalSearchQuery.trim().lowercase()
        val filtered = personalPlaylists.filter { pl ->
            val matchesQ = q.isEmpty() || pl.name.lowercase().contains(q)
            val matchesId = if (identificationFilter == IdentificationFilter.ALL) {
                true
            } else {
                matchesProfileIdentificationFilter(pl.computeCompleteness(), emptyList(), identificationFilter)
            }
            matchesQ && matchesId
        }
        when (personalSortOption) {
            SortOption.A_TO_Z -> filtered.sortedBy { it.name.lowercase() }
            SortOption.Z_TO_A -> filtered.sortedByDescending { it.name.lowercase() }
            SortOption.RECENT_FIRST -> filtered.sortedByDescending { it.createdAt }
        }
    }

    val selectedWorkKey = if (onSelectWorkDetail != null) {
        externalSelectedWorkKey?.takeIf { it.first == activeCategory }?.second
    } else {
        localSelectedWorkKey
    }
    val selectedArtistKey = if (onSelectArtistDetail != null) {
        externalSelectedArtistKey
    } else {
        localSelectedArtistKey
    }

    fun selectWorkDetail(category: WorkCategory, key: String?) {
        localSelectedWorkKey = key
        onSelectWorkDetail?.invoke(category, key)
    }

    fun selectArtistDetail(key: String?) {
        localSelectedArtistKey = key
        onSelectArtistDetail?.invoke(key)
    }

    val activeWorkGroup = remember(currentCategoryGroups, selectedWorkKey, externalSelectedWorkKey, activeCategory) {
        val targetKey = selectedWorkKey ?: return@remember null
        val found = currentCategoryGroups.firstOrNull { it.animeTitle.trim().lowercase() == targetKey }
        if (found != null) {
            found
        } else if (externalSelectedWorkKey != null && activeCategory == externalSelectedWorkKey.first) {
            // Virtual empty profile when navigating from a track whose profile row isn't created yet
            AnimePlaylistGroup(
                animeTitle = targetKey.replaceFirstChar { it.uppercase() },
                workCategory = activeCategory
            )
        } else null
    }
    val activeArtist = remember(artistGroups, selectedArtistKey, externalSelectedArtistKey) {
        val targetKey = selectedArtistKey ?: return@remember null
        val found = artistGroups.firstOrNull { it.artistName.trim().lowercase() == targetKey }
        if (found != null) {
            found
        } else if (externalSelectedArtistKey != null) {
            ArtistPlaylistGroup(artistName = targetKey.replaceFirstChar { it.uppercase() })
        } else null
    }
    val activePersonalPlaylist = remember(personalPlaylists, selectedPersonalId) {
        selectedPersonalId?.let { id -> personalPlaylists.firstOrNull { it.id == id } }
    }
    val activeSmartPlaylist = remember(smartPlaylists, selectedSmartTypeName) {
        selectedSmartTypeName?.let { name -> smartPlaylists.firstOrNull { it.type.name == name } }
    }

    // Strict cross-entity track exclusion sets
    val assignedToAnyWorkIds = remember(animeGroups, seriesGroups, filmGroups) {
        (animeGroups + seriesGroups + filmGroups)
            .flatMap { it.allTracks }
            .map { it.id }
            .toSet()
    }
    val assignedToAnyArtistIds = remember(artistGroups) {
        artistGroups
            .flatMap { it.tracks }
            .map { it.id }
            .toSet()
    }

    if (activeCategory != null && activeWorkGroup != null) {
        BackHandler { selectWorkDetail(activeCategory, null) }
    } else if (selectedTab == 1 && activeArtist != null) {
        BackHandler { selectArtistDetail(null) }
    } else if (selectedTab == 4 && activePersonalPlaylist != null) {
        BackHandler { selectedPersonalId = null }
    } else if (selectedTab == 4 && activeSmartPlaylist != null) {
        BackHandler { selectedSmartTypeName = null }
    } else if (workSelectionMode) {
        BackHandler {
            workSelectionMode = false
            selectedWorkNamesForDelete = emptySet()
        }
    } else if (artistSelectionMode) {
        BackHandler {
            artistSelectionMode = false
            selectedArtistNamesForDelete = emptySet()
        }
    } else if (personalSelectionMode) {
        BackHandler {
            personalSelectionMode = false
            selectedPersonalIdsForDelete = emptySet()
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        val inDrillDown = (activeCategory != null && activeWorkGroup != null) ||
            (selectedTab == 1 && activeArtist != null) ||
            (selectedTab == 4 && (activePersonalPlaylist != null || activeSmartPlaylist != null))
        if (!inDrillDown) {
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp, bottom = 4.dp),
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items(tabs.size) { idx ->
                    FilterChip(
                        selected = selectedTab == idx,
                        onClick = {
                            updateTab(idx)
                            activeCategory?.let { selectWorkDetail(it, null) }
                            selectArtistDetail(null)
                            selectedPersonalId = null
                            selectedSmartTypeName = null
                            workSelectionMode = false
                            selectedWorkNamesForDelete = emptySet()
                            artistSelectionMode = false
                            selectedArtistNamesForDelete = emptySet()
                            personalSelectionMode = false
                            selectedPersonalIdsForDelete = emptySet()
                        },
                        label = { Text(tabs[idx]) },
                        modifier = Modifier.testTag("playlists_tab_$idx")
                    )
                }
            }
        }

        when (selectedTab) {
            0, 2, 3 -> {
                val category = activeCategory ?: WorkCategory.ANIME
                if (activeWorkGroup != null) {
                    val key = "work:${activeWorkGroup.animeTitle.trim().lowercase()}"
                    val ownerType = when (category) {
                        WorkCategory.ANIME -> CatalogOwnerType.ANIME
                        WorkCategory.SERIES -> CatalogOwnerType.SERIES
                        WorkCategory.FILM -> CatalogOwnerType.FILM
                    }
                    val syncKey = "${ownerType.name}:${activeWorkGroup.animeTitle.trim().lowercase()}"
                    val isSearching = key in searchingProfileKeys
                    val isSyncingCatalog = syncKey in syncingCatalogKeys
                    WorkDetailView(
                        group = activeWorkGroup,
                        allLibraryTracks = allLibraryTracks,
                        isSearching = isSearching,
                        isSyncingCatalog = isSyncingCatalog,
                        identificationFilter = identificationFilter,
                        onSelectIdentificationFilter = ::updateIdentificationFilter,
                        onBack = { selectWorkDetail(category, null) },
                        onPlayAll = {
                            if (activeWorkGroup.allTracks.isNotEmpty()) {
                                onPlayTracks(activeWorkGroup.allTracks, 0)
                            }
                        },
                        onPlaySection = { list, index -> onPlayTracks(list, index) },
                        onPlaySingleTrack = { track -> onPlayTracks(listOf(track), 0) },
                        onReIdentify = { onReIdentifyWork(activeWorkGroup.animeTitle, category) },
                        onRefreshCatalog = { onRefreshCatalog?.invoke(ownerType, activeWorkGroup.animeTitle) },
                        onOpenCatalogPicker = { item -> catalogAssociationTarget = item },
                        onUnlinkCatalog = { catalogId -> onUnlinkCatalog?.invoke(catalogId) },
                        onOpenArtist = onOpenArtist,
                        onEdit = { workEditDialogState = category to activeWorkGroup },
                        onDeleteProfile = { confirmDeleteWorksList = listOf(activeWorkGroup.animeTitle) },
                        onOpenAddTrack = { addTrackToWorkTarget = activeWorkGroup },
                        onEditTrackRole = { track -> editingRoleTrackPair = activeWorkGroup to track },
                        onEditTrackInfo = onEditTrackInfo,
                        onRemoveTrack = onRemoveTrackFromWork,
                        savedScrollPositions = savedScrollPositions,
                        onSaveScroll = onSaveScroll
                    )
                } else {
                    val incompleteCount = remember(currentCategoryGroups) {
                        currentCategoryGroups.count { !it.completeness.isComplete }
                    }
                    val allCategoryTracks = remember(filteredSortedWorkGroups) {
                        filteredSortedWorkGroups.flatMap { it.allTracks }.distinctBy { it.id }
                    }

                    // Search bar for Animes / Séries / Films
                    InlinePlaylistSearchBar(
                        query = currentWorkSearch,
                        placeholder = when (category) {
                            WorkCategory.ANIME -> "Rechercher un animé…"
                            WorkCategory.SERIES -> "Rechercher une série…"
                            WorkCategory.FILM -> "Rechercher un film…"
                        },
                        onQueryChange = { q ->
                            when (category) {
                                WorkCategory.ANIME -> animeSearchQuery = q
                                WorkCategory.SERIES -> seriesSearchQuery = q
                                WorkCategory.FILM -> filmSearchQuery = q
                            }
                        },
                        testTag = "work_list_search_${category.name.lowercase()}"
                    )

                    IdentificationFilterBar(
                        selectedFilter = identificationFilter,
                        onSelectFilter = ::updateIdentificationFilter,
                        testTagPrefix = "work_id_filter"
                    )

                    if (workSelectionMode) {
                        SelectionActionBar(
                            selectedCount = selectedWorkNamesForDelete.size,
                            onSelectAll = {
                                selectedWorkNamesForDelete = filteredSortedWorkGroups.map { it.animeTitle }.toSet()
                            },
                            onCancel = {
                                workSelectionMode = false
                                selectedWorkNamesForDelete = emptySet()
                            },
                            onDeleteSelected = {
                                if (selectedWorkNamesForDelete.isNotEmpty()) {
                                    confirmDeleteWorksList = selectedWorkNamesForDelete.toList()
                                }
                            }
                        )
                    } else {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(modifier = Modifier.weight(1f)) {
                                    SortMenuPill(
                                        currentOption = workSortOption,
                                        prefixText = "${filteredSortedWorkGroups.size} ${category.labelFr.lowercase()}",
                                        onSelectOption = ::updateWorkSort,
                                        testTag = "work_sort_btn"
                                    )
                                }
                                if (allCategoryTracks.isNotEmpty()) {
                                    TextButton(
                                        onClick = { onPlayTracks(allCategoryTracks, 0) },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                        modifier = Modifier.testTag("play_all_${category.name.lowercase()}_btn")
                                    ) {
                                        Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(3.dp))
                                        Text("Tout lire")
                                    }
                                }
                                if (filteredSortedWorkGroups.isNotEmpty()) {
                                    IconButton(
                                        onClick = {
                                            workSelectionMode = true
                                            selectedWorkNamesForDelete = emptySet()
                                        },
                                        modifier = Modifier.testTag("work_select_mode_btn")
                                    ) {
                                        Icon(Icons.Rounded.Checklist, contentDescription = "Sélectionner pour supprimer")
                                    }
                                }
                                if (incompleteCount > 0) {
                                    IconButton(
                                        onClick = { onReIdentifyAllWorks(category) },
                                        modifier = Modifier.testTag("relaunch_all_works_btn")
                                    ) {
                                        Icon(Icons.Rounded.Refresh, contentDescription = "Relancer ($incompleteCount)")
                                    }
                                }
                                Button(
                                    onClick = { workEditDialogState = category to null },
                                    shape = RoundedCornerShape(999.dp),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                    modifier = Modifier.testTag("add_manual_work_btn")
                                ) {
                                    Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Ajouter")
                                }
                            }
                            val categoryProbableDuplicates = remember(probableWorkDuplicates, category) {
                                probableWorkDuplicates.filter { it.entityKind == category.name }
                            }
                            if (categoryProbableDuplicates.isNotEmpty()) {
                                OutlinedButton(
                                    onClick = { probableDuplicatesFilterKind = category.name },
                                    shape = RoundedCornerShape(999.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                    modifier = Modifier
                                        .padding(horizontal = 16.dp, vertical = 2.dp)
                                        .testTag("work_probable_duplicates_btn_${category.name.lowercase()}")
                                ) {
                                    Icon(Icons.Rounded.CompareArrows, null, tint = WarningGold, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "Afficher les doublons probables (${categoryProbableDuplicates.size})",
                                        color = WarningGold
                                    )
                                }
                            }
                        }
                    }

                    if (filteredSortedWorkGroups.isEmpty()) {
                        EmptyPlaylistMessage(
                            when (category) {
                                WorkCategory.ANIME -> "Aucun animé trouvé avec ces critères."
                                WorkCategory.SERIES -> "Aucune série trouvée avec ces critères."
                                WorkCategory.FILM -> "Aucun film trouvé avec ces critères."
                            }
                        )
                    } else {
                        val fallbackIcon: ImageVector = when (category) {
                            WorkCategory.ANIME -> Icons.Rounded.AutoAwesome
                            WorkCategory.SERIES -> Icons.Rounded.LiveTv
                            WorkCategory.FILM -> Icons.Rounded.Movie
                        }
                        val workGridState = rememberPersistedLazyGridState(
                            scrollKey = "playlists_works_${category.name.lowercase()}",
                            savedPositions = savedScrollPositions,
                            itemCount = filteredSortedWorkGroups.size,
                            onSaveScroll = onSaveScroll
                        )
                        // 2x2 Grid with large rounded cover art
                        LazyVerticalGrid(
                            state = workGridState,
                            columns = GridCells.Fixed(2),
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 104.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(
                                items = filteredSortedWorkGroups,
                                key = { "${it.workCategory.name}_${it.animeTitle.trim().lowercase()}" },
                                contentType = { "work_card" }
                            ) { group ->
                                val key = "work:${group.animeTitle.trim().lowercase()}"
                                val isSearching = key in searchingProfileKeys
                                val isSelected = group.animeTitle in selectedWorkNamesForDelete

                                Card(
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (isSelected) {
                                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                                        } else {
                                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                                        }
                                    ),
                                    shape = RoundedCornerShape(20.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(20.dp))
                                        .then(
                                            if (isSelected) Modifier.border(
                                                2.dp,
                                                MaterialTheme.colorScheme.primary,
                                                RoundedCornerShape(20.dp)
                                            ) else Modifier
                                        )
                                        .combinedClickable(
                                            onClick = {
                                                if (workSelectionMode) {
                                                    selectedWorkNamesForDelete = if (isSelected) {
                                                        selectedWorkNamesForDelete - group.animeTitle
                                                    } else {
                                                        selectedWorkNamesForDelete + group.animeTitle
                                                    }
                                                } else {
                                                    selectWorkDetail(category, group.animeTitle.trim().lowercase())
                                                }
                                            },
                                            onLongClick = {
                                                workSelectionMode = true
                                                selectedWorkNamesForDelete = selectedWorkNamesForDelete + group.animeTitle
                                            }
                                        )
                                        .testTag("work_grid_card_${group.animeTitle}")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .aspectRatio(1f)
                                        ) {
                                            ProfileCoverArt(
                                                localPath = group.imageLocalPath,
                                                remoteUrl = group.imageRemoteUrl,
                                                fallbackIcon = fallbackIcon,
                                                contentDescription = group.animeTitle,
                                                size = null,
                                                cornerRadius = 18.dp,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                            ProfileCompletenessBadge(
                                                completeness = group.completeness,
                                                isSearching = isSearching,
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .padding(6.dp)
                                            )
                                            if (workSelectionMode) {
                                                Surface(
                                                    color = Color.Black.copy(alpha = 0.6f),
                                                    shape = CircleShape,
                                                    modifier = Modifier
                                                        .align(Alignment.TopStart)
                                                        .padding(6.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                                        contentDescription = null,
                                                        tint = if (isSelected) MaterialTheme.colorScheme.primary else Color.White,
                                                        modifier = Modifier
                                                            .padding(3.dp)
                                                            .size(20.dp)
                                                    )
                                                }
                                            }
                                        }

                                        Text(
                                            text = group.animeTitle,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )

                                        val subtitle = if (category == WorkCategory.ANIME) {
                                            val breakdown = listOfNotNull(
                                                group.openings.size.takeIf { it > 0 }?.let { "$it OP" },
                                                group.endings.size.takeIf { it > 0 }?.let { "$it ED" },
                                                group.insertSongs.size.takeIf { it > 0 }?.let { "$it Insert" },
                                                group.osts.size.takeIf { it > 0 }?.let { "$it OST" }
                                            ).joinToString(" • ")
                                            if (breakdown.isNotEmpty()) "${group.totalCount} son(s) ($breakdown)" else "0 son"
                                        } else {
                                            "${group.totalCount} OST"
                                        }
                                        Text(
                                            text = subtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            1 -> {
                // ARTISTES TAB
                if (activeArtist != null) {
                    val key = "artist:${activeArtist.artistName.trim().lowercase()}"
                    val syncKey = "ARTIST:${activeArtist.artistName.trim().lowercase()}"
                    val isSearching = key in searchingProfileKeys
                    val isSyncingCatalog = syncKey in syncingCatalogKeys
                    ArtistDetailView(
                        group = activeArtist,
                        allLibraryTracks = allLibraryTracks,
                        isSearching = isSearching,
                        isSyncingCatalog = isSyncingCatalog,
                        identificationFilter = identificationFilter,
                        onSelectIdentificationFilter = ::updateIdentificationFilter,
                        onBack = { selectArtistDetail(null) },
                        onPlayAll = {
                            if (activeArtist.tracks.isNotEmpty()) {
                                onPlayTracks(activeArtist.tracks, 0)
                            }
                        },
                        onPlayTracks = { list, idx -> onPlayTracks(list, idx) },
                        onPlaySingleTrack = { track -> onPlayTracks(listOf(track), 0) },
                        onReIdentify = { onReIdentifyArtist(activeArtist.artistName) },
                        onRefreshCatalog = { onRefreshCatalog?.invoke(CatalogOwnerType.ARTIST, activeArtist.artistName) },
                        onOpenCatalogPicker = { item -> catalogAssociationTarget = item },
                        onUnlinkCatalog = { catalogId -> onUnlinkCatalog?.invoke(catalogId) },
                        onOpenWork = onOpenWork,
                        onEdit = {
                            editingArtistGroup = activeArtist
                            showArtistEditDialog = true
                        },
                        onDeleteProfile = { confirmDeleteArtistsList = listOf(activeArtist.artistName) },
                        onOpenAddTrack = { addTrackToArtistTarget = activeArtist },
                        onEditTrackInfo = onEditTrackInfo,
                        onRemoveTrack = { t -> onRemoveTrackFromArtist(t, activeArtist.artistName) },
                        savedScrollPositions = savedScrollPositions,
                        onSaveScroll = onSaveScroll
                    )
                } else {
                    val incompleteCount = remember(artistGroups) {
                        artistGroups.count { !it.completeness.isComplete }
                    }
                    val allArtistTracks = remember(filteredSortedArtistGroups) {
                        filteredSortedArtistGroups.flatMap { it.tracks }.distinctBy { it.id }
                    }

                    InlinePlaylistSearchBar(
                        query = artistSearchQuery,
                        placeholder = "Rechercher un artiste…",
                        onQueryChange = { artistSearchQuery = it },
                        testTag = "artist_list_search"
                    )

                    IdentificationFilterBar(
                        selectedFilter = identificationFilter,
                        onSelectFilter = ::updateIdentificationFilter,
                        testTagPrefix = "artist_id_filter"
                    )

                    if (artistSelectionMode) {
                        SelectionActionBar(
                            selectedCount = selectedArtistNamesForDelete.size,
                            onSelectAll = {
                                selectedArtistNamesForDelete = filteredSortedArtistGroups.filter { !it.isCollab }.map { it.artistName }.toSet()
                            },
                            onCancel = {
                                artistSelectionMode = false
                                selectedArtistNamesForDelete = emptySet()
                            },
                            onDeleteSelected = {
                                if (selectedArtistNamesForDelete.isNotEmpty()) {
                                    confirmDeleteArtistsList = selectedArtistNamesForDelete.toList()
                                }
                            }
                        )
                    } else {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(modifier = Modifier.weight(1f)) {
                                    SortMenuPill(
                                        currentOption = artistSortOption,
                                        prefixText = "${filteredSortedArtistGroups.size} artiste(s)",
                                        onSelectOption = ::updateArtistSort,
                                        testTag = "artists_sort_btn"
                                    )
                                }
                                if (allArtistTracks.isNotEmpty()) {
                                    TextButton(
                                        onClick = { onPlayTracks(allArtistTracks, 0) },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                        modifier = Modifier.testTag("play_all_artists_btn")
                                    ) {
                                        Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(3.dp))
                                        Text("Tout lire")
                                    }
                                }
                                if (filteredSortedArtistGroups.isNotEmpty()) {
                                    IconButton(
                                        onClick = {
                                            artistSelectionMode = true
                                            selectedArtistNamesForDelete = emptySet()
                                        },
                                        modifier = Modifier.testTag("artist_select_mode_btn")
                                    ) {
                                        Icon(Icons.Rounded.Checklist, contentDescription = "Sélectionner pour supprimer")
                                    }
                                }
                                if (incompleteCount > 0) {
                                    IconButton(
                                        onClick = onReIdentifyAllArtists,
                                        modifier = Modifier.testTag("relaunch_all_artists_btn")
                                    ) {
                                        Icon(Icons.Rounded.Refresh, contentDescription = "Relancer ($incompleteCount)")
                                    }
                                }
                                Button(
                                    onClick = {
                                        editingArtistGroup = null
                                        showArtistEditDialog = true
                                    },
                                    shape = RoundedCornerShape(999.dp),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                    modifier = Modifier.testTag("add_manual_artist_btn")
                                ) {
                                    Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Ajouter")
                                }
                            }
                            if (probableArtistDuplicates.isNotEmpty()) {
                                OutlinedButton(
                                    onClick = { probableDuplicatesFilterKind = "ARTIST" },
                                    shape = RoundedCornerShape(999.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                    modifier = Modifier
                                        .padding(horizontal = 16.dp, vertical = 2.dp)
                                        .testTag("artists_probable_duplicates_btn")
                                ) {
                                    Icon(Icons.Rounded.CompareArrows, null, tint = WarningGold, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "Afficher les doublons probables (${probableArtistDuplicates.size})",
                                        color = WarningGold
                                    )
                                }
                            }
                        }
                    }

                    if (filteredSortedArtistGroups.isEmpty()) {
                        EmptyPlaylistMessage(
                            "Aucun artiste trouvé avec ces critères."
                        )
                    } else {
                        val artistListState = rememberPersistedLazyListState(
                            scrollKey = "playlists_artists",
                            savedPositions = savedScrollPositions,
                            itemCount = filteredSortedArtistGroups.size,
                            onSaveScroll = onSaveScroll
                        )
                        LazyColumn(
                            state = artistListState,
                            contentPadding = PaddingValues(top = 4.dp, bottom = 104.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(
                                count = filteredSortedArtistGroups.size,
                                key = { idx -> filteredSortedArtistGroups[idx].artistName.trim().lowercase() },
                                contentType = { "artist_card" }
                            ) { idx ->
                                val group = filteredSortedArtistGroups[idx]
                                val key = "artist:${group.artistName.trim().lowercase()}"
                                val isSearching = key in searchingProfileKeys
                                val isSelected = group.artistName in selectedArtistNamesForDelete
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .combinedClickable(
                                            onClick = {
                                                if (artistSelectionMode) {
                                                    selectedArtistNamesForDelete = if (isSelected) {
                                                        selectedArtistNamesForDelete - group.artistName
                                                    } else {
                                                        selectedArtistNamesForDelete + group.artistName
                                                    }
                                                } else {
                                                    selectArtistDetail(group.artistName.trim().lowercase())
                                                }
                                            },
                                            onLongClick = {
                                                if (!group.isCollab) {
                                                    artistSelectionMode = true
                                                    selectedArtistNamesForDelete = selectedArtistNamesForDelete + group.artistName
                                                }
                                            }
                                        )
                                        .testTag("artist_card_${group.artistName}")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (artistSelectionMode) {
                                            Icon(
                                                imageVector = if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                                contentDescription = null,
                                                tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier
                                                    .padding(end = 10.dp)
                                                    .size(22.dp)
                                            )
                                        }
                                        ProfileCoverArt(
                                            localPath = group.imageLocalPath,
                                            remoteUrl = group.imageRemoteUrl,
                                            fallbackIcon = Icons.Rounded.Person,
                                            contentDescription = group.artistName,
                                            size = 64.dp,
                                            cornerRadius = 32.dp
                                        )
                                        Spacer(Modifier.width(14.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = group.artistName,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Spacer(Modifier.height(3.dp))
                                            Text(
                                                text = if (group.tracks.isEmpty()) {
                                                    "Aucun morceau associé"
                                                } else if (group.isCollab) {
                                                    "Collab · ${group.tracks.size} morceau(x)"
                                                } else {
                                                    "${group.tracks.size} morceau(x)"
                                                },
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Spacer(Modifier.width(8.dp))
                                        ProfileCompletenessBadge(
                                            completeness = group.completeness,
                                            isSearching = isSearching
                                        )
                                    }
                                    HorizontalDivider(
                                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
                                        thickness = 0.5.dp,
                                        modifier = Modifier.padding(start = 90.dp, end = 16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            else -> {
                // PERSONAL PLAYLISTS (Full Parity)
                if (activePersonalPlaylist != null) {
                    val activeTracks by observePersonalTracks(activePersonalPlaylist.id).collectAsStateWithLifecycle(initialValue = emptyList())
                    PersonalPlaylistDetailView(
                        playlist = activePersonalPlaylist,
                        tracks = activeTracks,
                        identificationFilter = identificationFilter,
                        onSelectIdentificationFilter = ::updateIdentificationFilter,
                        onBack = { selectedPersonalId = null },
                        onPlayAll = {
                            if (activeTracks.isNotEmpty()) {
                                onPlayTracks(activeTracks, 0)
                            }
                        },
                        onPlayTracks = { list, idx -> onPlayTracks(list, idx) },
                        onEdit = {
                            editingPersonalPlaylist = activePersonalPlaylist
                            showPersonalEditDialog = true
                        },
                        onDeletePlaylist = { confirmDeletePersonalIds = listOf(activePersonalPlaylist.id) },
                        onOpenAddTrack = { addTrackToPersonalTarget = activePersonalPlaylist },
                        onMoveTrackUp = { idx ->
                            if (idx > 0 && idx <= activeTracks.lastIndex) {
                                val ids = activeTracks.map { it.id }.toMutableList()
                                val moved = ids.removeAt(idx)
                                ids.add(idx - 1, moved)
                                onReorderPersonalPlaylist(activePersonalPlaylist.id, ids)
                            }
                        },
                        onMoveTrackDown = { idx ->
                            if (idx >= 0 && idx < activeTracks.lastIndex) {
                                val ids = activeTracks.map { it.id }.toMutableList()
                                val moved = ids.removeAt(idx)
                                ids.add(idx + 1, moved)
                                onReorderPersonalPlaylist(activePersonalPlaylist.id, ids)
                            }
                        },
                        onEditTrackInfo = onEditTrackInfo,
                        onRemoveTrack = { track ->
                            onRemoveFromPersonalPlaylist(activePersonalPlaylist.id, track.id)
                        },
                        onOpenArtist = onOpenArtist,
                        onOpenWork = onOpenWork,
                        savedScrollPositions = savedScrollPositions,
                        onSaveScroll = onSaveScroll
                    )
                } else if (activeSmartPlaylist != null) {
                    SmartPlaylistDetailView(
                        group = activeSmartPlaylist,
                        favoriteTrackIds = favoriteTrackIds,
                        onBack = { selectedSmartTypeName = null },
                        onPlayTracks = onPlayTracks,
                        onToggleFavorite = onToggleFavorite,
                        onEditTrackInfo = onEditTrackInfo,
                        onOpenArtist = onOpenArtist,
                        savedScrollPositions = savedScrollPositions,
                        onSaveScroll = onSaveScroll
                    )
                } else {
                    val hasAnyPersonalTracks = remember(filteredSortedPersonalPlaylists, personalPlaylistTrackCounts) {
                        filteredSortedPersonalPlaylists.any { (personalPlaylistTrackCounts[it.id] ?: 0) > 0 }
                    }

                    InlinePlaylistSearchBar(
                        query = personalSearchQuery,
                        placeholder = "Rechercher une playlist personnelle…",
                        onQueryChange = { personalSearchQuery = it },
                        testTag = "personal_list_search"
                    )

                    IdentificationFilterBar(
                        selectedFilter = identificationFilter,
                        onSelectFilter = ::updateIdentificationFilter,
                        testTagPrefix = "personal_id_filter"
                    )

                    if (personalSelectionMode) {
                        SelectionActionBar(
                            selectedCount = selectedPersonalIdsForDelete.size,
                            onSelectAll = {
                                selectedPersonalIdsForDelete = filteredSortedPersonalPlaylists.map { it.id }.toSet()
                            },
                            onCancel = {
                                personalSelectionMode = false
                                selectedPersonalIdsForDelete = emptySet()
                            },
                            onDeleteSelected = {
                                if (selectedPersonalIdsForDelete.isNotEmpty()) {
                                    confirmDeletePersonalIds = selectedPersonalIdsForDelete.toList()
                                }
                            }
                        )
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SortMenuPill(
                                currentOption = personalSortOption,
                                prefixText = "${filteredSortedPersonalPlaylists.size} playlist(s)",
                                onSelectOption = ::updatePersonalSort,
                                testTag = "personal_sort_btn"
                            )
                            Spacer(Modifier.weight(1f))
                            if (hasAnyPersonalTracks && onPlayAllPersonalPlaylists != null) {
                                TextButton(
                                    onClick = onPlayAllPersonalPlaylists,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    modifier = Modifier.testTag("play_all_personal_btn")
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(3.dp))
                                    Text("Tout lire")
                                }
                            }
                            if (filteredSortedPersonalPlaylists.isNotEmpty()) {
                                IconButton(
                                    onClick = {
                                        personalSelectionMode = true
                                        selectedPersonalIdsForDelete = emptySet()
                                    },
                                    modifier = Modifier.testTag("personal_select_mode_btn")
                                ) {
                                    Icon(Icons.Rounded.Checklist, contentDescription = "Sélectionner pour supprimer")
                                }
                            }
                            Button(
                                onClick = {
                                    editingPersonalPlaylist = null
                                    showPersonalEditDialog = true
                                },
                                shape = RoundedCornerShape(999.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                modifier = Modifier.testTag("create_personal_playlist_btn")
                            ) {
                                Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Ajouter")
                            }
                        }
                    }

                    if (filteredSortedPersonalPlaylists.isEmpty() && smartPlaylists.isEmpty()) {
                        EmptyPlaylistMessage(
                            "Aucune playlist personnelle trouvée. Appuyez sur « Ajouter » pour en créer une."
                        )
                    } else {
                        val personalGridState = rememberPersistedLazyGridState(
                            scrollKey = "playlists_personal",
                            savedPositions = savedScrollPositions,
                            itemCount = filteredSortedPersonalPlaylists.size + if (smartPlaylists.isNotEmpty()) 1 else 0,
                            onSaveScroll = onSaveScroll
                        )
                        LazyVerticalGrid(
                            state = personalGridState,
                            columns = GridCells.Fixed(2),
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 104.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            if (smartPlaylists.isNotEmpty()) {
                                item(span = { GridItemSpan(2) }, key = "smart_playlists_section") {
                                    SmartPlaylistsHeaderRow(
                                        smartPlaylists = smartPlaylists,
                                        onSelectSmartPlaylist = { group -> selectedSmartTypeName = group.type.name },
                                        onOpenStatistics = onOpenStatistics
                                    )
                                }
                            }
                            if (filteredSortedPersonalPlaylists.isEmpty()) {
                                item(span = { GridItemSpan(2) }, key = "empty_personal_hint") {
                                    Text(
                                        text = "Aucune playlist personnelle trouvée. Appuyez sur « Ajouter » pour en créer une.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(vertical = 12.dp)
                                    )
                                }
                            }
                            items(
                                items = filteredSortedPersonalPlaylists,
                                key = { it.id },
                                contentType = { "personal_card" }
                            ) { pl ->
                                val plTrackCount = personalPlaylistTrackCounts[pl.id] ?: 0
                                val comp = remember(pl) { pl.computeCompleteness() }
                                val isSelected = pl.id in selectedPersonalIdsForDelete

                                Card(
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (isSelected) {
                                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                                        } else {
                                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                                        }
                                    ),
                                    shape = RoundedCornerShape(20.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(20.dp))
                                        .then(
                                            if (isSelected) Modifier.border(
                                                2.dp,
                                                MaterialTheme.colorScheme.primary,
                                                RoundedCornerShape(20.dp)
                                            ) else Modifier
                                        )
                                        .combinedClickable(
                                            onClick = {
                                                if (personalSelectionMode) {
                                                    selectedPersonalIdsForDelete = if (isSelected) {
                                                        selectedPersonalIdsForDelete - pl.id
                                                    } else {
                                                        selectedPersonalIdsForDelete + pl.id
                                                    }
                                                } else {
                                                    selectedPersonalId = pl.id
                                                }
                                            },
                                            onLongClick = {
                                                personalSelectionMode = true
                                                selectedPersonalIdsForDelete = selectedPersonalIdsForDelete + pl.id
                                            }
                                        )
                                        .testTag("personal_grid_card_${pl.id}")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .aspectRatio(1f)
                                        ) {
                                            ProfileCoverArt(
                                                localPath = pl.imageLocalPath,
                                                remoteUrl = pl.imageRemoteUrl,
                                                fallbackIcon = Icons.Rounded.Album,
                                                contentDescription = pl.name,
                                                size = null,
                                                cornerRadius = 18.dp,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                            ProfileCompletenessBadge(
                                                completeness = comp,
                                                isSearching = false,
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .padding(6.dp)
                                            )
                                            if (personalSelectionMode) {
                                                Surface(
                                                    color = Color.Black.copy(alpha = 0.6f),
                                                    shape = CircleShape,
                                                    modifier = Modifier
                                                        .align(Alignment.TopStart)
                                                        .padding(6.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                                        contentDescription = null,
                                                        tint = if (isSelected) MaterialTheme.colorScheme.primary else Color.White,
                                                        modifier = Modifier
                                                            .padding(3.dp)
                                                            .size(20.dp)
                                                    )
                                                }
                                            }
                                        }
                                        Text(
                                            text = pl.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "$plTrackCount morceau(x)",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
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

    // Dialogs
    workEditDialogState?.let { (category, group) ->
        val allWorkNames = remember(animeGroups, seriesGroups, filmGroups) {
            (animeGroups + seriesGroups + filmGroups).map { it.animeTitle }
        }
        WorkProfileEditDialog(
            initialGroup = group,
            workCategory = category,
            existingNames = allWorkNames,
            onCopyLocalImage = onCopyLocalProfileImage,
            onSave = { originalKey, name, imageUrl, localImagePath, removeImage, mediaType, autoSearch ->
                onSaveManualWork(
                    originalKey,
                    name,
                    imageUrl,
                    localImagePath,
                    removeImage,
                    mediaType,
                    category,
                    autoSearch
                )
                selectWorkDetail(category, name.trim().lowercase())
                workEditDialogState = null
            },
            onDismiss = { workEditDialogState = null }
        )
    }

    addTrackToWorkTarget?.let { group ->
        AddTrackToAnimeDialog(
            animeName = group.animeTitle,
            ostOnly = group.workCategory != WorkCategory.ANIME,
            allLibraryTracks = allLibraryTracks,
            alreadyAddedTrackIds = assignedToAnyWorkIds,
            currentPlayingTrackId = currentPlayingTrackId,
            isPlaying = isPlaying,
            onFetchSuggestions = onFetchAnimeSongSuggestions,
            onTogglePreview = onTogglePlayPreview,
            onAddTracks = { drafts ->
                onAssignTracksToWork(drafts, group.animeTitle, group.workCategory)
                addTrackToWorkTarget = null
            },
            onDismiss = { addTrackToWorkTarget = null }
        )
    }

    editingRoleTrackPair?.let { (group, track) ->
        EditAnimeTrackRoleDialog(
            track = track,
            onSave = { role, number ->
                onAssignTrackToWork(track, group.animeTitle, role, number, group.workCategory)
                editingRoleTrackPair = null
            },
            onDismiss = { editingRoleTrackPair = null }
        )
    }

    if (showArtistEditDialog) {
        val allArtistNames = remember(artistGroups) { artistGroups.map { it.artistName } }
        ArtistProfileEditDialog(
            initialGroup = editingArtistGroup,
            existingNames = allArtistNames,
            onCopyLocalImage = onCopyLocalProfileImage,
            onSave = { originalKey, name, imageUrl, localImagePath, removeImage, autoSearch ->
                onSaveManualArtist(
                    originalKey,
                    name,
                    imageUrl,
                    localImagePath,
                    removeImage,
                    autoSearch
                )
                selectArtistDetail(name.trim().lowercase())
                showArtistEditDialog = false
                editingArtistGroup = null
            },
            onDismiss = {
                showArtistEditDialog = false
                editingArtistGroup = null
            }
        )
    }

    addTrackToArtistTarget?.let { group ->
        AddTrackToArtistDialog(
            artistName = group.artistName,
            allLibraryTracks = allLibraryTracks,
            alreadyAddedTrackIds = assignedToAnyArtistIds,
            currentPlayingTrackId = currentPlayingTrackId,
            isPlaying = isPlaying,
            onTogglePreview = onTogglePlayPreview,
            onAddTracks = { tracks ->
                onAssignTracksToArtist(tracks, group.artistName)
                addTrackToArtistTarget = null
            },
            onDismiss = { addTrackToArtistTarget = null }
        )
    }

    if (showPersonalEditDialog) {
        val allPersonalNames = remember(personalPlaylists) { personalPlaylists.map { it.name } }
        PersonalPlaylistEditDialog(
            initialPlaylist = editingPersonalPlaylist,
            existingNames = allPersonalNames,
            onCopyLocalImage = onCopyLocalProfileImage,
            onSave = { playlistId, name, imageUrl, localImagePath, removeImage ->
                onSavePersonalPlaylistProfile(playlistId, name, imageUrl, localImagePath, removeImage)
                showPersonalEditDialog = false
                editingPersonalPlaylist = null
            },
            onDismiss = {
                showPersonalEditDialog = false
                editingPersonalPlaylist = null
            }
        )
    }

    addTrackToPersonalTarget?.let { pl ->
        val plTracks by observePersonalTracks(pl.id).collectAsStateWithLifecycle(initialValue = emptyList())
        val alreadyIds = remember(plTracks) {
            plTracks.map { it.id }.toSet()
        }
        AddTracksToPersonalPlaylistDialog(
            playlistName = pl.name,
            allLibraryTracks = allLibraryTracks,
            alreadyAddedTrackIds = alreadyIds,
            currentPlayingTrackId = currentPlayingTrackId,
            isPlaying = isPlaying,
            onTogglePreview = onTogglePlayPreview,
            onAddTracks = { tracks ->
                onAddTracksToPersonalPlaylist(pl.id, tracks.map { it.id })
                addTrackToPersonalTarget = null
            },
            onDismiss = { addTrackToPersonalTarget = null }
        )
    }

    probableDuplicatesFilterKind?.let { kind ->
        val scopedCandidates = remember(kind, probableArtistDuplicates, probableWorkDuplicates) {
            if (kind == "ARTIST") {
                probableArtistDuplicates
            } else {
                probableWorkDuplicates.filter { it.entityKind == kind }
            }
        }
        ProbableArtistDuplicatesDialog(
            candidates = scopedCandidates,
            onDismissAsNotDuplicate = onDismissProbableDuplicate,
            onMergePair = onMergeProbableDuplicate,
            onClose = { probableDuplicatesFilterKind = null }
        )
    }

    confirmDeleteWorksList?.let { names ->
        AlertDialog(
            onDismissRequest = { confirmDeleteWorksList = null },
            title = { Text("Supprimer ${names.size} fiche(s) ?") },
            text = {
                Text(
                    "Ces fiches seront retirées, mais toutes les musiques associées resteront conservées dans votre bibliothèque (Morceaux et Dossiers)."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteWorkProfiles(names)
                        confirmDeleteWorksList = null
                        workSelectionMode = false
                        selectedWorkNamesForDelete = emptySet()
                        activeCategory?.let { selectWorkDetail(it, null) }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("confirm_delete_works_btn")
                ) {
                    Text("Supprimer")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteWorksList = null }) { Text("Annuler") }
            }
        )
    }

    confirmDeleteArtistsList?.let { names ->
        AlertDialog(
            onDismissRequest = { confirmDeleteArtistsList = null },
            title = { Text("Supprimer ${names.size} artiste(s) ?") },
            text = {
                Text(
                    "Les fiches sélectionnées seront supprimées, mais vos morceaux resteront dans la bibliothèque (Morceaux et Dossiers)."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteArtistProfiles(names)
                        confirmDeleteArtistsList = null
                        artistSelectionMode = false
                        selectedArtistNamesForDelete = emptySet()
                        selectArtistDetail(null)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("confirm_delete_artists_btn")
                ) {
                    Text("Supprimer")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteArtistsList = null }) { Text("Annuler") }
            }
        )
    }

    confirmDeletePersonalIds?.let { ids ->
        AlertDialog(
            onDismissRequest = { confirmDeletePersonalIds = null },
            title = { Text("Supprimer ${ids.size} playlist(s) ?") },
            text = {
                Text(
                    "Les playlists sélectionnées seront supprimées, mais tous vos morceaux resteront dans la bibliothèque."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeletePersonalPlaylists(ids)
                        confirmDeletePersonalIds = null
                        personalSelectionMode = false
                        selectedPersonalIdsForDelete = emptySet()
                        if (selectedPersonalId in ids) selectedPersonalId = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("confirm_delete_personals_btn")
                ) {
                    Text("Supprimer")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeletePersonalIds = null }) { Text("Annuler") }
            }
        )
    }

    catalogAssociationTarget?.let { catalogItem ->
        CatalogAssociationPickerDialog(
            catalogItem = catalogItem,
            allLibraryTracks = allLibraryTracks,
            currentPlayingTrackId = currentPlayingTrackId,
            isPlaying = isPlaying,
            onTogglePreview = onTogglePlayPreview,
            onAssociateTrack = { track ->
                onLinkCatalogToTrack?.invoke(catalogItem.id, track.id)
                catalogAssociationTarget = null
            },
            onDismiss = { catalogAssociationTarget = null }
        )
    }
}

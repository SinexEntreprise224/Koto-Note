package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.FiberNew
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.MoreVert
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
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
import com.example.domain.model.SmartPlaylistType
import com.example.domain.model.SortOption
import com.example.domain.model.WorkCategory
import com.example.ui.components.IdentificationFilterBar
import com.example.ui.components.SortMenuPill
import com.example.ui.components.TrackCoverArt
import com.example.ui.components.formatDurationMs
import com.example.ui.components.matchesIdentificationFilter
import com.example.ui.components.matchesProfileIdentificationFilter
import com.example.ui.components.rememberPersistedLazyGridState
import com.example.ui.components.rememberPersistedLazyListState
import com.example.ui.theme.ConfidenceMint
import com.example.ui.theme.OstCoral
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.VinylAmber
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
    onRemoveTrackFromArtist: (TrackEntity) -> Unit,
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
                        onRemoveTrack = onRemoveTrackFromArtist,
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
                                selectedArtistNamesForDelete = filteredSortedArtistGroups.map { it.artistName }.toSet()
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
                                                artistSelectionMode = true
                                                selectedArtistNamesForDelete = selectedArtistNamesForDelete + group.artistName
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

@Composable
private fun InlinePlaylistSearchBar(
    query: String,
    placeholder: String,
    onQueryChange: (String) -> Unit,
    testTag: String
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(999.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .height(40.dp)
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
                if (query.isEmpty()) {
                    Text(
                        text = placeholder,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(testTag)
                )
            }
            if (query.isNotEmpty()) {
                IconButton(
                    onClick = { onQueryChange("") },
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Effacer", modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

@Composable
private fun SelectionActionBar(
    selectedCount: Int,
    onSelectAll: () -> Unit,
    onCancel: () -> Unit,
    onDeleteSelected: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "$selectedCount sélectionné(s)",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f)
        )
        TextButton(onClick = onSelectAll) { Text("Tout") }
        TextButton(onClick = onCancel) { Text("Annuler") }
        Button(
            onClick = onDeleteSelected,
            enabled = selectedCount > 0,
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
            shape = RoundedCornerShape(999.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            modifier = Modifier.testTag("selection_delete_btn")
        ) {
            Icon(Icons.Rounded.Delete, null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("Supprimer")
        }
    }
}

@Composable
private fun WorkDetailView(
    group: AnimePlaylistGroup,
    allLibraryTracks: List<TrackEntity>,
    isSearching: Boolean,
    isSyncingCatalog: Boolean,
    identificationFilter: IdentificationFilter,
    onSelectIdentificationFilter: (IdentificationFilter) -> Unit,
    onBack: () -> Unit,
    onPlayAll: () -> Unit,
    onPlaySection: (List<TrackEntity>, Int) -> Unit,
    onPlaySingleTrack: (TrackEntity) -> Unit,
    onReIdentify: () -> Unit,
    onRefreshCatalog: () -> Unit,
    onOpenCatalogPicker: (CatalogTrackEntity) -> Unit,
    onUnlinkCatalog: (Long) -> Unit,
    onOpenArtist: ((String) -> Unit)?,
    onEdit: () -> Unit,
    onDeleteProfile: () -> Unit,
    onOpenAddTrack: () -> Unit,
    onEditTrackRole: (TrackEntity) -> Unit,
    onEditTrackInfo: (TrackEntity) -> Unit,
    onRemoveTrack: (TrackEntity) -> Unit,
    savedScrollPositions: Map<String, ScrollPositionState>,
    onSaveScroll: (String, Int, Int) -> Unit
) {
    var detailTrackQuery by rememberSaveable(group.animeTitle, group.workCategory) { mutableStateOf("") }
    val q = detailTrackQuery.trim().lowercase()
    val filteredOpenings = remember(group.openings, q, identificationFilter) {
        group.openings.filter { t ->
            t.matchesIdentificationFilter(identificationFilter) &&
                (q.isEmpty() || t.title.lowercase().contains(q) || t.artist.lowercase().contains(q) || t.fileName.lowercase().contains(q))
        }
    }
    val filteredEndings = remember(group.endings, q, identificationFilter) {
        group.endings.filter { t ->
            t.matchesIdentificationFilter(identificationFilter) &&
                (q.isEmpty() || t.title.lowercase().contains(q) || t.artist.lowercase().contains(q) || t.fileName.lowercase().contains(q))
        }
    }
    val filteredInsertSongs = remember(group.insertSongs, q, identificationFilter) {
        group.insertSongs.filter { t ->
            t.matchesIdentificationFilter(identificationFilter) &&
                (q.isEmpty() || t.title.lowercase().contains(q) || t.artist.lowercase().contains(q) || t.fileName.lowercase().contains(q))
        }
    }
    val filteredOsts = remember(group.osts, q, identificationFilter) {
        group.osts.filter { t ->
            t.matchesIdentificationFilter(identificationFilter) &&
                (q.isEmpty() || t.title.lowercase().contains(q) || t.artist.lowercase().contains(q) || t.fileName.lowercase().contains(q))
        }
    }
    val isAnime = group.workCategory == WorkCategory.ANIME
    val tracksById = remember(allLibraryTracks) { allLibraryTracks.associateBy { it.id } }
    val scopedCatalogs = remember(group.catalogTracks, isAnime, q, tracksById) {
        group.catalogTracks.filter { item ->
            val allowedByType = if (isAnime) true else (item.themeType == null || item.themeType == AnimeThemeType.OST)
            if (!allowedByType) return@filter false
            if (q.isEmpty()) return@filter true
            val matchedTrack = item.matchedTrackId?.let { tracksById[it] }
            item.title.lowercase().contains(q) ||
                item.artistCredit.lowercase().contains(q) ||
                (item.episodeNote?.lowercase()?.contains(q) == true) ||
                (matchedTrack?.fileName?.lowercase()?.contains(q) == true) ||
                (matchedTrack?.title?.lowercase()?.contains(q) == true)
        }
    }
    val matchedCatalogs = remember(scopedCatalogs) { scopedCatalogs.filter { it.matchedTrackId != null } }
    val unmatchedCatalogs = remember(scopedCatalogs) { scopedCatalogs.filter { it.matchedTrackId == null } }

    val fallbackIcon = when (group.workCategory) {
        WorkCategory.ANIME -> Icons.Rounded.AutoAwesome
        WorkCategory.SERIES -> Icons.Rounded.LiveTv
        WorkCategory.FILM -> Icons.Rounded.Movie
    }
    val detailListState = rememberPersistedLazyListState(
        scrollKey = "work_detail_${group.workCategory.name.lowercase()}_${group.animeTitle.trim().lowercase()}",
        savedPositions = savedScrollPositions,
        itemCount = group.totalCount + scopedCatalogs.size + 6,
        onSaveScroll = onSaveScroll
    )

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 6.dp, end = 8.dp, top = 10.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("anime_detail_back_btn")
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Retour")
            }
            Text(
                text = group.animeTitle,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onReIdentify, modifier = Modifier.testTag("anime_detail_relaunch_btn")) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Actualiser")
            }
            IconButton(onClick = onEdit, modifier = Modifier.testTag("anime_detail_edit_btn")) {
                Icon(Icons.Rounded.Edit, contentDescription = "Modifier")
            }
            IconButton(onClick = onDeleteProfile, modifier = Modifier.testTag("anime_detail_delete_btn")) {
                Icon(Icons.Rounded.Delete, contentDescription = "Supprimer cette fiche", tint = MaterialTheme.colorScheme.error)
            }
            if (group.allTracks.isNotEmpty()) {
                IconButton(onClick = onPlayAll, modifier = Modifier.testTag("anime_detail_play_all_btn")) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = "Tout lire", tint = MaterialTheme.colorScheme.primary)
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f), thickness = 0.5.dp)

        LazyColumn(
            state = detailListState,
            contentPadding = PaddingValues(16.dp, 14.dp, 16.dp, 104.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    shape = RoundedCornerShape(22.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ProfileCoverArt(
                                localPath = group.imageLocalPath,
                                remoteUrl = group.imageRemoteUrl,
                                fallbackIcon = fallbackIcon,
                                contentDescription = group.animeTitle,
                                size = 104.dp,
                                cornerRadius = 20.dp
                            )
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = group.animeTitle,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = StudioCyan
                                )
                                val meta = listOfNotNull(
                                    group.mediaType?.takeIf { it.isNotBlank() } ?: group.workCategory.singularFr,
                                    "${group.totalCount} son(s)"
                                ).joinToString(" • ")
                                Text(
                                    text = meta,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        ProfileCompletenessGauge(
                            completeness = group.completeness,
                            isSearching = isSearching
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = onOpenAddTrack,
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("anime_add_track_btn")
                            ) {
                                Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Ajouter un son")
                            }
                            OutlinedButton(
                                onClick = onEdit,
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier.testTag("anime_edit_info_btn")
                            ) {
                                Icon(Icons.Rounded.Edit, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Modifier")
                            }
                        }
                    }
                }
            }

            if (group.totalCount > 0 || scopedCatalogs.isNotEmpty()) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(40.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Box(modifier = Modifier.weight(1f)) {
                                if (detailTrackQuery.isEmpty()) {
                                    Text(
                                        text = "Rechercher un son dans ${group.animeTitle}…",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                BasicTextField(
                                    value = detailTrackQuery,
                                    onValueChange = { detailTrackQuery = it },
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("work_detail_track_search")
                                )
                            }
                            if (detailTrackQuery.isNotEmpty()) {
                                IconButton(onClick = { detailTrackQuery = "" }, modifier = Modifier.size(28.dp)) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Effacer", modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }

            if (group.totalCount > 0) {
                item {
                    IdentificationFilterBar(
                        selectedFilter = identificationFilter,
                        onSelectFilter = onSelectIdentificationFilter,
                        testTagPrefix = "work_detail_id_filter"
                    )
                }
            }

            if (group.totalCount == 0 && scopedCatalogs.isEmpty()) {
                item {
                    Text(
                        text = if (isAnime) {
                            "Aucun son associé. Appuyez sur « Ajouter un son » pour associer un Opening, un Ending ou un OST."
                        } else {
                            "Aucun OST associé. Appuyez sur « Ajouter un son » pour associer des OST depuis vos fichiers locaux."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)
                    )
                }
            }

            if (isAnime && filteredOpenings.isNotEmpty()) {
                item {
                    Text(
                        text = "Openings (${filteredOpenings.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = StudioCyan
                    )
                }
                items(filteredOpenings.size, key = { idx -> "op_${filteredOpenings[idx].id}" }) { idx ->
                    val track = filteredOpenings[idx]
                    WorkTrackRowWithActions(
                        prefix = track.animeThemeNumber?.let { "OP$it" } ?: "OP",
                        track = track,
                        allowRoleEdit = true,
                        onPlay = { onPlaySection(filteredOpenings, idx) },
                        onOpenArtist = onOpenArtist,
                        onEditRole = { onEditTrackRole(track) },
                        onEditInfo = { onEditTrackInfo(track) },
                        onRemove = { onRemoveTrack(track) }
                    )
                }
            }

            if (isAnime && filteredEndings.isNotEmpty()) {
                item {
                    Text(
                        text = "Endings (${filteredEndings.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = VinylAmber
                    )
                }
                items(filteredEndings.size, key = { idx -> "ed_${filteredEndings[idx].id}" }) { idx ->
                    val track = filteredEndings[idx]
                    WorkTrackRowWithActions(
                        prefix = track.animeThemeNumber?.let { "ED$it" } ?: "ED",
                        track = track,
                        allowRoleEdit = true,
                        onPlay = { onPlaySection(filteredEndings, idx) },
                        onOpenArtist = onOpenArtist,
                        onEditRole = { onEditTrackRole(track) },
                        onEditInfo = { onEditTrackInfo(track) },
                        onRemove = { onRemoveTrack(track) }
                    )
                }
            }

            if (isAnime && filteredInsertSongs.isNotEmpty()) {
                item {
                    Text(
                        text = "Insert Songs (${filteredInsertSongs.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = ConfidenceMint
                    )
                }
                items(filteredInsertSongs.size, key = { idx -> "ins_${filteredInsertSongs[idx].id}" }) { idx ->
                    val track = filteredInsertSongs[idx]
                    WorkTrackRowWithActions(
                        prefix = "Insert",
                        track = track,
                        allowRoleEdit = true,
                        onPlay = { onPlaySection(filteredInsertSongs, idx) },
                        onOpenArtist = onOpenArtist,
                        onEditRole = { onEditTrackRole(track) },
                        onEditInfo = { onEditTrackInfo(track) },
                        onRemove = { onRemoveTrack(track) }
                    )
                }
            }

            if (filteredOsts.isNotEmpty()) {
                item {
                    Text(
                        text = "OST (${filteredOsts.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = OstCoral
                    )
                }
                items(filteredOsts.size, key = { idx -> "ost_${filteredOsts[idx].id}" }) { idx ->
                    val track = filteredOsts[idx]
                    WorkTrackRowWithActions(
                        prefix = "OST",
                        track = track,
                        allowRoleEdit = isAnime,
                        onPlay = { onPlaySection(filteredOsts, idx) },
                        onOpenArtist = onOpenArtist,
                        onEditRole = { onEditTrackRole(track) },
                        onEditInfo = { onEditTrackInfo(track) },
                        onRemove = { onRemoveTrack(track) }
                    )
                }
            }

            item {
                CatalogSectionHeader(
                    title = "Catalogue & correspondances",
                    matchedCount = matchedCatalogs.size,
                    unmatchedCount = unmatchedCatalogs.size,
                    isSyncing = isSyncingCatalog,
                    onRefresh = onRefreshCatalog
                )
            }

            if (matchedCatalogs.isNotEmpty()) {
                item {
                    Text(
                        text = "Titres identifiés (${matchedCatalogs.size})",
                        style = MaterialTheme.typography.titleSmall,
                        color = ConfidenceMint,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                items(matchedCatalogs.size, key = { idx -> "wcat_m_${matchedCatalogs[idx].id}" }) { idx ->
                    val item = matchedCatalogs[idx]
                    val matchedTrack = item.matchedTrackId?.let { tracksById[it] }
                    CatalogTrackRow(
                        item = item,
                        matchedTrack = matchedTrack,
                        showThemeBadge = true,
                        onPlayMatched = { matchedTrack?.let(onPlaySingleTrack) },
                        onOpenArtist = onOpenArtist,
                        onAssignLocalFile = { onOpenCatalogPicker(item) },
                        onUnlink = { onUnlinkCatalog(item.id) }
                    )
                }
            }

            if (unmatchedCatalogs.isNotEmpty()) {
                item {
                    Text(
                        text = "Titres non identifiés (${unmatchedCatalogs.size})",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                items(unmatchedCatalogs.size, key = { idx -> "wcat_u_${unmatchedCatalogs[idx].id}" }) { idx ->
                    val item = unmatchedCatalogs[idx]
                    CatalogTrackRow(
                        item = item,
                        matchedTrack = null,
                        showThemeBadge = true,
                        onPlayMatched = {},
                        onOpenArtist = onOpenArtist,
                        onAssignLocalFile = { onOpenCatalogPicker(item) },
                        onUnlink = {}
                    )
                }
            }
        }
    }
}

@Composable
private fun ArtistDetailView(
    group: ArtistPlaylistGroup,
    allLibraryTracks: List<TrackEntity>,
    isSearching: Boolean,
    isSyncingCatalog: Boolean,
    identificationFilter: IdentificationFilter,
    onSelectIdentificationFilter: (IdentificationFilter) -> Unit,
    onBack: () -> Unit,
    onPlayAll: () -> Unit,
    onPlayTracks: (List<TrackEntity>, Int) -> Unit,
    onPlaySingleTrack: (TrackEntity) -> Unit,
    onReIdentify: () -> Unit,
    onRefreshCatalog: () -> Unit,
    onOpenCatalogPicker: (CatalogTrackEntity) -> Unit,
    onUnlinkCatalog: (Long) -> Unit,
    onOpenWork: ((String, WorkCategory?) -> Unit)?,
    onEdit: () -> Unit,
    onDeleteProfile: () -> Unit,
    onOpenAddTrack: () -> Unit,
    onEditTrackInfo: (TrackEntity) -> Unit,
    onRemoveTrack: (TrackEntity) -> Unit,
    savedScrollPositions: Map<String, ScrollPositionState>,
    onSaveScroll: (String, Int, Int) -> Unit
) {
    var trackSearchQuery by rememberSaveable(group.artistName) { mutableStateOf("") }
    val q = trackSearchQuery.trim().lowercase()
    val filteredTracks = remember(group.tracks, q, identificationFilter) {
        group.tracks.filter { t ->
            t.matchesIdentificationFilter(identificationFilter) && (
                q.isEmpty() ||
                    t.title.lowercase().contains(q) ||
                    t.fileName.lowercase().contains(q) ||
                    (t.animeTitle?.lowercase()?.contains(q) == true) ||
                    (t.ostWorkTitle?.lowercase()?.contains(q) == true)
                )
        }
    }
    val tracksById = remember(allLibraryTracks) { allLibraryTracks.associateBy { it.id } }
    val scopedCatalogs = remember(group.catalogTracks, q, tracksById) {
        group.catalogTracks.filter { item ->
            if (q.isEmpty()) return@filter true
            val matchedTrack = item.matchedTrackId?.let { tracksById[it] }
            item.title.lowercase().contains(q) ||
                item.artistCredit.lowercase().contains(q) ||
                (matchedTrack?.fileName?.lowercase()?.contains(q) == true) ||
                (matchedTrack?.title?.lowercase()?.contains(q) == true)
        }
    }
    val matchedCatalogs = remember(scopedCatalogs) { scopedCatalogs.filter { it.matchedTrackId != null } }
    val unmatchedCatalogs = remember(scopedCatalogs) { scopedCatalogs.filter { it.matchedTrackId == null } }

    val detailListState = rememberPersistedLazyListState(
        scrollKey = "artist_detail_${group.artistName.trim().lowercase()}",
        savedPositions = savedScrollPositions,
        itemCount = filteredTracks.size + scopedCatalogs.size + 6,
        onSaveScroll = onSaveScroll
    )

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 6.dp, end = 8.dp, top = 10.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("artist_detail_back_btn")
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Retour aux artistes")
            }
            Text(
                text = group.artistName,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onReIdentify, modifier = Modifier.testTag("artist_detail_relaunch_btn")) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Actualiser")
            }
            IconButton(onClick = onEdit, modifier = Modifier.testTag("artist_detail_edit_btn")) {
                Icon(Icons.Rounded.Edit, contentDescription = "Modifier")
            }
            IconButton(onClick = onDeleteProfile, modifier = Modifier.testTag("artist_detail_delete_btn")) {
                Icon(Icons.Rounded.Delete, contentDescription = "Supprimer cet artiste", tint = MaterialTheme.colorScheme.error)
            }
            if (group.tracks.isNotEmpty()) {
                IconButton(onClick = onPlayAll, modifier = Modifier.testTag("artist_detail_play_all_btn")) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = "Tout lire", tint = MaterialTheme.colorScheme.primary)
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f), thickness = 0.5.dp)

        LazyColumn(
            state = detailListState,
            contentPadding = PaddingValues(16.dp, 14.dp, 16.dp, 104.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    shape = RoundedCornerShape(22.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ProfileCoverArt(
                                localPath = group.imageLocalPath,
                                remoteUrl = group.imageRemoteUrl,
                                fallbackIcon = Icons.Rounded.Person,
                                contentDescription = group.artistName,
                                size = 96.dp,
                                cornerRadius = 48.dp
                            )
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = group.artistName,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = VinylAmber
                                )
                                Text(
                                    text = "${group.tracks.size} morceau(x)",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        ProfileCompletenessGauge(
                            completeness = group.completeness,
                            isSearching = isSearching
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = onOpenAddTrack,
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("artist_add_track_btn")
                            ) {
                                Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Ajouter un son")
                            }
                            OutlinedButton(
                                onClick = onEdit,
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier.testTag("artist_edit_info_btn")
                            ) {
                                Icon(Icons.Rounded.Edit, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Modifier")
                            }
                        }
                    }
                }
            }

            if (group.tracks.isNotEmpty() || scopedCatalogs.isNotEmpty()) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(40.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Box(modifier = Modifier.weight(1f)) {
                                if (trackSearchQuery.isEmpty()) {
                                    Text(
                                        text = "Rechercher un son de ${group.artistName}…",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                BasicTextField(
                                    value = trackSearchQuery,
                                    onValueChange = { trackSearchQuery = it },
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("artist_detail_track_search")
                                )
                            }
                            if (trackSearchQuery.isNotEmpty()) {
                                IconButton(onClick = { trackSearchQuery = "" }, modifier = Modifier.size(28.dp)) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Effacer", modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }

            if (group.tracks.isNotEmpty()) {
                item {
                    IdentificationFilterBar(
                        selectedFilter = identificationFilter,
                        onSelectFilter = onSelectIdentificationFilter,
                        testTagPrefix = "artist_detail_id_filter"
                    )
                }
            }

            if (group.tracks.isEmpty()) {
                item {
                    Text(
                        text = "Aucun morceau associé à cet artiste. Appuyez sur « Ajouter un son » pour associer une musique locale.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)
                    )
                }
            } else {
                items(filteredTracks.size, key = { idx -> "art_${filteredTracks[idx].id}" }) { idx ->
                    val track = filteredTracks[idx]
                    ArtistTrackRowWithActions(
                        prefix = "${idx + 1}",
                        track = track,
                        onPlay = { onPlayTracks(filteredTracks, idx) },
                        onOpenWork = onOpenWork,
                        onEditInfo = { onEditTrackInfo(track) },
                        onRemove = { onRemoveTrack(track) }
                    )
                }
            }

            item {
                CatalogSectionHeader(
                    title = "Discographie & correspondances",
                    matchedCount = matchedCatalogs.size,
                    unmatchedCount = unmatchedCatalogs.size,
                    isSyncing = isSyncingCatalog,
                    onRefresh = onRefreshCatalog
                )
            }

            if (matchedCatalogs.isNotEmpty()) {
                item {
                    Text(
                        text = "Titres identifiés (${matchedCatalogs.size})",
                        style = MaterialTheme.typography.titleSmall,
                        color = ConfidenceMint,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                items(matchedCatalogs.size, key = { idx -> "acat_m_${matchedCatalogs[idx].id}" }) { idx ->
                    val item = matchedCatalogs[idx]
                    val matchedTrack = item.matchedTrackId?.let { tracksById[it] }
                    CatalogTrackRow(
                        item = item,
                        matchedTrack = matchedTrack,
                        showThemeBadge = false,
                        onPlayMatched = { matchedTrack?.let(onPlaySingleTrack) },
                        onOpenArtist = null,
                        onAssignLocalFile = { onOpenCatalogPicker(item) },
                        onUnlink = { onUnlinkCatalog(item.id) }
                    )
                }
            }

            if (unmatchedCatalogs.isNotEmpty()) {
                item {
                    Text(
                        text = "Titres non identifiés (${unmatchedCatalogs.size})",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                items(unmatchedCatalogs.size, key = { idx -> "acat_u_${unmatchedCatalogs[idx].id}" }) { idx ->
                    val item = unmatchedCatalogs[idx]
                    CatalogTrackRow(
                        item = item,
                        matchedTrack = null,
                        showThemeBadge = false,
                        onPlayMatched = {},
                        onOpenArtist = null,
                        onAssignLocalFile = { onOpenCatalogPicker(item) },
                        onUnlink = {}
                    )
                }
            }
        }
    }
}

@Composable
private fun CatalogSectionHeader(
    title: String,
    matchedCount: Int,
    unmatchedCount: Int,
    isSyncing: Boolean,
    onRefresh: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "$matchedCount identifié(s) • $unmatchedCount à associer",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (isSyncing) {
                CircularProgressIndicator(
                    modifier = Modifier
                        .padding(end = 8.dp)
                        .size(18.dp),
                    strokeWidth = 2.dp
                )
            }
            IconButton(
                onClick = onRefresh,
                modifier = Modifier.testTag("catalog_refresh_btn")
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Actualiser le catalogue")
            }
        }
    }
}

@Composable
private fun CatalogTrackRow(
    item: CatalogTrackEntity,
    matchedTrack: TrackEntity?,
    showThemeBadge: Boolean,
    onPlayMatched: () -> Unit,
    onOpenArtist: ((String) -> Unit)?,
    onAssignLocalFile: () -> Unit,
    onUnlink: () -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }
    val isMatched = matchedTrack != null
    val roleBadge = when (item.themeType) {
        AnimeThemeType.OPENING -> item.themeNumber?.let { "OP$it" } ?: "OP"
        AnimeThemeType.ENDING -> item.themeNumber?.let { "ED$it" } ?: "ED"
        AnimeThemeType.INSERT_SONG -> "Insert"
        AnimeThemeType.OST -> "OST"
        null -> if (showThemeBadge) "OST" else null
    }

    Surface(
        color = if (isMatched) {
            ConfidenceMint.copy(alpha = 0.10f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
        },
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .then(if (isMatched) Modifier.clickable(onClick = onPlayMatched) else Modifier)
            .testTag("catalog_row_${item.id}")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (!roleBadge.isNullOrBlank()) {
                Surface(
                    color = when (item.themeType) {
                        AnimeThemeType.OPENING -> StudioCyan.copy(alpha = 0.18f)
                        AnimeThemeType.ENDING -> VinylAmber.copy(alpha = 0.18f)
                        AnimeThemeType.INSERT_SONG -> ConfidenceMint.copy(alpha = 0.18f)
                        else -> OstCoral.copy(alpha = 0.18f)
                    },
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = roleBadge,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = when (item.themeType) {
                            AnimeThemeType.OPENING -> StudioCyan
                            AnimeThemeType.ENDING -> VinylAmber
                            AnimeThemeType.INSERT_SONG -> ConfidenceMint
                            else -> OstCoral
                        },
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                    )
                }
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (item.artistCredit.isNotBlank() || !item.episodeNote.isNullOrBlank()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (item.artistCredit.isNotBlank()) {
                            Text(
                                text = item.artistCredit,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (onOpenArtist != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                textDecoration = if (onOpenArtist != null) TextDecoration.Underline else null,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = if (onOpenArtist != null) {
                                    Modifier.clickable { onOpenArtist(item.artistCredit) }
                                } else {
                                    Modifier
                                }
                            )
                        }
                        item.episodeNote?.takeIf { it.isNotBlank() }?.let { note ->
                            Text(
                                text = note,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                if (matchedTrack != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Link,
                            contentDescription = null,
                            tint = ConfidenceMint,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = matchedTrack.fileName.ifBlank { matchedTrack.title },
                            style = MaterialTheme.typography.bodySmall,
                            color = ConfidenceMint,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text(
                                text = if (item.isManualMatch) "Manuel" else "Auto",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
            }

            if (isMatched) {
                Box {
                    IconButton(
                        onClick = { menuOpen = true },
                        modifier = Modifier.testTag("catalog_matched_menu_${item.id}")
                    ) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "Options de correspondance")
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text("Lire le fichier") },
                            leadingIcon = { Icon(Icons.Rounded.PlayArrow, null) },
                            onClick = {
                                menuOpen = false
                                onPlayMatched()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Changer le fichier local") },
                            leadingIcon = { Icon(Icons.Rounded.Link, null) },
                            onClick = {
                                menuOpen = false
                                onAssignLocalFile()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Dissocier", color = MaterialTheme.colorScheme.error) },
                            leadingIcon = { Icon(Icons.Rounded.LinkOff, null, tint = MaterialTheme.colorScheme.error) },
                            onClick = {
                                menuOpen = false
                                onUnlink()
                            }
                        )
                    }
                }
            } else {
                OutlinedButton(
                    onClick = onAssignLocalFile,
                    shape = RoundedCornerShape(999.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.testTag("catalog_link_btn_${item.id}")
                ) {
                    Icon(Icons.Rounded.Link, null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Associer")
                }
            }
        }
    }
}

@Composable
private fun PersonalPlaylistDetailView(
    playlist: PersonalPlaylistEntity,
    tracks: List<TrackEntity>,
    identificationFilter: IdentificationFilter,
    onSelectIdentificationFilter: (IdentificationFilter) -> Unit,
    onBack: () -> Unit,
    onPlayAll: () -> Unit,
    onPlayTracks: (List<TrackEntity>, Int) -> Unit,
    onEdit: () -> Unit,
    onDeletePlaylist: () -> Unit,
    onOpenAddTrack: () -> Unit,
    onMoveTrackUp: (Int) -> Unit,
    onMoveTrackDown: (Int) -> Unit,
    onEditTrackInfo: (TrackEntity) -> Unit,
    onRemoveTrack: (TrackEntity) -> Unit,
    onOpenArtist: ((String) -> Unit)? = null,
    onOpenWork: ((String, WorkCategory?) -> Unit)? = null,
    savedScrollPositions: Map<String, ScrollPositionState> = emptyMap(),
    onSaveScroll: (String, Int, Int) -> Unit = { _, _, _ -> }
) {
    var trackSearchQuery by rememberSaveable(playlist.id) { mutableStateOf("") }
    val filteredTracks = remember(tracks, trackSearchQuery, identificationFilter) {
        val q = trackSearchQuery.trim().lowercase()
        tracks.filter { t ->
            t.matchesIdentificationFilter(identificationFilter) && (
                q.isEmpty() ||
                    t.title.lowercase().contains(q) ||
                    t.artist.lowercase().contains(q) ||
                    t.fileName.lowercase().contains(q) ||
                    (t.animeTitle?.lowercase()?.contains(q) == true) ||
                    (t.ostWorkTitle?.lowercase()?.contains(q) == true)
                )
        }
    }
    val completeness = remember(playlist) { playlist.computeCompleteness() }
    val canReorder = trackSearchQuery.isBlank() && identificationFilter == IdentificationFilter.ALL
    val detailListState = rememberPersistedLazyListState(
        scrollKey = "personal_detail_${playlist.id}",
        savedPositions = savedScrollPositions,
        itemCount = filteredTracks.size + 3,
        onSaveScroll = onSaveScroll
    )

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 6.dp, end = 8.dp, top = 10.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("personal_detail_back_btn")
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Retour aux playlists")
            }
            Text(
                text = playlist.name,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onEdit, modifier = Modifier.testTag("personal_detail_edit_btn")) {
                Icon(Icons.Rounded.Edit, contentDescription = "Modifier")
            }
            IconButton(onClick = onDeletePlaylist, modifier = Modifier.testTag("personal_detail_delete_btn")) {
                Icon(Icons.Rounded.Delete, contentDescription = "Supprimer la playlist", tint = MaterialTheme.colorScheme.error)
            }
            if (tracks.isNotEmpty()) {
                IconButton(onClick = onPlayAll, modifier = Modifier.testTag("personal_detail_play_all_btn")) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = "Tout lire", tint = MaterialTheme.colorScheme.primary)
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f), thickness = 0.5.dp)

        LazyColumn(
            state = detailListState,
            contentPadding = PaddingValues(16.dp, 14.dp, 16.dp, 104.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    shape = RoundedCornerShape(22.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ProfileCoverArt(
                                localPath = playlist.imageLocalPath,
                                remoteUrl = playlist.imageRemoteUrl,
                                fallbackIcon = Icons.Rounded.Album,
                                contentDescription = playlist.name,
                                size = 96.dp,
                                cornerRadius = 20.dp
                            )
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = playlist.name,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = StudioCyan
                                )
                                Text(
                                    text = "${tracks.size} morceau(x)",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        ProfileCompletenessGauge(
                            completeness = completeness,
                            isSearching = false
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = onOpenAddTrack,
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("personal_add_track_btn")
                            ) {
                                Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Ajouter un son")
                            }
                            OutlinedButton(
                                onClick = onEdit,
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier.testTag("personal_edit_info_btn")
                            ) {
                                Icon(Icons.Rounded.Edit, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Modifier")
                            }
                        }
                    }
                }
            }

            if (tracks.isNotEmpty()) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(40.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Box(modifier = Modifier.weight(1f)) {
                                if (trackSearchQuery.isEmpty()) {
                                    Text(
                                        text = "Rechercher dans ${playlist.name}…",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                BasicTextField(
                                    value = trackSearchQuery,
                                    onValueChange = { trackSearchQuery = it },
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("personal_detail_track_search")
                                )
                            }
                            if (trackSearchQuery.isNotEmpty()) {
                                IconButton(onClick = { trackSearchQuery = "" }, modifier = Modifier.size(28.dp)) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Effacer", modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
                item {
                    IdentificationFilterBar(
                        selectedFilter = identificationFilter,
                        onSelectFilter = onSelectIdentificationFilter,
                        testTagPrefix = "personal_detail_id_filter"
                    )
                }
            }

            if (tracks.isEmpty()) {
                item {
                    Text(
                        text = "Aucun morceau dans cette playlist. Appuyez sur « Ajouter un son » pour composer votre playlist.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)
                    )
                }
            } else {
                items(filteredTracks.size, key = { idx -> "pers_${filteredTracks[idx].id}" }) { idx ->
                    val track = filteredTracks[idx]
                    val workName = track.animeTitle?.takeIf { it.isNotBlank() } ?: track.ostWorkTitle?.takeIf { it.isNotBlank() }
                    val workCategory = when {
                        !track.animeTitle.isNullOrBlank() -> WorkCategory.ANIME
                        !track.ostWorkTitle.isNullOrBlank() -> when {
                            track.ostWorkType?.contains("série", ignoreCase = true) == true ||
                                track.ostWorkType?.contains("serie", ignoreCase = true) == true -> WorkCategory.SERIES
                            track.ostWorkType?.contains("anim", ignoreCase = true) == true -> WorkCategory.ANIME
                            else -> WorkCategory.FILM
                        }
                        else -> null
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.78f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onPlayTracks(filteredTracks, idx) }
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${idx + 1}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.width(30.dp)
                            )
                            TrackCoverArt(track = track, size = 40.dp, cornerRadius = 8.dp)
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(track.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    val artistText = track.artist.ifBlank { "Artiste inconnu" }
                                    val artistClickable = track.artist.isNotBlank() && onOpenArtist != null
                                    Text(
                                        text = artistText,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (artistClickable) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        textDecoration = if (artistClickable) TextDecoration.Underline else null,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = if (artistClickable) {
                                            Modifier.clickable { onOpenArtist?.invoke(track.artist) }
                                        } else {
                                            Modifier
                                        }
                                    )
                                    if (!workName.isNullOrBlank()) {
                                        Text(
                                            text = " • ",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = workName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = if (onOpenWork != null) StudioCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                                            textDecoration = if (onOpenWork != null) TextDecoration.Underline else null,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = if (onOpenWork != null) {
                                                Modifier.clickable { onOpenWork.invoke(workName, workCategory) }
                                            } else {
                                                Modifier
                                            }
                                        )
                                    }
                                }
                            }
                            Box {
                                var menuOpen by remember { mutableStateOf(false) }
                                IconButton(
                                    onClick = { menuOpen = true },
                                    modifier = Modifier.testTag("personal_track_menu_${track.id}")
                                ) {
                                    Icon(Icons.Rounded.MoreVert, contentDescription = "Options")
                                }
                                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                    DropdownMenuItem(
                                        text = { Text("Modifier les infos") },
                                        leadingIcon = { Icon(Icons.Rounded.Edit, null) },
                                        onClick = {
                                            menuOpen = false
                                            onEditTrackInfo(track)
                                        },
                                        modifier = Modifier.testTag("personal_track_edit_${track.id}")
                                    )
                                    if (canReorder && idx > 0) {
                                        DropdownMenuItem(
                                            text = { Text("Monter") },
                                            leadingIcon = { Icon(Icons.Rounded.ArrowUpward, null) },
                                            onClick = {
                                                menuOpen = false
                                                onMoveTrackUp(idx)
                                            }
                                        )
                                    }
                                    if (canReorder && idx < filteredTracks.lastIndex) {
                                        DropdownMenuItem(
                                            text = { Text("Descendre") },
                                            leadingIcon = { Icon(Icons.Rounded.ArrowDownward, null) },
                                            onClick = {
                                                menuOpen = false
                                                onMoveTrackDown(idx)
                                            }
                                        )
                                    }
                                    DropdownMenuItem(
                                        text = { Text("Retirer de la playlist", color = MaterialTheme.colorScheme.error) },
                                        leadingIcon = { Icon(Icons.Rounded.Close, null, tint = MaterialTheme.colorScheme.error) },
                                        onClick = {
                                            menuOpen = false
                                            onRemoveTrack(track)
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

@Composable
private fun WorkTrackRowWithActions(
    prefix: String,
    track: TrackEntity,
    allowRoleEdit: Boolean,
    onPlay: () -> Unit,
    onOpenArtist: ((String) -> Unit)? = null,
    onEditRole: () -> Unit,
    onEditInfo: () -> Unit,
    onRemove: () -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }

    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.78f),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onPlay)
    ) {
        Row(
            modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = prefix,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.width(42.dp)
            )
            TrackCoverArt(track = track, size = 40.dp, cornerRadius = 8.dp)
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(track.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val artistLabel = track.artist.ifBlank { "Artiste inconnu" }
                val clickableArtist = track.artist.isNotBlank() && onOpenArtist != null
                Text(
                    text = artistLabel,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (clickableArtist) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    textDecoration = if (clickableArtist) TextDecoration.Underline else null,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = if (clickableArtist) {
                        Modifier.clickable { onOpenArtist?.invoke(track.artist) }
                    } else {
                        Modifier
                    }
                )
            }
            Text(
                text = formatDurationMs(track.durationMs),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Box {
                IconButton(
                    onClick = { menuOpen = true },
                    modifier = Modifier.testTag("work_track_menu_${track.id}")
                ) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "Options")
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text("Modifier les infos") },
                        leadingIcon = { Icon(Icons.Rounded.Edit, null) },
                        onClick = {
                            menuOpen = false
                            onEditInfo()
                        },
                        modifier = Modifier.testTag("work_track_edit_${track.id}")
                    )
                    if (allowRoleEdit) {
                        DropdownMenuItem(
                            text = { Text("Modifier OP / ED / OST & N°") },
                            onClick = {
                                menuOpen = false
                                onEditRole()
                            }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Retirer de cette fiche", color = MaterialTheme.colorScheme.error) },
                        onClick = {
                            menuOpen = false
                            onRemove()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun ArtistTrackRowWithActions(
    prefix: String,
    track: TrackEntity,
    onPlay: () -> Unit,
    onOpenWork: ((String, WorkCategory?) -> Unit)? = null,
    onEditInfo: () -> Unit,
    onRemove: () -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }

    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.78f),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onPlay)
    ) {
        Row(
            modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = prefix,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.width(30.dp)
            )
            TrackCoverArt(track = track, size = 40.dp, cornerRadius = 8.dp)
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(track.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val workName = track.animeTitle?.takeIf { it.isNotBlank() } ?: track.ostWorkTitle?.takeIf { it.isNotBlank() }
                val workCategory = when {
                    !track.animeTitle.isNullOrBlank() -> WorkCategory.ANIME
                    !track.ostWorkTitle.isNullOrBlank() -> when {
                        track.ostWorkType?.contains("série", ignoreCase = true) == true ||
                            track.ostWorkType?.contains("serie", ignoreCase = true) == true -> WorkCategory.SERIES
                        track.ostWorkType?.contains("anim", ignoreCase = true) == true -> WorkCategory.ANIME
                        else -> WorkCategory.FILM
                    }
                    else -> null
                }
                if (!workName.isNullOrBlank()) {
                    Text(
                        text = workName,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (onOpenWork != null) StudioCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                        textDecoration = if (onOpenWork != null) TextDecoration.Underline else null,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = if (onOpenWork != null) {
                            Modifier.clickable { onOpenWork.invoke(workName, workCategory) }
                        } else {
                            Modifier
                        }
                    )
                } else {
                    Text(
                        text = track.fileName.ifBlank { track.artist.ifBlank { "Morceau local" } },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Text(
                text = formatDurationMs(track.durationMs),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Box {
                IconButton(
                    onClick = { menuOpen = true },
                    modifier = Modifier.testTag("artist_track_menu_${track.id}")
                ) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "Options")
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text("Modifier les infos") },
                        leadingIcon = { Icon(Icons.Rounded.Edit, null) },
                        onClick = {
                            menuOpen = false
                            onEditInfo()
                        },
                        modifier = Modifier.testTag("artist_track_edit_${track.id}")
                    )
                    DropdownMenuItem(
                        text = { Text("Retirer de cet artiste", color = MaterialTheme.colorScheme.error) },
                        onClick = {
                            menuOpen = false
                            onRemove()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyPlaylistMessage(text: String) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private fun smartPlaylistIcon(type: SmartPlaylistType): ImageVector = when (type) {
    SmartPlaylistType.MOST_PLAYED -> Icons.AutoMirrored.Rounded.TrendingUp
    SmartPlaylistType.RECENTLY_PLAYED -> Icons.Rounded.History
    SmartPlaylistType.RECENTLY_ADDED -> Icons.Rounded.FiberNew
    SmartPlaylistType.NEVER_PLAYED -> Icons.Rounded.Explore
    SmartPlaylistType.INCOMPLETE -> Icons.Rounded.AutoAwesome
}

@Composable
private fun SmartPlaylistsHeaderRow(
    smartPlaylists: List<SmartPlaylistGroup>,
    onSelectSmartPlaylist: (SmartPlaylistGroup) -> Unit,
    onOpenStatistics: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Playlists intelligentes",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
            OutlinedButton(
                onClick = onOpenStatistics,
                shape = RoundedCornerShape(999.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                modifier = Modifier.testTag("open_statistics_btn")
            ) {
                Icon(Icons.Rounded.BarChart, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Statistiques")
            }
        }
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(smartPlaylists.size, key = { idx -> smartPlaylists[idx].type.name }) { idx ->
                val group = smartPlaylists[idx]
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
                    ),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .width(172.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .clickable { onSelectSmartPlaylist(group) }
                        .testTag("smart_playlist_card_${group.type.name.lowercase()}")
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = smartPlaylistIcon(group.type),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "${group.tracks.size} titres",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Text(
                            text = group.type.titleFr,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = group.type.subtitleFr,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
        HorizontalDivider(
            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
            modifier = Modifier.padding(top = 4.dp)
        )
    }
}

@Composable
private fun SmartPlaylistDetailView(
    group: SmartPlaylistGroup,
    favoriteTrackIds: Set<Long>,
    onBack: () -> Unit,
    onPlayTracks: (List<TrackEntity>, Int) -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onEditTrackInfo: (TrackEntity) -> Unit,
    onOpenArtist: ((String) -> Unit)? = null,
    savedScrollPositions: Map<String, ScrollPositionState> = emptyMap(),
    onSaveScroll: (String, Int, Int) -> Unit = { _, _, _ -> }
) {
    val detailListState = rememberPersistedLazyListState(
        scrollKey = "smart_detail_${group.type.name.lowercase()}",
        savedPositions = savedScrollPositions,
        itemCount = group.tracks.size + 1,
        onSaveScroll = onSaveScroll
    )

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("smart_detail_back_btn")
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Retour aux playlists")
            }
            Text(
                text = group.type.titleFr,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (group.tracks.isNotEmpty()) {
                Button(
                    onClick = { onPlayTracks(group.tracks, 0) },
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.testTag("smart_detail_play_all_btn")
                ) {
                    Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Tout lire")
                }
            }
        }

        LazyColumn(
            state = detailListState,
            contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 104.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = smartPlaylistIcon(group.type),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(32.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(group.type.titleFr, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text(
                                "${group.type.subtitleFr} • ${group.tracks.size} morceau(x)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (group.tracks.isEmpty()) {
                item {
                    Text(
                        text = "Aucun morceau dans cette playlist dynamique pour le moment.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(8.dp)
                    )
                }
            } else {
                items(group.tracks.size, key = { idx -> "smart_${group.type.name}_${group.tracks[idx].id}" }) { idx ->
                    val track = group.tracks[idx]
                    val isFav = track.id in favoriteTrackIds
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.78f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onPlayTracks(group.tracks, idx) }
                            .testTag("smart_track_row_${track.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${idx + 1}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.width(28.dp)
                            )
                            TrackCoverArt(track = track, size = 40.dp, cornerRadius = 8.dp)
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(track.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    val artistText = track.artist.ifBlank { "Artiste inconnu" }
                                    val artistClickable = track.artist.isNotBlank() && onOpenArtist != null
                                    Text(
                                        text = artistText,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (artistClickable) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        textDecoration = if (artistClickable) TextDecoration.Underline else null,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = if (artistClickable) {
                                            Modifier.clickable { onOpenArtist?.invoke(track.artist) }
                                        } else {
                                            Modifier
                                        }
                                    )
                                    if (track.playCount > 0) {
                                        Text(
                                            text = " • ${track.playCount} écoute(s)",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                            IconButton(
                                onClick = { onToggleFavorite(track.id) },
                                modifier = Modifier.testTag("smart_track_fav_${track.id}")
                            ) {
                                Icon(
                                    imageVector = if (isFav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                    contentDescription = if (isFav) "Retirer des favoris" else "Ajouter aux favoris",
                                    tint = if (isFav) OstCoral else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = { onEditTrackInfo(track) },
                                modifier = Modifier.testTag("smart_track_edit_${track.id}")
                            ) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Modifier les infos")
                            }
                        }
                    }
                }
            }
        }
    }
}

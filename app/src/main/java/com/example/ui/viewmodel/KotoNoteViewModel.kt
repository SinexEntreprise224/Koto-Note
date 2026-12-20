package com.example.ui.viewmodel

import android.app.Application
import android.app.PendingIntent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.KotoNoteApp
import com.example.data.library.FileDeleteOutcome
import com.example.data.local.AnalysisLogEntity
import com.example.data.local.CatalogTrackEntity
import com.example.data.local.DismissedDuplicatePairEntity
import com.example.data.local.ExcludedTrackEntity
import com.example.data.local.FolderRuleEntity
import com.example.data.local.PersonalPlaylistEntity
import com.example.data.local.QueueItemWithTrack
import com.example.data.local.TrackEntity
import com.example.data.local.computeCompleteness
import com.example.data.lyrics.LrcExporter
import com.example.data.preferences.PersistedUiState
import com.example.domain.model.AnimePlaylistGroup
import com.example.domain.model.AnimeThemeType
import com.example.domain.model.AnimeTrackDraft
import com.example.domain.model.ArtistPlaylistGroup
import com.example.domain.model.CatalogOwnerType
import com.example.domain.model.FolderGroup
import com.example.domain.model.FolderRuleType
import com.example.domain.model.IdentificationField
import com.example.domain.model.IdentificationFilter
import com.example.domain.model.ListeningStatsSummary
import com.example.domain.model.LyricsAppearanceConfig
import com.example.domain.model.LyricsFormat
import com.example.domain.model.MaintenanceStatusSnapshot
import com.example.domain.search.SearchFold
import com.example.domain.search.SearchIndex
import com.example.domain.search.SearchIndexCache
import com.example.domain.model.ProbableEntityDuplicate
import com.example.domain.model.RecognitionMode
import com.example.domain.model.SleepScheduleConfig
import com.example.domain.model.SmartPlaylistGroup
import com.example.domain.model.SortOption
import com.example.domain.model.WorkCategory
import com.example.player.PlaybackProgressState
import com.example.player.PlaybackUiState
import com.example.ui.components.folderDisplayName
import com.example.ui.components.formatDisplayFolderPath
import com.example.ui.components.matchesIdentificationFilter
import com.example.ui.components.sortTracksByOption
import com.example.widget.KotoNotePlayerWidget
import com.example.widget.WidgetSyncManager
import com.example.worker.SleepScanScheduler
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

private const val SEARCH_DEBOUNCE_MS = 120L

data class PendingLyricsExport(
    val track: TrackEntity,
    val format: LyricsFormat
)

data class GlobalSearchResults(
    val tracks: List<TrackEntity> = emptyList(),
    val catalogItems: List<CatalogTrackEntity> = emptyList(),
    val artists: List<ArtistPlaylistGroup> = emptyList(),
    val works: List<AnimePlaylistGroup> = emptyList()
) {
    val isEmpty: Boolean
        get() = tracks.isEmpty() && catalogItems.isEmpty() && artists.isEmpty() && works.isEmpty()
}

class KotoNoteViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as KotoNoteApp
    private val repo = app.repository
    private val prefsStore = app.appPreferencesDataStore
    val playerController = app.playerController

    val playbackState: StateFlow<PlaybackUiState> = playerController.uiState

    val playbackProgressState: StateFlow<PlaybackProgressState> = playerController.progressState

    /** La vraie liste « à suivre » du lecteur (et non la file d'attente enregistrée). */
    val upNext: StateFlow<List<com.example.player.UpNextEntry>> = playerController.upNext

    val persistedUiState: StateFlow<PersistedUiState> = prefsStore.uiSettingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, PersistedUiState())

    val allTracks: StateFlow<List<TrackEntity>> = repo.activeTracksFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val reviewCount: StateFlow<Int> = allTracks
        .map { list -> list.count { !it.computeCompleteness().isComplete } }
        .distinctUntilChanged()
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val recentTracks: StateFlow<List<TrackEntity>> = repo.recentTracksFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val catalogTracks: StateFlow<List<CatalogTrackEntity>> = repo.catalogTracksFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val allWorkPlaylists: StateFlow<List<AnimePlaylistGroup>> = repo.dynamicWorkPlaylistsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val animePlaylists: StateFlow<List<AnimePlaylistGroup>> = allWorkPlaylists
        .map { list -> list.filter { it.workCategory == WorkCategory.ANIME } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val seriesPlaylists: StateFlow<List<AnimePlaylistGroup>> = allWorkPlaylists
        .map { list -> list.filter { it.workCategory == WorkCategory.SERIES } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val filmPlaylists: StateFlow<List<AnimePlaylistGroup>> = allWorkPlaylists
        .map { list -> list.filter { it.workCategory == WorkCategory.FILM } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Eagerly : calculé hors thread principal dès le lancement, pour que les artistes soient déjà prêts à l'ouverture
    // de l'onglet au lieu de se construire seulement quand l'écran apparaît.
    val artistPlaylists: StateFlow<List<ArtistPlaylistGroup>> = repo.dynamicArtistPlaylistsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val personalPlaylists: StateFlow<List<PersonalPlaylistEntity>> = repo.personalPlaylistsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val personalPlaylistTrackCounts: StateFlow<Map<Long, Int>> = repo.personalPlaylistTrackCountsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    val smartPlaylists: StateFlow<List<SmartPlaylistGroup>> = repo.smartPlaylistsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val listeningStats: StateFlow<ListeningStatsSummary> = repo.listeningStatsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ListeningStatsSummary())

    val excludedTracks: StateFlow<List<ExcludedTrackEntity>> = repo.excludedTracksFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val dismissedDuplicatePairs: StateFlow<List<DismissedDuplicatePairEntity>> = repo.dismissedDuplicatePairsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _manualProbableDuplicates = MutableStateFlow<List<ProbableEntityDuplicate>?>(null)

    val allProbableEntityDuplicates: StateFlow<List<ProbableEntityDuplicate>> = combine(
        app.maintenanceCoordinator.observeCachedProbableDuplicates(),
        _manualProbableDuplicates,
        dismissedDuplicatePairs
    ) { cached, manual, dismissed ->
        val dismissedKeys = dismissed.map { it.pairKey }.toSet()
        (manual ?: cached)
            .filter { it.pairKey !in dismissedKeys }
            .distinctBy { it.pairKey }
            .sortedByDescending { it.similarityPercent }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val probableArtistDuplicates: StateFlow<List<ProbableEntityDuplicate>> = allProbableEntityDuplicates
        .map { list -> list.filter { it.entityKind == "ARTIST" } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val probableWorkDuplicates: StateFlow<List<ProbableEntityDuplicate>> = allProbableEntityDuplicates
        .map { list -> list.filter { it.entityKind != "ARTIST" } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val favoriteTrackIds: StateFlow<Set<Long>> = repo.observeFavoriteTrackIds()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    val queueItems: StateFlow<List<QueueItemWithTrack>> = repo.queueFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val queueSize: StateFlow<Int> = queueItems
        .map { it.size }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val folderRules: StateFlow<List<FolderRuleEntity>> = repo.folderRulesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val analysisLogs: StateFlow<List<AnalysisLogEntity>> = repo.analysisLogsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val sleepConfig: StateFlow<SleepScheduleConfig> = repo.sleepDataStore.configFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SleepScheduleConfig())

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _globalSearchQuery = MutableStateFlow("")
    val globalSearchQuery: StateFlow<String> = _globalSearchQuery.asStateFlow()

    private val _selectedModeFilter = MutableStateFlow<RecognitionMode?>(null)
    val selectedModeFilter: StateFlow<RecognitionMode?> = _selectedModeFilter.asStateFlow()

    /** Requête anti-rebond : la saisie reste instantanée, le filtrage attend 120 ms d'accalmie. */
    @OptIn(FlowPreview::class)
    private val debouncedSearchQuery = _searchQuery
        .debounce { if (it.isBlank()) 0L else SEARCH_DEBOUNCE_MS }
        .map { it.trim() }
        .distinctUntilChanged()

    private val librarySearchIndexCache = SearchIndexCache<TrackEntity>()

    val filteredTracks: StateFlow<List<TrackEntity>> = combine(
        allTracks,
        debouncedSearchQuery,
        _selectedModeFilter
    ) { tracks, query, mode ->
        val byQuery = if (query.isEmpty()) {
            tracks
        } else {
            librarySearchIndexCache.get(tracks, ::buildTrackSearchIndex).filterKeepOrder(query)
        }
        if (mode == null) byQuery else byQuery.filter { it.recognitionMode == mode }
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val libraryTrackSortFlow = persistedUiState
        .map { it.trackSortOption }
        .distinctUntilChanged()
    private val libraryFolderSortFlow = persistedUiState
        .map { it.folderSortOption }
        .distinctUntilChanged()
    private val libraryTrackIdFilterFlow = persistedUiState
        .map { it.trackIdentificationFilter }
        .distinctUntilChanged()

    val librarySortedTracks: StateFlow<List<TrackEntity>> = combine(
        filteredTracks,
        libraryTrackSortFlow,
        libraryTrackIdFilterFlow
    ) { tracks, sortOption, idFilter ->
        val filtered = if (idFilter == IdentificationFilter.ALL) {
            tracks
        } else {
            tracks.filter { it.matchesIdentificationFilter(idFilter) }
        }
        sortTracksByOption(filtered, sortOption)
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val libraryFolderGroups: StateFlow<List<FolderGroup>> = combine(
        allTracks,
        debouncedSearchQuery,
        libraryFolderSortFlow,
        libraryTrackSortFlow,
        libraryTrackIdFilterFlow
    ) { tracks, query, folderSort, trackSort, idFilter ->
        val q = SearchFold.fold(query)
        val grouped = tracks
            .groupBy { it.folderPath }
            .mapNotNull { (rawPath, list) ->
                val filteredList = if (idFilter == IdentificationFilter.ALL) {
                    list
                } else {
                    list.filter { it.matchesIdentificationFilter(idFilter) }
                }
                if (idFilter != IdentificationFilter.ALL && filteredList.isEmpty()) {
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
                        tracks = sortTracksByOption(filteredList, trackSort),
                        sampleTrack = sample
                    )
                }
            }
            .filter { g ->
                q.isEmpty() || SearchFold.fold(g.name).contains(q) || SearchFold.fold(g.displayPath).contains(q)
            }
        when (folderSort) {
            SortOption.A_TO_Z -> grouped.sortedBy { it.name.lowercase() }
            SortOption.Z_TO_A -> grouped.sortedByDescending { it.name.lowercase() }
            SortOption.RECENT_FIRST -> grouped.sortedWith(
                compareByDescending<FolderGroup> { it.latestTimestampSec }
                    .thenBy { it.name.lowercase() }
            )
        }
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @OptIn(FlowPreview::class)
    private val debouncedGlobalQuery = _globalSearchQuery
        .debounce { if (it.isBlank()) 0L else SEARCH_DEBOUNCE_MS }
        .map { it.trim() }
        .distinctUntilChanged()

    private val globalTrackIndexCache = SearchIndexCache<TrackEntity>()
    private val globalCatalogIndexCache = SearchIndexCache<CatalogTrackEntity>()
    private val globalArtistIndexCache = SearchIndexCache<ArtistPlaylistGroup>()
    private val globalWorkIndexCache = SearchIndexCache<AnimePlaylistGroup>()

    val globalSearchResults: StateFlow<GlobalSearchResults> = combine(
        debouncedGlobalQuery,
        allTracks,
        catalogTracks,
        artistPlaylists,
        allWorkPlaylists
    ) { query, tracks, catalogs, artists, works ->
        if (query.isBlank()) {
            GlobalSearchResults()
        } else {
            GlobalSearchResults(
                tracks = globalTrackIndexCache.get(tracks, ::buildTrackSearchIndex)
                    .search(query, limit = 40).map { it.item },
                catalogItems = globalCatalogIndexCache.get(catalogs, ::buildCatalogSearchIndex)
                    .search(query, limit = 40).map { it.item },
                artists = globalArtistIndexCache.get(artists, ::buildArtistSearchIndex)
                    .search(query, limit = 25).map { it.item },
                works = globalWorkIndexCache.get(works, ::buildWorkSearchIndex)
                    .search(query, limit = 25).map { it.item }
            )
        }
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), GlobalSearchResults())

    private val _selectedWorkDetailKey = MutableStateFlow<Pair<WorkCategory, String>?>(null)
    val selectedWorkDetailKey: StateFlow<Pair<WorkCategory, String>?> = _selectedWorkDetailKey.asStateFlow()

    private val _selectedArtistDetailKey = MutableStateFlow<String?>(null)
    val selectedArtistDetailKey: StateFlow<String?> = _selectedArtistDetailKey.asStateFlow()

    private val _navigateToLibrarySignal = MutableStateFlow(0)
    val navigateToLibrarySignal: StateFlow<Int> = _navigateToLibrarySignal.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _isExportingBackup = MutableStateFlow(false)
    val isExportingBackup: StateFlow<Boolean> = _isExportingBackup.asStateFlow()

    private val _isImportingBackup = MutableStateFlow(false)
    val isImportingBackup: StateFlow<Boolean> = _isImportingBackup.asStateFlow()

    private val _identifyingTrackIds = MutableStateFlow<Set<Long>>(emptySet())
    val identifyingTrackIds: StateFlow<Set<Long>> = _identifyingTrackIds.asStateFlow()

    val maintenanceStatus: StateFlow<MaintenanceStatusSnapshot> = app.maintenanceCoordinator.status

    private val _isAnalyzingDuplicates = MutableStateFlow(false)
    val isAnalyzingDuplicates: StateFlow<Boolean> = _isAnalyzingDuplicates.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _autoResearchActive = MutableStateFlow(false)
    val autoResearchActive: StateFlow<Boolean> = _autoResearchActive.asStateFlow()

    private val _profileResearchActive = MutableStateFlow(false)
    val profileResearchActive: StateFlow<Boolean> = _profileResearchActive.asStateFlow()

    private val _searchingProfileKeys = MutableStateFlow<Set<String>>(emptySet())
    val searchingProfileKeys: StateFlow<Set<String>> = _searchingProfileKeys.asStateFlow()

    private val _syncingCatalogKeys = MutableStateFlow<Set<String>>(emptySet())
    val syncingCatalogKeys: StateFlow<Set<String>> = _syncingCatalogKeys.asStateFlow()

    private val _pendingDeleteConsent = MutableStateFlow<Pair<PendingIntent, List<TrackEntity>>?>(null)
    val pendingDeleteConsent: StateFlow<Pair<PendingIntent, List<TrackEntity>>?> = _pendingDeleteConsent.asStateFlow()

    private val _pendingLyricsExport = MutableStateFlow<PendingLyricsExport?>(null)
    val pendingLyricsExport: StateFlow<PendingLyricsExport?> = _pendingLyricsExport.asStateFlow()

    private val _pendingLyricsImportTrack = MutableStateFlow<TrackEntity?>(null)
    val pendingLyricsImportTrack: StateFlow<TrackEntity?> = _pendingLyricsImportTrack.asStateFlow()

    private var autoResearchJob: Job? = null
    private var profileResearchJob: Job? = null

    /**
     * Les traqueurs locaux (nettoyage des titres, anime-artiste, cohérence) réécrivent la base : tant qu'ils tournent,
     * chaque écriture relance le calcul des listes. On les repousse en arrière-plan, une fois les artistes affichés.
     */
    private suspend fun awaitUiSettled() {
        withTimeoutOrNull(6_000) { artistPlaylists.first { it.isNotEmpty() } }
        delay(1_500)
    }

    init {
        playerController.connect()
        viewModelScope.launch {
            val savedUi = prefsStore.getCurrent()
            val tracks = repo.activeTracksFlow.first { it.isNotEmpty() }
            playerController.restorePersistedPlaybackState(
                tracks = tracks,
                shuffleEnabled = savedUi.playback.shuffleEnabled,
                repeatMode = savedUi.playback.repeatMode,
                playbackSpeed = savedUi.playback.playbackSpeed,
                lastTrackId = savedUi.playback.lastTrackId,
                lastPositionMs = savedUi.playback.lastPositionMs
            )
        }
        // Le lecteur suit la base : une identification ou une édition met à jour la page de lecture sans changer de morceau.
        viewModelScope.launch {
            repo.activeTracksFlow.collect { playerController.syncFromLibrary(it) }
        }
        // Lightweight structural profile sync ONLY when entity metadata changes (never on playback ticks!)
        viewModelScope.launch {
            repo.activeTracksFlow
                .map { tracks ->
                    tracks.map { t ->
                        "${t.id}|${t.artist}|${t.animeTitle}|${t.ostWorkTitle}|${t.recognitionMode.name}|${t.confidenceStatus.name}"
                    }
                }
                .distinctUntilChanged()
                .collect {
                    runCatching { repo.syncMissingProfilesFromTracks() }
                }
        }
        viewModelScope.launch {
            // Nettoyage unique des titres/artistes pour la recherche (versionné : relancer en changeant la clé)
            val prefs = app.getSharedPreferences("kotonote_oneshots", android.content.Context.MODE_PRIVATE)
            if (!prefs.getBoolean("title_cleanup_v4", false)) {
                awaitUiSettled()
                val ok = runCatching { repo.runAllLocalTrackersSilently(includeConsistency = true) }
                    .onFailure { android.util.Log.e("KotoOneShot", "title_cleanup_v4 a échoué", it) }
                    .isSuccess
                if (ok) prefs.edit().putBoolean("title_cleanup_v4", true).apply()
            }
        }
        viewModelScope.launch {
            if (repo.sleepDataStore.recordAppLaunchAndShouldRunLocalTrackers()) {
                awaitUiSettled()
                runCatching { repo.runAllLocalTrackersSilently(includeConsistency = true) }
            }
        }
        viewModelScope.launch {
            repo.animeProfilesFlow
                .map { works -> works.map { "${it.normalizedKey}|${it.displayName}" } }
                .distinctUntilChanged()
                .drop(1)
                .collect {
                    runCatching { repo.runSilentAnimeAsArtistCleanup() }
                }
        }
        viewModelScope.launch {
            runCatching { app.maintenanceCoordinator.refreshStatusSnapshot() }
        }
    }

    private fun buildTrackSearchIndex(tracks: List<TrackEntity>): SearchIndex<TrackEntity> =
        SearchIndex.build(tracks) { t ->
            listOf(
                t.title to 100,
                t.artist to 95,
                t.animeTitle to 95,
                t.ostWorkTitle to 95,
                t.fileName.substringBeforeLast('.') to 90,
                themeTag(t.animeThemeType, t.animeThemeNumber) to 70
            )
        }

    private fun themeTag(type: AnimeThemeType?, number: Int?): String? {
        if (type == null && number == null) return null
        return buildString {
            type?.let { append(it.labelFr).append(' ') }
            number?.let { append("OP$it ED$it $it") }
        }
    }

    private fun buildCatalogSearchIndex(items: List<CatalogTrackEntity>): SearchIndex<CatalogTrackEntity> =
        SearchIndex.build(items) { item ->
            val typeTag = when (item.themeType) {
                AnimeThemeType.OPENING -> "opening op ${item.themeNumber ?: ""}"
                AnimeThemeType.ENDING -> "ending ed ${item.themeNumber ?: ""}"
                AnimeThemeType.INSERT_SONG -> "insert song ost"
                AnimeThemeType.OST -> "ost bande originale"
                null -> if (item.ownerType != CatalogOwnerType.ARTIST) "ost" else ""
            }
            listOf(
                item.title to 100,
                item.ownerDisplayName to 95,
                item.artistCredit to 95,
                item.episodeNote to 80,
                typeTag to 70
            )
        }

    private fun buildArtistSearchIndex(groups: List<ArtistPlaylistGroup>): SearchIndex<ArtistPlaylistGroup> =
        SearchIndex.build(groups) { g ->
            buildList {
                add(g.artistName to 100)
                g.catalogTracks.forEach { add(it.title to 85) }
                g.tracks.forEach { add(it.title to 85); add(it.fileName.substringBeforeLast('.') to 80) }
            }
        }

    private fun buildWorkSearchIndex(groups: List<AnimePlaylistGroup>): SearchIndex<AnimePlaylistGroup> =
        SearchIndex.build(groups) { g ->
            buildList {
                add(g.animeTitle to 100)
                add(g.workCategory.singularFr to 70)
                g.catalogTracks.forEach { add(it.title to 85) }
                g.allTracks.forEach { add(it.title to 85); add(it.fileName.substringBeforeLast('.') to 80) }
            }
        }

    // Persistent UI & scroll preferences
    fun setLibraryActiveTab(tab: Int) {
        viewModelScope.launch { prefsStore.updateLibraryTab(tab) }
    }

    fun setPlaylistsActiveTab(tab: Int) {
        viewModelScope.launch { prefsStore.updatePlaylistsTab(tab) }
    }

    fun setPlayerSelectedTab(tab: Int) {
        viewModelScope.launch { prefsStore.updatePlayerTab(tab) }
    }

    fun setTrackSortOption(sort: SortOption) {
        viewModelScope.launch { prefsStore.updateTrackSort(sort) }
    }

    fun setFolderSortOption(sort: SortOption) {
        viewModelScope.launch { prefsStore.updateFolderSort(sort) }
    }

    fun setWorkSortOption(sort: SortOption) {
        viewModelScope.launch { prefsStore.updateWorkSort(sort) }
    }

    fun setArtistSortOption(sort: SortOption) {
        viewModelScope.launch { prefsStore.updateArtistSort(sort) }
    }

    fun setPersonalSortOption(sort: SortOption) {
        viewModelScope.launch { prefsStore.updatePersonalSort(sort) }
    }

    fun setTrackIdentificationFilter(filter: IdentificationFilter) {
        viewModelScope.launch { prefsStore.updateTrackIdentificationFilter(filter) }
    }

    fun setWorkIdentificationFilter(filter: IdentificationFilter) {
        viewModelScope.launch { prefsStore.updateWorkIdentificationFilter(filter) }
    }

    fun setIdScreenFilter(filterKey: String) {
        viewModelScope.launch { prefsStore.updateIdScreenFilter(filterKey) }
    }

    fun setWorkCategory(category: WorkCategory) {
        viewModelScope.launch { prefsStore.updateWorkCategory(category) }
    }

    private val scrollSaveJobs = ConcurrentHashMap<String, Job>()

    fun saveScrollPosition(key: String, index: Int, offset: Int) {
        scrollSaveJobs[key]?.cancel()
        scrollSaveJobs[key] = viewModelScope.launch {
            delay(400L)
            prefsStore.saveScrollPosition(key, index, offset)
        }
    }

    // Clickable entity cross-navigation (100% instant local navigation; catalog sync happens in nocturnal maintenance or explicit refresh button)
    fun openArtistPage(artistName: String) {
        val clean = artistName.trim()
        if (clean.isBlank()) return
        val key = clean.lowercase()
        viewModelScope.launch {
            prefsStore.updateLibraryTab(1)
            prefsStore.updatePlaylistsTab(1)
        }
        _selectedWorkDetailKey.value = null
        _selectedArtistDetailKey.value = key
        _navigateToLibrarySignal.update { it + 1 }
    }

    fun openWorkPage(workName: String, category: WorkCategory) {
        val clean = workName.trim()
        if (clean.isBlank()) return
        val key = clean.lowercase()
        val playlistsTab = when (category) {
            WorkCategory.ANIME -> 0
            WorkCategory.SERIES -> 2
            WorkCategory.FILM -> 3
        }
        viewModelScope.launch {
            prefsStore.updateLibraryTab(1)
            prefsStore.updatePlaylistsTab(playlistsTab)
            prefsStore.updateWorkCategory(category)
        }
        _selectedArtistDetailKey.value = null
        _selectedWorkDetailKey.value = category to key
        _navigateToLibrarySignal.update { it + 1 }
    }

    fun openWorkByName(workName: String) {
        val clean = workName.trim()
        if (clean.isBlank()) return
        val existing = allWorkPlaylists.value.firstOrNull {
            it.animeTitle.equals(clean, ignoreCase = true)
        }
        openWorkPage(existing?.animeTitle ?: clean, existing?.workCategory ?: WorkCategory.ANIME)
    }

    fun selectWorkDetailInPlaylists(category: WorkCategory, workKey: String?) {
        _selectedWorkDetailKey.value = workKey?.let { category to it.lowercase() }
    }

    fun selectArtistDetailInPlaylists(artistKey: String?) {
        _selectedArtistDetailKey.value = artistKey?.lowercase()
    }

    fun clearEntityDetailTarget() {
        _selectedWorkDetailKey.value = null
        _selectedArtistDetailKey.value = null
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setGlobalSearchQuery(query: String) {
        _globalSearchQuery.value = query
    }

    fun setModeFilter(mode: RecognitionMode?) {
        _selectedModeFilter.value = mode
    }

    fun clearStatusBanner() {
        _statusBanner.value = null
    }

    fun scanLibraryIfEmptyOnly() {
        if (_isScanning.value) return
        viewModelScope.launch {
            val count = runCatching { repo.countActiveTracksOnce() }.getOrDefault(0)
            if (count == 0) {
                scanLibrary(enrich = false, silent = true)
            }
        }
    }

    fun scanLibrary(enrich: Boolean = false, silent: Boolean = true) {
        if (_isScanning.value) return
        viewModelScope.launch {
            if (!silent) _isScanning.value = true
            runCatching {
                repo.runFullLibraryScanAndEnrich(
                    triggerType = if (silent) "AUTO_BG" else "MANUEL",
                    enrichNewAndUnidentified = enrich
                )
                if (enrich) {
                    repo.rematchExistingCatalogsAgainstLibrary()
                }
            }
            if (!silent) _isScanning.value = false
        }
    }

    fun playTracksAndSyncQueue(tracks: List<TrackEntity>, startIndex: Int = 0) {
        if (tracks.isEmpty()) return
        viewModelScope.launch {
            repo.replaceQueue(tracks.map { it.id })
            playerController.playTracks(tracks, startIndex)
        }
    }

    fun playFromQueueIndex(index: Int) {
        val currentQueue = queueItems.value.map { it.track }
        if (currentQueue.isEmpty() || index !in currentQueue.indices) return
        playerController.playTracks(currentQueue, index)
    }

    fun togglePlayPreview(track: TrackEntity) {
        val current = playbackState.value.currentTrack
        if (current?.id == track.id) {
            playerController.togglePlayPause()
        } else {
            playerController.playTracks(listOf(track), 0)
        }
    }

    fun toggleFavoriteTrack(trackId: Long) {
        viewModelScope.launch {
            repo.toggleFavoriteTrack(trackId)
            runCatching { WidgetSyncManager.syncFromApp(app) }
        }
    }

    fun addToQueue(track: TrackEntity) {
        viewModelScope.launch {
            repo.addTrackToQueue(track.id)
        }
    }

    fun addMultipleToQueue(tracks: List<TrackEntity>) {
        if (tracks.isEmpty()) return
        viewModelScope.launch {
            repo.addTracksToQueue(tracks.map { it.id })
        }
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        val list = queueItems.value.map { it.queueItem }.toMutableList()
        if (fromIndex !in list.indices || toIndex !in list.indices) return
        val item = list.removeAt(fromIndex)
        list.add(toIndex, item)
        viewModelScope.launch {
            repo.reorderQueue(list)
        }
    }

    fun removeQueueItem(queueId: Long) {
        viewModelScope.launch { repo.removeQueueItem(queueId) }
    }

    fun clearQueue() {
        viewModelScope.launch { repo.clearQueue() }
    }

    fun refreshCatalogForOwner(
        ownerType: CatalogOwnerType,
        ownerDisplayName: String,
        onlyIfMissing: Boolean = false
    ) {
        val clean = ownerDisplayName.trim()
        if (clean.isBlank()) return
        val ownerKey = clean.lowercase()
        val syncKey = "${ownerType.name}:$ownerKey"
        if (syncKey in _syncingCatalogKeys.value) return
        if (onlyIfMissing && catalogTracks.value.any { it.ownerType == ownerType && it.ownerKey == ownerKey }) {
            return
        }
        viewModelScope.launch {
            if (ownerType == CatalogOwnerType.ARTIST && repo.isWorkBlockedAsArtist(clean)) {
                runCatching { repo.runSilentAnimeAsArtistCleanup() }
                return@launch
            }
            if (!repo.recognitionEngine.isNetworkAvailable()) return@launch
            _syncingCatalogKeys.update { it + syncKey }
            runCatching {
                repo.fetchAndMatchCatalogForOwner(ownerType, clean)
            }
            _syncingCatalogKeys.update { it - syncKey }
        }
    }

    fun linkLocalTrackToCatalogItem(catalogId: Long, trackId: Long) {
        viewModelScope.launch {
            runCatching {
                val updated = repo.linkLocalTrackToCatalogItem(catalogId, trackId)
                if (updated != null) {
                    playerController.updateActiveTrackMetadata(updated)
                }
            }
        }
    }

    fun unlinkCatalogItem(catalogId: Long) {
        viewModelScope.launch {
            runCatching { repo.unlinkCatalogItem(catalogId) }
        }
    }

    fun reIdentifyWorkProfile(workName: String, category: WorkCategory = WorkCategory.ANIME) {
        viewModelScope.launch {
            val key = "work:${workName.trim().lowercase()}"
            _searchingProfileKeys.value = _searchingProfileKeys.value + key
            runCatching {
                repo.enrichSingleWorkProfile(workName, category)
                val ownerType = when (category) {
                    WorkCategory.ANIME -> CatalogOwnerType.ANIME
                    WorkCategory.SERIES -> CatalogOwnerType.SERIES
                    WorkCategory.FILM -> CatalogOwnerType.FILM
                }
                repo.fetchAndMatchCatalogForOwner(ownerType, workName)
            }
            _searchingProfileKeys.value = _searchingProfileKeys.value - key
        }
    }

    fun reIdentifyArtistProfile(artistName: String) {
        viewModelScope.launch {
            if (repo.isWorkBlockedAsArtist(artistName)) {
                runCatching { repo.runSilentAnimeAsArtistCleanup() }
                return@launch
            }
            val key = "artist:${artistName.trim().lowercase()}"
            _searchingProfileKeys.value = _searchingProfileKeys.value + key
            runCatching {
                repo.enrichSingleArtistProfile(artistName)
                repo.fetchAndMatchCatalogForOwner(CatalogOwnerType.ARTIST, artistName)
            }
            _searchingProfileKeys.value = _searchingProfileKeys.value - key
        }
    }

    fun reIdentifyAllIncompleteWorks(category: WorkCategory) {
        profileResearchJob?.cancel()
        profileResearchJob = viewModelScope.launch {
            val list = allWorkPlaylists.value.filter { it.workCategory == category && !it.completeness.isComplete }
            if (list.isEmpty()) return@launch
            _profileResearchActive.value = true
            try {
                list.forEach { work ->
                    val key = "work:${work.animeTitle.lowercase()}"
                    _searchingProfileKeys.value = _searchingProfileKeys.value + key
                    runCatching { repo.enrichSingleWorkProfile(work.animeTitle, category) }
                    _searchingProfileKeys.value = _searchingProfileKeys.value - key
                }
            } finally {
                _profileResearchActive.value = false
            }
        }
    }

    fun reIdentifyAllIncompleteArtists() {
        profileResearchJob?.cancel()
        profileResearchJob = viewModelScope.launch {
            val list = artistPlaylists.value.filter { !it.completeness.isComplete }
            if (list.isEmpty()) return@launch
            _profileResearchActive.value = true
            try {
                list.forEach { artist ->
                    val key = "artist:${artist.artistName.lowercase()}"
                    _searchingProfileKeys.value = _searchingProfileKeys.value + key
                    runCatching { repo.enrichSingleArtistProfile(artist.artistName) }
                    _searchingProfileKeys.value = _searchingProfileKeys.value - key
                }
            } finally {
                _profileResearchActive.value = false
            }
        }
    }

    suspend fun copyLocalProfileImage(uri: Uri, prefix: String): String? =
        repo.copyPickedImageToLocalArt(uri, prefix)

    fun saveManualWorkProfile(
        originalKey: String?,
        name: String,
        imageUrl: String?,
        localImagePath: String?,
        removeImage: Boolean,
        mediaType: String?,
        workCategory: WorkCategory,
        autoSearchMissing: Boolean = true
    ) {
        if (name.isBlank()) return
        viewModelScope.launch {
            val key = "work:${name.trim().lowercase()}"
            _searchingProfileKeys.value = _searchingProfileKeys.value + key
            repo.saveManualWorkProfile(
                originalKey = originalKey,
                name = name,
                imageUrl = imageUrl,
                localImagePath = localImagePath,
                removeImage = removeImage,
                mediaType = mediaType,
                workCategory = workCategory,
                autoSearchMissing = autoSearchMissing
            )
            _searchingProfileKeys.value = _searchingProfileKeys.value - key
            val ownerType = when (workCategory) {
                WorkCategory.ANIME -> CatalogOwnerType.ANIME
                WorkCategory.SERIES -> CatalogOwnerType.SERIES
                WorkCategory.FILM -> CatalogOwnerType.FILM
            }
            refreshCatalogForOwner(ownerType, name, onlyIfMissing = true)
        }
    }

    fun saveManualArtistProfile(
        originalKey: String?,
        name: String,
        imageUrl: String?,
        localImagePath: String?,
        removeImage: Boolean,
        autoSearchMissing: Boolean = true
    ) {
        if (name.isBlank()) return
        viewModelScope.launch {
            if (repo.isWorkBlockedAsArtist(name)) {
                runCatching { repo.runSilentAnimeAsArtistCleanup() }
                return@launch
            }
            val key = "artist:${name.trim().lowercase()}"
            _searchingProfileKeys.value = _searchingProfileKeys.value + key
            repo.saveManualArtistProfile(
                originalKey = originalKey,
                name = name,
                imageUrl = imageUrl,
                localImagePath = localImagePath,
                removeImage = removeImage,
                autoSearchMissing = autoSearchMissing
            )
            _searchingProfileKeys.value = _searchingProfileKeys.value - key
            if (!repo.isWorkBlockedAsArtist(name)) {
                refreshCatalogForOwner(CatalogOwnerType.ARTIST, name, onlyIfMissing = true)
            }
        }
    }

    fun deleteWorkProfiles(workNames: List<String>) {
        if (workNames.isEmpty()) return
        viewModelScope.launch {
            repo.deleteWorkProfilesKeepingTracks(workNames)
        }
    }

    fun deleteArtistProfiles(artistNames: List<String>) {
        if (artistNames.isEmpty()) return
        viewModelScope.launch {
            repo.deleteArtistProfilesKeepingTracks(artistNames)
        }
    }

    fun assignTrackToWork(
        track: TrackEntity,
        workName: String,
        role: AnimeThemeType,
        themeNumber: Int? = null,
        workCategory: WorkCategory = WorkCategory.ANIME
    ) {
        viewModelScope.launch {
            val updated = repo.assignTrackToWork(track, workName, role, themeNumber, workCategory)
            playerController.updateActiveTrackMetadata(updated)
            runCatching { repo.rematchExistingCatalogsAgainstLibrary() }
        }
    }

    fun assignTracksToWork(
        assignments: List<AnimeTrackDraft>,
        workName: String,
        workCategory: WorkCategory = WorkCategory.ANIME
    ) {
        if (assignments.isEmpty()) return
        viewModelScope.launch {
            repo.assignTracksToWork(assignments, workName, workCategory)
            runCatching { repo.rematchExistingCatalogsAgainstLibrary() }
        }
    }

    fun removeTrackFromWork(track: TrackEntity) {
        viewModelScope.launch {
            repo.removeTrackFromWork(track)
            runCatching { repo.rematchExistingCatalogsAgainstLibrary() }
        }
    }

    fun assignTrackToArtist(track: TrackEntity, artistName: String) {
        viewModelScope.launch {
            val updated = repo.assignTrackToArtist(track, artistName)
            playerController.updateActiveTrackMetadata(updated)
        }
    }

    fun assignTracksToArtist(tracks: List<TrackEntity>, artistName: String) {
        if (tracks.isEmpty()) return
        viewModelScope.launch {
            repo.assignTracksToArtist(tracks, artistName)
        }
    }

    fun removeTrackFromArtist(track: TrackEntity, artistName: String) {
        viewModelScope.launch {
            repo.removeTrackFromArtist(track, artistName)
        }
    }

    suspend fun getAnimeSongSuggestions(animeName: String): Set<String> =
        repo.fetchAnimeSongSuggestions(animeName)

    // Recognition & Metadata Edit
    fun reIdentifyTrack(track: TrackEntity, modeOverride: RecognitionMode? = null) {
        viewModelScope.launch {
            _identifyingTrackIds.value = _identifyingTrackIds.value + track.id
            runCatching {
                val updated = repo.identifySingleTrack(track, modeOverride)
                playerController.updateActiveTrackMetadata(updated)
                repo.rematchExistingCatalogsAgainstLibrary()
            }.onFailure { err ->
                _statusBanner.value = "Échec de reconnaissance : ${err.localizedMessage ?: "réseau"}"
            }
            _identifyingTrackIds.value = _identifyingTrackIds.value - track.id
        }
    }

    fun reIdentifyAllIncomplete() {
        if (_autoResearchActive.value) return
        if (!repo.recognitionEngine.isNetworkAvailable()) {
            _statusBanner.value = "Connexion Internet requise"
            return
        }
        autoResearchJob?.cancel()
        autoResearchJob = viewModelScope.launch {
            _autoResearchActive.value = true
            try {
                val incomplete = allTracks.value.filter { !it.computeCompleteness().isComplete }
                for (track in incomplete) {
                    _identifyingTrackIds.value = _identifyingTrackIds.value + track.id
                    runCatching {
                        val updated = repo.identifySingleTrack(
                            track = track,
                            modeOverride = if (track.modeValidated) track.recognitionMode else null
                        )
                        playerController.updateActiveTrackMetadata(updated)
                    }
                    _identifyingTrackIds.value = _identifyingTrackIds.value - track.id
                }
                runCatching { repo.rematchExistingCatalogsAgainstLibrary() }
            } finally {
                _autoResearchActive.value = false
            }
        }
    }

    fun reIdentifyTrackField(track: TrackEntity, field: IdentificationField) {
        if (track.id in _identifyingTrackIds.value) return
        viewModelScope.launch {
            _identifyingTrackIds.value = _identifyingTrackIds.value + track.id
            runCatching {
                val updated = repo.reIdentifyTrackSingleField(track, field)
                playerController.updateActiveTrackMetadata(updated)
                repo.rematchExistingCatalogsAgainstLibrary()
            }.onFailure {
                _statusBanner.value = "Impossible de rechercher ${field.labelFr.lowercase()}"
            }
            _identifyingTrackIds.value = _identifyingTrackIds.value - track.id
        }
    }

    fun updateTrackLocalArtwork(track: TrackEntity, uri: Uri) {
        viewModelScope.launch {
            val localPath = repo.copyPickedImageToLocalArt(uri, "track_${track.id}")
            if (localPath != null) {
                val updated = repo.setTrackLocalArtwork(track, localPath)
                playerController.updateActiveTrackMetadata(updated)
            } else {
                _statusBanner.value = "Impossible d'importer l'image sélectionnée"
            }
        }
    }

    fun saveAndConfirmTrack(
        edited: TrackEntity,
        writeToFile: Boolean,
        resetAssociatedMetadataOnRename: Boolean = false
    ) {
        viewModelScope.launch {
            val saved = repo.confirmAndSaveTrackEdit(
                edited = edited,
                writeToFile = writeToFile,
                resetAssociatedMetadataOnRename = resetAssociatedMetadataOnRename
            )
            playerController.updateActiveTrackMetadata(saved)
            runCatching { repo.rematchExistingCatalogsAgainstLibrary() }
        }
    }

    // Personal Playlists
    fun observeTracksInPersonalPlaylist(playlistId: Long): Flow<List<TrackEntity>> =
        repo.observeTracksInPersonalPlaylist(playlistId)

    fun playAllPersonalPlaylists() {
        viewModelScope.launch {
            val playlists = personalPlaylists.value
            if (playlists.isEmpty()) return@launch
            val tracks = playlists.flatMap { pl ->
                runCatching { repo.observeTracksInPersonalPlaylist(pl.id).first() }.getOrDefault(emptyList())
            }.distinctBy { it.id }
            if (tracks.isNotEmpty()) {
                playTracksAndSyncQueue(tracks, 0)
            }
        }
    }

    fun createPersonalPlaylist(name: String, initialTrackId: Long? = null) {
        if (name.isBlank()) return
        viewModelScope.launch {
            val id = repo.createPersonalPlaylist(name)
            if (initialTrackId != null) {
                repo.addTrackToPersonalPlaylist(id, initialTrackId)
            }
        }
    }

    fun savePersonalPlaylistProfile(
        playlistId: Long?,
        name: String,
        imageUrl: String?,
        localImagePath: String?,
        removeImage: Boolean
    ) {
        if (name.isBlank()) return
        viewModelScope.launch {
            repo.savePersonalPlaylistProfile(playlistId, name, imageUrl, localImagePath, removeImage)
        }
    }

    fun renamePersonalPlaylist(playlistId: Long, newName: String) {
        if (newName.isBlank()) return
        viewModelScope.launch { repo.renamePersonalPlaylist(playlistId, newName) }
    }

    fun deletePersonalPlaylist(playlistId: Long) {
        viewModelScope.launch { repo.deletePersonalPlaylist(playlistId) }
    }

    fun deletePersonalPlaylists(ids: List<Long>) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            repo.deletePersonalPlaylists(ids)
        }
    }

    fun addTrackToPersonalPlaylist(playlistId: Long, trackId: Long) {
        viewModelScope.launch {
            repo.addTrackToPersonalPlaylist(playlistId, trackId)
        }
    }

    fun addTracksToPersonalPlaylist(playlistId: Long, trackIds: List<Long>) {
        if (trackIds.isEmpty()) return
        viewModelScope.launch {
            repo.addTracksToPersonalPlaylist(playlistId, trackIds)
        }
    }

    fun removeTrackFromPersonalPlaylist(playlistId: Long, trackId: Long) {
        viewModelScope.launch { repo.removeTrackFromPersonalPlaylist(playlistId, trackId) }
    }

    fun reorderPersonalPlaylist(playlistId: Long, orderedTrackIds: List<Long>) {
        viewModelScope.launch { repo.reorderPersonalPlaylist(playlistId, orderedTrackIds) }
    }

    // Sources & Folders
    fun addFolderRule(pathOrUri: String, displayName: String, ruleType: FolderRuleType, isSafTree: Boolean = false) {
        if (pathOrUri.isBlank()) return
        viewModelScope.launch {
            repo.addFolderRule(pathOrUri.trim(), displayName.ifBlank { pathOrUri }, ruleType, isSafTree)
            repo.runFullLibraryScanAndEnrich(triggerType = "SOURCES", enrichNewAndUnidentified = false)
            repo.rematchExistingCatalogsAgainstLibrary()
        }
    }

    fun excludeFolder(folderPath: String, displayName: String) {
        if (folderPath.isBlank()) return
        viewModelScope.launch {
            repo.addFolderRule(folderPath.trim(), displayName.ifBlank { folderPath }, FolderRuleType.EXCLUDE, isSafTree = false)
            repo.runFullLibraryScanAndEnrich(triggerType = "EXCLUSION", enrichNewAndUnidentified = false)
        }
    }

    fun deleteFolderRule(ruleId: Long) {
        viewModelScope.launch {
            repo.deleteFolderRule(ruleId)
            repo.runFullLibraryScanAndEnrich(triggerType = "SOURCES", enrichNewAndUnidentified = false)
        }
    }

    // Remove from Library vs Permanent Deletion
    fun removeFromLibraryOnly(track: TrackEntity) {
        viewModelScope.launch {
            repo.removeFromLibraryOnly(track.id)
        }
    }

    fun restoreExcludedTrack(excluded: ExcludedTrackEntity) {
        viewModelScope.launch {
            repo.restoreExcludedTrack(excluded)
        }
    }

    fun analyzeDuplicates() {
        if (_isAnalyzingDuplicates.value) return
        viewModelScope.launch {
            _isAnalyzingDuplicates.value = true
            try {
                runCatching {
                    repo.computeProbableEntityDuplicatesOnce()
                }.onSuccess { probable ->
                    _manualProbableDuplicates.value = probable
                    app.maintenanceCoordinator.saveCachedProbableDuplicates(probable)
                }.onFailure { err ->
                    _statusBanner.value = "Analyse des doublons interrompue : ${err.localizedMessage ?: "erreur interne"}"
                }
            } finally {
                _isAnalyzingDuplicates.value = false
            }
        }
    }

    fun dismissProbableArtistDuplicate(candidate: ProbableEntityDuplicate) =
        dismissProbableDuplicate(candidate)

    fun dismissProbableDuplicate(candidate: ProbableEntityDuplicate) {
        viewModelScope.launch {
            runCatching {
                repo.dismissProbableDuplicatePair(candidate)
            }.onFailure {
                _statusBanner.value = "Impossible d'enregistrer cette décision"
            }
        }
    }

    fun mergeProbableArtistDuplicate(candidate: ProbableEntityDuplicate) =
        mergeProbableDuplicate(candidate)

    fun mergeProbableDuplicate(candidate: ProbableEntityDuplicate) {
        viewModelScope.launch {
            runCatching {
                val workCat = runCatching { WorkCategory.valueOf(candidate.entityKind) }.getOrNull()
                if (workCat != null) {
                    repo.mergeWorkProfiles(
                        keepName = candidate.leftName,
                        removeName = candidate.rightName,
                        workCategory = workCat
                    )
                } else {
                    repo.mergeArtistProfiles(
                        keepName = candidate.leftName,
                        removeName = candidate.rightName
                    )
                }
                repo.rematchExistingCatalogsAgainstLibrary()
                _manualProbableDuplicates.update { list -> list?.filterNot { it.pairKey == candidate.pairKey } }
                app.maintenanceCoordinator.removeCachedProbableDuplicatePair(candidate.pairKey)
            }.onFailure {
                _statusBanner.value = "Impossible de fusionner ces deux fiches"
            }
        }
    }

    fun deleteDuplicatesPermanently(tracksToDelete: List<TrackEntity>) {
        if (tracksToDelete.isEmpty()) return
        viewModelScope.launch {
            when (val outcome = repo.deleteTracksPermanently(tracksToDelete)) {
                is FileDeleteOutcome.Deleted -> {
                    _statusBanner.value = "${tracksToDelete.size} fichier(s) supprimé(s) définitivement"
                    analyzeDuplicates()
                }
                is FileDeleteOutcome.NeedsSystemConsent -> {
                    _pendingDeleteConsent.value = outcome.pendingIntent to tracksToDelete
                }
                is FileDeleteOutcome.Failed -> {
                    _statusBanner.value = outcome.reason
                }
            }
        }
    }

    fun onSystemDeleteConsentResult(approved: Boolean) {
        val pending = _pendingDeleteConsent.value ?: return
        _pendingDeleteConsent.value = null
        if (approved) {
            viewModelScope.launch {
                repo.finalizeDeletedTracks(pending.second)
                _statusBanner.value = "${pending.second.size} fichier(s) supprimé(s) définitivement"
                analyzeDuplicates()
            }
        }
    }

    // Sleep Scheduler & Settings
    fun updateSleepSchedule(
        enabled: Boolean,
        startHour: Int,
        startMinute: Int,
        endHour: Int,
        endMinute: Int,
        requireWifi: Boolean,
        requireCharging: Boolean
    ) {
        viewModelScope.launch {
            repo.sleepDataStore.updateSleepSchedule(
                enabled, startHour, startMinute, endHour, endMinute, requireWifi, requireCharging
            )
            val updated = repo.sleepDataStore.getCurrent()
            SleepScanScheduler.applySchedule(app, updated)
            app.maintenanceCoordinator.refreshStatusSnapshot()
        }
    }

    fun updateMaintenanceGuards(respectThermalGuard: Boolean, minBatteryPercent: Int) {
        viewModelScope.launch {
            repo.sleepDataStore.updateMaintenanceGuards(respectThermalGuard, minBatteryPercent)
            val updated = repo.sleepDataStore.getCurrent()
            SleepScanScheduler.applySchedule(app, updated)
            app.maintenanceCoordinator.refreshStatusSnapshot()
        }
    }

    fun runNocturnalMaintenanceNowIfReady() {
        viewModelScope.launch {
            val status = app.maintenanceCoordinator.refreshStatusSnapshot()
            _statusBanner.value = if (status.deviceReady) {
                "Conditions réunies : lancement de la maintenance..."
            } else {
                status.blockReason ?: "Conditions nocturnes non réunies"
            }
        }
    }

    fun updatePreferences(autoWriteTags: Boolean, defaultMode: RecognitionMode) {
        viewModelScope.launch {
            repo.sleepDataStore.updatePreferences(autoWriteTags, defaultMode)
        }
    }

    fun updateLockScreenPlayerEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repo.sleepDataStore.updateLockScreenPlayerEnabled(enabled)
        }
    }

    fun exportAllToZip(destinationUri: Uri) {
        if (_isExportingBackup.value) return
        viewModelScope.launch {
            _isExportingBackup.value = true
            runCatching {
                val res = repo.exportAllToZip(destinationUri)
                _statusBanner.value = res.summary
            }.onFailure { err ->
                _statusBanner.value = "Échec de l'export ZIP : ${err.localizedMessage ?: "erreur d'écriture"}"
            }
            _isExportingBackup.value = false
        }
    }

    fun importAllFromZip(sourceUri: Uri) {
        if (_isImportingBackup.value) return
        viewModelScope.launch {
            _isImportingBackup.value = true
            runCatching {
                val res = repo.importAllFromZip(sourceUri)
                val currentId = playbackState.value.currentTrack?.id
                if (currentId != null) {
                    allTracks.value.firstOrNull { it.id == currentId }?.let { refreshed ->
                        playerController.updateActiveTrackMetadata(refreshed)
                    }
                }
                _statusBanner.value = res.summary
                runCatching {
                    repo.runFullLibraryScanAndEnrich(
                        triggerType = "RESTAURATION",
                        enrichNewAndUnidentified = false
                    )
                    repo.rematchExistingCatalogsAgainstLibrary()
                }
            }.onFailure { err ->
                _statusBanner.value = "Échec de l'import ZIP : ${err.localizedMessage ?: "archive invalide"}"
            }
            _isImportingBackup.value = false
        }
    }

    fun requestExportLyrics(track: TrackEntity, format: LyricsFormat = LyricsFormat.LRC) {
        if (!LrcExporter.hasExportableLyrics(track)) {
            _statusBanner.value = "Aucune parole synchronisée à exporter pour « ${track.title} »"
            return
        }
        if (format == LyricsFormat.LRC) {
            viewModelScope.launch {
                val safExportedName = runCatching { repo.exportLrcSidecarOrNull(track) }.getOrNull()
                if (safExportedName != null) {
                    _statusBanner.value = "Paroles exportées : $safExportedName"
                } else {
                    _pendingLyricsExport.value = PendingLyricsExport(track, format)
                }
            }
        } else {
            _pendingLyricsExport.value = PendingLyricsExport(track, format)
        }
    }

    fun requestExportLrc(track: TrackEntity) = requestExportLyrics(track, LyricsFormat.LRC)

    fun clearPendingLyricsExport() {
        _pendingLyricsExport.value = null
    }

    fun exportLyricsToUri(destinationUri: Uri, track: TrackEntity, format: LyricsFormat) {
        viewModelScope.launch {
            val res = repo.exportLyricsToUri(destinationUri, track, format)
            res.onSuccess { fileName ->
                _statusBanner.value = "Paroles exportées : $fileName"
            }.onFailure { err ->
                _statusBanner.value = "Échec de l'export : ${err.localizedMessage ?: "erreur"}"
            }
        }
    }

    fun requestImportLyrics(track: TrackEntity) {
        _pendingLyricsImportTrack.value = track
    }

    fun clearPendingLyricsImport() {
        _pendingLyricsImportTrack.value = null
    }

    fun importSyncedLyricsFromUri(sourceUri: Uri, track: TrackEntity) {
        viewModelScope.launch {
            val res = repo.importSyncedLyricsForTrack(track, sourceUri)
            res.onSuccess { updated ->
                playerController.updateActiveTrackMetadata(updated)
            }.onFailure { err ->
                _statusBanner.value = err.localizedMessage ?: "Paroles sans synchronisation temporelle refusées"
            }
        }
    }

    fun updateLyricLine(track: TrackEntity, lineIndex: Int, newText: String, newTimestampMs: Long) {
        viewModelScope.launch {
            val updated = repo.updateTrackLyricLine(track, lineIndex, newText, newTimestampMs)
            if (updated != null) {
                playerController.updateActiveTrackMetadata(updated)
            }
        }
    }

    fun deleteLyricLine(track: TrackEntity, lineIndex: Int) {
        viewModelScope.launch {
            val updated = repo.deleteTrackLyricLine(track, lineIndex)
            if (updated != null) {
                playerController.updateActiveTrackMetadata(updated)
            }
        }
    }

    fun resetAllListeningStats() {
        viewModelScope.launch {
            repo.resetAllListeningStats()
        }
    }

    fun handleWidgetLaunchAction(action: String?) {
        if (action.isNullOrBlank()) return
        viewModelScope.launch {
            when (action) {
                KotoNotePlayerWidget.ACTION_SHUFFLE -> {
                    playerController.toggleShuffle()
                    runCatching { WidgetSyncManager.syncFromApp(app) }
                    return@launch
                }
                KotoNotePlayerWidget.ACTION_REPEAT -> {
                    playerController.cycleRepeatMode()
                    runCatching { WidgetSyncManager.syncFromApp(app) }
                    return@launch
                }
            }
            val activeTrack = playbackState.value.currentTrack
            if (activeTrack != null) {
                when (action) {
                    KotoNotePlayerWidget.ACTION_PLAY_PAUSE -> playerController.togglePlayPause()
                    KotoNotePlayerWidget.ACTION_NEXT -> playerController.skipNext()
                    KotoNotePlayerWidget.ACTION_PREV -> playerController.skipPrevious()
                    KotoNotePlayerWidget.ACTION_SEEK_BACK_10 -> playerController.seekBack10s()
                    KotoNotePlayerWidget.ACTION_SEEK_FORWARD_10 -> playerController.seekForward10s()
                }
                runCatching { WidgetSyncManager.syncFromApp(app) }
                return@launch
            }
            val queue = repo.queueFlow.first().map { it.track }
            val library = queue.ifEmpty { repo.activeTracksFlow.first() }
            if (library.isEmpty()) return@launch
            val savedState = runCatching { WidgetSyncManager.readState(app) }.getOrNull()
            val savedIndex = savedState?.trackId?.let { id -> library.indexOfFirst { it.id == id } } ?: -1
            val baseIndex = if (savedIndex >= 0) savedIndex else 0
            val targetIndex = when (action) {
                KotoNotePlayerWidget.ACTION_NEXT -> (baseIndex + 1) % library.size
                KotoNotePlayerWidget.ACTION_PREV -> (baseIndex - 1 + library.size) % library.size
                else -> baseIndex
            }
            playTracksAndSyncQueue(library, targetIndex)
            runCatching { WidgetSyncManager.syncFromApp(app) }
        }
    }

    override fun onCleared() {
        super.onCleared()
        playerController.release()
    }
}

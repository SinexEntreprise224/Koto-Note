package com.example.ui.viewmodel

import android.app.Application
import android.app.PendingIntent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.KotoNoteApp
import com.example.data.duplicates.DuplicateAnalyzer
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
import com.example.domain.model.DuplicateGroup
import com.example.domain.model.FolderRuleType
import com.example.domain.model.IdentificationField
import com.example.domain.model.IdentificationFilter
import com.example.domain.model.ListeningStatsSummary
import com.example.domain.model.LyricsAppearanceConfig
import com.example.domain.model.LyricsFormat
import com.example.domain.model.NameSimilarity
import com.example.domain.model.ProbableEntityDuplicate
import com.example.domain.model.RecognitionMode
import com.example.domain.model.SleepScheduleConfig
import com.example.domain.model.SmartPlaylistGroup
import com.example.domain.model.SortOption
import com.example.domain.model.WorkCategory
import com.example.player.PlaybackUiState
import com.example.widget.KotoNotePlayerWidget
import com.example.widget.WidgetSyncManager
import com.example.worker.SleepScanScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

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

    val persistedUiState: StateFlow<PersistedUiState> = prefsStore.stateFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, PersistedUiState())

    val allTracks: StateFlow<List<TrackEntity>> = repo.activeTracksFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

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

    val artistPlaylists: StateFlow<List<ArtistPlaylistGroup>> = repo.dynamicArtistPlaylistsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val personalPlaylists: StateFlow<List<PersonalPlaylistEntity>> = repo.personalPlaylistsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val smartPlaylists: StateFlow<List<SmartPlaylistGroup>> = repo.smartPlaylistsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val listeningStats: StateFlow<ListeningStatsSummary> = repo.listeningStatsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ListeningStatsSummary())

    val excludedTracks: StateFlow<List<ExcludedTrackEntity>> = repo.excludedTracksFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val dismissedDuplicatePairs: StateFlow<List<DismissedDuplicatePairEntity>> = repo.dismissedDuplicatePairsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val probableArtistDuplicates: StateFlow<List<ProbableEntityDuplicate>> = combine(
        artistPlaylists,
        dismissedDuplicatePairs
    ) { artists, dismissed ->
        DuplicateAnalyzer.findProbableArtistDuplicates(
            artists = artists,
            dismissedPairKeys = dismissed.map { it.pairKey }.toSet()
        )
    }.flowOn(Dispatchers.Default)
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val probableWorkDuplicates: StateFlow<List<ProbableEntityDuplicate>> = combine(
        allWorkPlaylists,
        dismissedDuplicatePairs
    ) { works, dismissed ->
        DuplicateAnalyzer.findProbableWorkDuplicates(
            works = works,
            dismissedPairKeys = dismissed.map { it.pairKey }.toSet()
        )
    }.flowOn(Dispatchers.Default)
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allProbableEntityDuplicates: StateFlow<List<ProbableEntityDuplicate>> = combine(
        probableArtistDuplicates,
        probableWorkDuplicates
    ) { artists, works ->
        (artists + works)
            .distinctBy { it.pairKey }
            .sortedByDescending { it.similarityPercent }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val favoriteTrackIds: StateFlow<Set<Long>> = repo.observeFavoriteTrackIds()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    val queueItems: StateFlow<List<QueueItemWithTrack>> = repo.queueFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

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

    val filteredTracks: StateFlow<List<TrackEntity>> = combine(
        allTracks,
        _searchQuery,
        _selectedModeFilter
    ) { tracks, query, mode ->
        tracks.filter { track ->
            val matchesMode = mode == null || track.recognitionMode == mode
            val q = query.trim().lowercase()
            val matchesQuery = q.isEmpty() ||
                track.title.lowercase().contains(q) ||
                track.fileName.lowercase().contains(q) ||
                track.artist.lowercase().contains(q) ||
                (track.animeTitle?.lowercase()?.contains(q) == true) ||
                (track.ostWorkTitle?.lowercase()?.contains(q) == true)
            matchesMode && matchesQuery
        }
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val globalSearchResults: StateFlow<GlobalSearchResults> = combine(
        _globalSearchQuery,
        allTracks,
        catalogTracks,
        artistPlaylists,
        allWorkPlaylists
    ) { rawQuery, tracks, catalogs, artists, works ->
        val query = rawQuery.trim()
        if (query.isBlank()) {
            GlobalSearchResults()
        } else {
            val matchedTracks = tracks.mapNotNull { track ->
                val themeTag = buildString {
                    track.animeThemeType?.let { append(it.labelFr).append(' ') }
                    track.animeThemeNumber?.let { append("OP$it ED$it $it") }
                }
                val score = maxOf(
                    matchTextRelevance(query, track.title),
                    matchTextRelevance(query, track.fileName.substringBeforeLast('.')),
                    matchTextRelevance(query, track.artist),
                    matchTextRelevance(query, track.animeTitle.orEmpty()),
                    matchTextRelevance(query, track.ostWorkTitle.orEmpty()),
                    matchTextRelevance(query, themeTag)
                )
                if (score >= 45) track to score else null
            }.sortedByDescending { it.second }.map { it.first }.take(40)

            val matchedCatalogs = catalogs.mapNotNull { item ->
                val typeTag = when (item.themeType) {
                    AnimeThemeType.OPENING -> "opening op ${item.themeNumber ?: ""}"
                    AnimeThemeType.ENDING -> "ending ed ${item.themeNumber ?: ""}"
                    AnimeThemeType.OST -> "ost bande originale"
                    null -> if (item.ownerType != CatalogOwnerType.ARTIST) "ost" else ""
                }
                val score = maxOf(
                    matchTextRelevance(query, item.title),
                    matchTextRelevance(query, item.ownerDisplayName),
                    matchTextRelevance(query, item.artistCredit),
                    matchTextRelevance(query, item.episodeNote.orEmpty()),
                    matchTextRelevance(query, typeTag)
                )
                if (score >= 45) item to score else null
            }.sortedByDescending { it.second }.map { it.first }.take(40)

            val matchedArtists = artists.mapNotNull { group ->
                val nameScore = matchTextRelevance(query, group.artistName)
                val catalogBest = group.catalogTracks.maxOfOrNull { matchTextRelevance(query, it.title) } ?: 0
                val trackBest = group.tracks.maxOfOrNull {
                    maxOf(matchTextRelevance(query, it.title), matchTextRelevance(query, it.fileName))
                } ?: 0
                val best = maxOf(nameScore, (catalogBest * 0.85f).toInt(), (trackBest * 0.85f).toInt())
                if (best >= 45) group to best else null
            }.sortedByDescending { it.second }.map { it.first }.take(25)

            val matchedWorks = works.mapNotNull { group ->
                val titleScore = matchTextRelevance(query, group.animeTitle)
                val catScore = matchTextRelevance(query, group.workCategory.singularFr)
                val catalogBest = group.catalogTracks.maxOfOrNull { matchTextRelevance(query, it.title) } ?: 0
                val trackBest = group.allTracks.maxOfOrNull {
                    maxOf(matchTextRelevance(query, it.title), matchTextRelevance(query, it.fileName))
                } ?: 0
                val best = maxOf(titleScore, catScore, (catalogBest * 0.85f).toInt(), (trackBest * 0.85f).toInt())
                if (best >= 45) group to best else null
            }.sortedByDescending { it.second }.map { it.first }.take(25)

            GlobalSearchResults(
                tracks = matchedTracks,
                catalogItems = matchedCatalogs,
                artists = matchedArtists,
                works = matchedWorks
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

    private val _duplicateGroups = MutableStateFlow<List<DuplicateGroup>>(emptyList())
    val duplicateGroups: StateFlow<List<DuplicateGroup>> = _duplicateGroups.asStateFlow()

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

    private val sessionAutoRetryCount = mutableMapOf<Long, Int>()
    private val profileRetryCount = mutableMapOf<String, Int>()
    private val sessionCatalogSyncedKeys = mutableSetOf<String>()
    private var autoResearchJob: Job? = null
    private var profileResearchJob: Job? = null
    private var catalogSyncJob: Job? = null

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
        viewModelScope.launch {
            allTracks.collect { tracks ->
                runCatching {
                    repo.syncMissingProfilesFromTracks()
                    repo.rematchExistingCatalogsAgainstLibrary()
                    val hasIncomplete = tracks.any { !it.computeCompleteness().isComplete }
                    if (hasIncomplete && repo.recognitionEngine.isNetworkAvailable()) {
                        scheduleAutoResearchIfNeeded(tracks)
                    }
                }
            }
        }
        viewModelScope.launch {
            combine(allWorkPlaylists, artistPlaylists) { works, artists ->
                works to artists
            }.collect { (works, artists) ->
                runCatching {
                    if (repo.recognitionEngine.isNetworkAvailable()) {
                        scheduleProfileAutoResearchIfNeeded(works, artists)
                        scheduleCatalogSyncIfNeeded(works, artists)
                    }
                }
            }
        }
    }

    private fun matchTextRelevance(query: String, candidate: String): Int {
        val q = query.trim().lowercase()
        val c = candidate.trim().lowercase()
        if (q.isBlank() || c.isBlank()) return 0
        if (c == q) return 100
        if (c.startsWith(q)) return 92
        if (c.contains(q)) return 84
        val nq = NameSimilarity.normalize(query)
        val nc = NameSimilarity.normalize(candidate)
        if (nq.isNotBlank() && nc.isNotBlank()) {
            if (nc.contains(nq)) return 80
            val overlap = NameSimilarity.tokenOverlap(nq, nc)
            val jw = NameSimilarity.jaroWinkler(nq, nc)
            val best = maxOf(overlap, jw)
            if (best >= 0.72) return (best * 78).toInt()
        }
        return 0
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

    fun updateLyricsAppearance(config: LyricsAppearanceConfig) {
        viewModelScope.launch { prefsStore.updateLyricsAppearance(config) }
    }

    fun saveScrollPosition(key: String, index: Int, offset: Int) {
        viewModelScope.launch { prefsStore.saveScrollPosition(key, index, offset) }
    }

    // Clickable entity cross-navigation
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
        refreshCatalogForOwner(CatalogOwnerType.ARTIST, clean, onlyIfMissing = true)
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
        val ownerType = when (category) {
            WorkCategory.ANIME -> CatalogOwnerType.ANIME
            WorkCategory.SERIES -> CatalogOwnerType.SERIES
            WorkCategory.FILM -> CatalogOwnerType.FILM
        }
        refreshCatalogForOwner(ownerType, clean, onlyIfMissing = true)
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
        if (workKey != null) {
            val match = allWorkPlaylists.value.firstOrNull {
                it.workCategory == category && it.animeTitle.equals(workKey, ignoreCase = true)
            }
            val ownerType = when (category) {
                WorkCategory.ANIME -> CatalogOwnerType.ANIME
                WorkCategory.SERIES -> CatalogOwnerType.SERIES
                WorkCategory.FILM -> CatalogOwnerType.FILM
            }
            refreshCatalogForOwner(ownerType, match?.animeTitle ?: workKey, onlyIfMissing = true)
        }
    }

    fun selectArtistDetailInPlaylists(artistKey: String?) {
        _selectedArtistDetailKey.value = artistKey?.lowercase()
        if (artistKey != null) {
            val match = artistPlaylists.value.firstOrNull {
                it.artistName.equals(artistKey, ignoreCase = true)
            }
            refreshCatalogForOwner(CatalogOwnerType.ARTIST, match?.artistName ?: artistKey, onlyIfMissing = true)
        }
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

    fun scanLibrary(enrich: Boolean = true, silent: Boolean = true) {
        if (_isScanning.value) return
        viewModelScope.launch {
            if (!silent) _isScanning.value = true
            runCatching {
                repo.runFullLibraryScanAndEnrich(
                    triggerType = if (silent) "AUTO_BG" else "MANUEL",
                    enrichNewAndUnidentified = enrich
                )
                repo.rematchExistingCatalogsAgainstLibrary()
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

    private fun scheduleAutoResearchIfNeeded(tracks: List<TrackEntity>) {
        if (autoResearchJob?.isActive == true || _isScanning.value) return
        val eligible = tracks.filter { t ->
            !t.computeCompleteness().isComplete &&
                (sessionAutoRetryCount[t.id] ?: 0) < 3
        }
        if (eligible.isEmpty()) return

        autoResearchJob = viewModelScope.launch {
            _autoResearchActive.value = true
            try {
                for (track in eligible.take(8)) {
                    if (!repo.recognitionEngine.isNetworkAvailable()) break
                    if (track.id in _identifyingTrackIds.value) continue
                    sessionAutoRetryCount[track.id] = (sessionAutoRetryCount[track.id] ?: 0) + 1
                    _identifyingTrackIds.value = _identifyingTrackIds.value + track.id
                    runCatching {
                        val updated = repo.identifySingleTrack(
                            track = track,
                            modeOverride = if (track.modeValidated) track.recognitionMode else null
                        )
                        playerController.updateActiveTrackMetadata(updated)
                    }
                    _identifyingTrackIds.value = _identifyingTrackIds.value - track.id
                    delay(1200L)
                }
                runCatching { repo.rematchExistingCatalogsAgainstLibrary() }
            } finally {
                _autoResearchActive.value = false
            }
        }
    }

    private fun scheduleProfileAutoResearchIfNeeded(
        works: List<AnimePlaylistGroup>,
        artists: List<ArtistPlaylistGroup>
    ) {
        if (profileResearchJob?.isActive == true) return
        val hasAnyEligible = works.any { g ->
            !g.completeness.isComplete && (profileRetryCount["work:${g.animeTitle.lowercase()}"] ?: 0) < 4
        } || artists.any { g ->
            !g.completeness.isComplete && (profileRetryCount["artist:${g.artistName.lowercase()}"] ?: 0) < 4
        }
        if (!hasAnyEligible) return

        profileResearchJob = viewModelScope.launch {
            _profileResearchActive.value = true
            try {
                while (repo.recognitionEngine.isNetworkAvailable()) {
                    val incompleteWorks = allWorkPlaylists.value.filter { g ->
                        !g.completeness.isComplete && (profileRetryCount["work:${g.animeTitle.lowercase()}"] ?: 0) < 4
                    }
                    val incompleteArtists = artistPlaylists.value.filter { g ->
                        !g.completeness.isComplete && (profileRetryCount["artist:${g.artistName.lowercase()}"] ?: 0) < 4
                    }
                    if (incompleteWorks.isEmpty() && incompleteArtists.isEmpty()) break

                    for (work in incompleteWorks.take(8)) {
                        if (!repo.recognitionEngine.isNetworkAvailable()) break
                        val key = "work:${work.animeTitle.lowercase()}"
                        profileRetryCount[key] = (profileRetryCount[key] ?: 0) + 1
                        _searchingProfileKeys.value = _searchingProfileKeys.value + key
                        runCatching { repo.enrichSingleWorkProfile(work.animeTitle, work.workCategory) }
                        _searchingProfileKeys.value = _searchingProfileKeys.value - key
                        delay(700L)
                    }
                    for (artist in incompleteArtists.take(8)) {
                        if (!repo.recognitionEngine.isNetworkAvailable()) break
                        val key = "artist:${artist.artistName.lowercase()}"
                        profileRetryCount[key] = (profileRetryCount[key] ?: 0) + 1
                        _searchingProfileKeys.value = _searchingProfileKeys.value + key
                        runCatching { repo.enrichSingleArtistProfile(artist.artistName) }
                        _searchingProfileKeys.value = _searchingProfileKeys.value - key
                        delay(700L)
                    }
                    delay(1500L)
                }
            } finally {
                _profileResearchActive.value = false
            }
        }
    }

    private fun scheduleCatalogSyncIfNeeded(
        works: List<AnimePlaylistGroup>,
        artists: List<ArtistPlaylistGroup>
    ) {
        if (catalogSyncJob?.isActive == true) return
        val pendingArtists = artists.filter { g ->
            g.catalogTracks.isEmpty() && "ARTIST:${g.artistName.lowercase()}" !in sessionCatalogSyncedKeys
        }
        val pendingWorks = works.filter { g ->
            val ownerType = when (g.workCategory) {
                WorkCategory.ANIME -> CatalogOwnerType.ANIME
                WorkCategory.SERIES -> CatalogOwnerType.SERIES
                WorkCategory.FILM -> CatalogOwnerType.FILM
            }
            g.catalogTracks.isEmpty() && "${ownerType.name}:${g.animeTitle.lowercase()}" !in sessionCatalogSyncedKeys
        }
        if (pendingArtists.isEmpty() && pendingWorks.isEmpty()) return

        catalogSyncJob = viewModelScope.launch {
            for (artist in pendingArtists.take(10)) {
                if (!repo.recognitionEngine.isNetworkAvailable()) break
                val syncKey = "ARTIST:${artist.artistName.lowercase()}"
                sessionCatalogSyncedKeys.add(syncKey)
                _syncingCatalogKeys.update { it + syncKey }
                runCatching { repo.fetchAndMatchCatalogForOwner(CatalogOwnerType.ARTIST, artist.artistName) }
                _syncingCatalogKeys.update { it - syncKey }
                delay(450L)
            }
            for (work in pendingWorks.take(10)) {
                if (!repo.recognitionEngine.isNetworkAvailable()) break
                val ownerType = when (work.workCategory) {
                    WorkCategory.ANIME -> CatalogOwnerType.ANIME
                    WorkCategory.SERIES -> CatalogOwnerType.SERIES
                    WorkCategory.FILM -> CatalogOwnerType.FILM
                }
                val syncKey = "${ownerType.name}:${work.animeTitle.lowercase()}"
                sessionCatalogSyncedKeys.add(syncKey)
                _syncingCatalogKeys.update { it + syncKey }
                runCatching { repo.fetchAndMatchCatalogForOwner(ownerType, work.animeTitle) }
                _syncingCatalogKeys.update { it - syncKey }
                delay(450L)
            }
        }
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
            if (!repo.recognitionEngine.isNetworkAvailable()) return@launch
            sessionCatalogSyncedKeys.add(syncKey)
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
        profileRetryCount.keys.filter { it.startsWith("work:") }.forEach { profileRetryCount.remove(it) }
        viewModelScope.launch {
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
        profileRetryCount.keys.filter { it.startsWith("artist:") }.forEach { profileRetryCount.remove(it) }
        viewModelScope.launch {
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
            refreshCatalogForOwner(CatalogOwnerType.ARTIST, name, onlyIfMissing = true)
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

    fun removeTrackFromArtist(track: TrackEntity) {
        viewModelScope.launch {
            repo.removeTrackFromArtist(track)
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
        sessionAutoRetryCount.clear()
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
                    repo.computeDuplicates()
                }.onSuccess { groups ->
                    _duplicateGroups.value = groups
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

    fun resetAllListeningStats() {
        viewModelScope.launch {
            repo.resetAllListeningStats()
        }
    }

    fun refreshWidget() {
        viewModelScope.launch {
            runCatching { WidgetSyncManager.syncFromApp(app) }
        }
    }

    fun handleWidgetLaunchAction(action: String?) {
        if (action.isNullOrBlank()) return
        viewModelScope.launch {
            val activeTrack = playbackState.value.currentTrack
            if (activeTrack != null) {
                when (action) {
                    KotoNotePlayerWidget.ACTION_PLAY_PAUSE -> playerController.togglePlayPause()
                    KotoNotePlayerWidget.ACTION_NEXT -> playerController.skipNext()
                    KotoNotePlayerWidget.ACTION_PREV -> playerController.skipPrevious()
                }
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
        }
    }

    override fun onCleared() {
        super.onCleared()
        playerController.release()
    }
}

package com.example.ui.navigation

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.data.local.TrackEntity
import com.example.domain.model.AnimeThemeType
import com.example.domain.model.CatalogOwnerType
import com.example.domain.model.WorkCategory
import com.example.player.PlaybackProgressState
import com.example.ui.components.MiniPlayerBar
import com.example.ui.components.TrackCoverArt
import com.example.ui.screens.DuplicatesScreen
import com.example.ui.screens.IdentificationScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.LockScreenPlayerActivity
import com.example.ui.screens.PlayerScreen
import com.example.ui.screens.QueueScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SourcesScreen
import com.example.ui.screens.StatisticsScreen
import com.example.ui.theme.OstCoral
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.VinylAmber
import com.example.ui.viewmodel.GlobalSearchResults
import com.example.ui.viewmodel.KotoNoteViewModel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable object LibraryRoute
@Serializable data class IdentificationRoute(val trackId: Long = -1L)
@Serializable object PlayerRoute
@Serializable object QueueRoute
@Serializable object DuplicatesRoute
@Serializable object SourcesRoute
@Serializable object SettingsRoute
@Serializable object StatisticsRoute

private data class NavEntryItem(
    val label: String,
    val icon: ImageVector,
    val route: Any,
    val tag: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KotoNoteAppScaffold(
    viewModel: KotoNoteViewModel,
    hasAudioPermission: Boolean,
    openPlayerSignal: Int = 0,
    onRequestAudioPermission: () -> Unit,
    onPickSafFolder: () -> Unit,
    onExportAllToZip: () -> Unit,
    onImportAllFromZip: () -> Unit = {}
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDest = backStackEntry?.destination
    val isPlayerFullScreen = currentDest?.hasRoute<PlayerRoute>() == true
    val isLibraryRoot = currentDest == null || currentDest.hasRoute<LibraryRoute>()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    val playback by viewModel.playbackState.collectAsStateWithLifecycle()
    val reviewCount by viewModel.reviewCount.collectAsStateWithLifecycle()
    val queueSize by viewModel.queueSize.collectAsStateWithLifecycle()
    val isExportingBackup by viewModel.isExportingBackup.collectAsStateWithLifecycle()
    val isImportingBackup by viewModel.isImportingBackup.collectAsStateWithLifecycle()
    var showConfirmImportZipDialog by remember { mutableStateOf(false) }
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()
    val navigateToLibrarySignal by viewModel.navigateToLibrarySignal.collectAsStateWithLifecycle()
    var showGlobalSearchDialog by remember { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(statusBanner, playback.errorMessage) {
        val msg = statusBanner ?: playback.errorMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusBanner()
            viewModel.playerController.clearError()
        }
    }

    LaunchedEffect(openPlayerSignal) {
        if (openPlayerSignal > 0) {
            navController.navigate(PlayerRoute) { launchSingleTop = true }
        }
    }

    LaunchedEffect(navigateToLibrarySignal) {
        if (navigateToLibrarySignal > 0) {
            navController.popBackStack(navController.graph.findStartDestination().id, inclusive = false)
        }
    }

    val drawerItems = listOf(
        NavEntryItem("Bibliothèque", Icons.Rounded.LibraryMusic, LibraryRoute, "drawer_library"),
        NavEntryItem("Identifier", Icons.Rounded.AutoAwesome, IdentificationRoute(), "drawer_identification"),
        NavEntryItem("File d'attente", Icons.AutoMirrored.Rounded.QueueMusic, QueueRoute, "drawer_queue"),
        NavEntryItem("Doublons", Icons.Rounded.ContentCopy, DuplicatesRoute, "drawer_duplicates"),
        NavEntryItem("Statistiques", Icons.Rounded.BarChart, StatisticsRoute, "drawer_stats"),
        NavEntryItem("Sources et dossiers", Icons.Rounded.FolderOpen, SourcesRoute, "drawer_sources"),
        NavEntryItem("Paramètres & Veille", Icons.Rounded.Settings, SettingsRoute, "drawer_settings")
    )

    fun isRouteSelected(route: Any): Boolean = when (route) {
        is LibraryRoute -> isLibraryRoot
        is IdentificationRoute -> currentDest?.hasRoute<IdentificationRoute>() == true
        is QueueRoute -> currentDest?.hasRoute<QueueRoute>() == true
        is DuplicatesRoute -> currentDest?.hasRoute<DuplicatesRoute>() == true
        is StatisticsRoute -> currentDest?.hasRoute<StatisticsRoute>() == true
        is SourcesRoute -> currentDest?.hasRoute<SourcesRoute>() == true
        is SettingsRoute -> currentDest?.hasRoute<SettingsRoute>() == true
        else -> false
    }

    fun navigateFromDrawer(route: Any) {
        if (route is LibraryRoute) {
            navController.popBackStack(navController.graph.findStartDestination().id, inclusive = false)
        } else {
            navController.navigate(route) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
            }
        }
    }

    val currentTitle = when {
        isLibraryRoot -> "Bibliothèque"
        currentDest.hasRoute<IdentificationRoute>() -> "Identification"
        currentDest.hasRoute<QueueRoute>() -> "File d'attente"
        currentDest.hasRoute<DuplicatesRoute>() -> "Doublons"
        currentDest.hasRoute<StatisticsRoute>() -> "Statistiques"
        currentDest.hasRoute<SourcesRoute>() -> "Sources et dossiers"
        currentDest.hasRoute<SettingsRoute>() -> "Paramètres"
        else -> "Bibliothèque"
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = !isPlayerFullScreen,
        drawerContent = {
            ModalDrawerSheet {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                ) {
                    Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
                        Text("KotoNote", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
                        Text(
                            "Bibliothèque musicale locale-first",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    HorizontalDivider()
                    Spacer(Modifier.height(8.dp))

                drawerItems.forEachIndexed { index, item ->
                    if (index == 1) {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    }
                    NavigationDrawerItem(
                        label = { Text(item.label) },
                        selected = isRouteSelected(item.route),
                        icon = { Icon(item.icon, null) },
                        badge = when {
                            item.route is IdentificationRoute && reviewCount > 0 -> {
                                { Badge { Text(reviewCount.toString()) } }
                            }
                            item.route is QueueRoute && queueSize > 0 -> {
                                { Badge { Text(queueSize.toString()) } }
                            }
                            else -> null
                        },
                        onClick = {
                            scope.launch { drawerState.close() }
                            navigateFromDrawer(item.route)
                        },
                        modifier = Modifier
                            .padding(horizontal = 12.dp, vertical = 2.dp)
                            .testTag(item.tag)
                    )
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                NavigationDrawerItem(
                    label = {
                        Text(if (isExportingBackup) "Export en cours..." else "Exporter (.zip)")
                    },
                    selected = false,
                    icon = { Icon(Icons.Rounded.Archive, null) },
                    badge = if (isExportingBackup) {
                        { CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp) }
                    } else null,
                    onClick = {
                        if (!isExportingBackup) {
                            scope.launch { drawerState.close() }
                            onExportAllToZip()
                        }
                    },
                    modifier = Modifier
                        .padding(horizontal = 12.dp, vertical = 2.dp)
                        .testTag("drawer_export_zip")
                )
                NavigationDrawerItem(
                    label = {
                        Text(if (isImportingBackup) "Restauration en cours..." else "Importer / Restaurer (.zip)")
                    },
                    selected = false,
                    icon = { Icon(Icons.Rounded.Restore, null) },
                    badge = if (isImportingBackup) {
                        { CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp) }
                    } else null,
                    onClick = {
                        if (!isImportingBackup) {
                            scope.launch { drawerState.close() }
                            showConfirmImportZipDialog = true
                        }
                    },
                    modifier = Modifier
                        .padding(horizontal = 12.dp, vertical = 2.dp)
                        .testTag("drawer_import_zip")
                )
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = {
                    SnackbarHost(snackbarHostState) { data ->
                        Snackbar(
                            snackbarData = data,
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            actionColor = MaterialTheme.colorScheme.primary,
                            shape = RoundedCornerShape(16.dp)
                        )
                    }
                },
                topBar = {
                    if (!isPlayerFullScreen) {
                        TopAppBar(
                            title = { Text(currentTitle) },
                            navigationIcon = {
                                if (isLibraryRoot) {
                                    IconButton(
                                        onClick = { scope.launch { drawerState.open() } },
                                        modifier = Modifier.testTag("hamburger_menu_btn")
                                    ) {
                                        Icon(Icons.Rounded.Menu, contentDescription = "Ouvrir le menu")
                                    }
                                } else {
                                    IconButton(
                                        onClick = { navController.popBackStack() },
                                        modifier = Modifier.testTag("topbar_back_btn")
                                    ) {
                                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Retour")
                                    }
                                }
                            },
                            actions = {
                                IconButton(
                                    onClick = { showGlobalSearchDialog = true },
                                    modifier = Modifier.testTag("global_search_btn")
                                ) {
                                    Icon(Icons.Rounded.Search, contentDescription = "Recherche globale")
                                }
                                IconButton(
                                    onClick = { navController.navigate(QueueRoute) { launchSingleTop = true } },
                                    modifier = Modifier.testTag("topbar_queue_btn")
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.QueueMusic, contentDescription = "File d'attente")
                                }
                            },
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.background,
                                titleContentColor = MaterialTheme.colorScheme.onBackground,
                                navigationIconContentColor = MaterialTheme.colorScheme.onBackground,
                                actionIconContentColor = MaterialTheme.colorScheme.onBackground
                            )
                        )
                    }
                },
                bottomBar = {
                    if (!isPlayerFullScreen) {
                        Column(modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)) {
                            playback.currentTrack?.let { current ->
                                MiniPlayerSection(
                                    track = current,
                                    isPlaying = playback.isPlaying,
                                    shuffleEnabled = playback.shuffleEnabled,
                                    repeatMode = playback.repeatMode,
                                    progressFlow = viewModel.playbackProgressState,
                                    onOpenPlayer = { navController.navigate(PlayerRoute) },
                                    onTogglePlayPause = { viewModel.playerController.togglePlayPause() },
                                    onSkipNext = { viewModel.playerController.skipNext() },
                                    onOpenQueue = { navController.navigate(QueueRoute) { launchSingleTop = true } },
                                    onSkipPrevious = { viewModel.playerController.skipPrevious() },
                                    onSeekBack10s = { viewModel.playerController.seekBack10s() },
                                    onSeekForward10s = { viewModel.playerController.seekForward10s() },
                                    onToggleShuffle = { viewModel.playerController.toggleShuffle() },
                                    onCycleRepeat = { viewModel.playerController.cycleRepeatMode() }
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 840.dp)
                    ) {
                        NavHost(
                            navController = navController,
                            startDestination = LibraryRoute,
                            modifier = Modifier.weight(1f)
                        ) {
                            composable<LibraryRoute> {
                                val allTracks by viewModel.allTracks.collectAsStateWithLifecycle()
                                val filteredTracks by viewModel.filteredTracks.collectAsStateWithLifecycle()
                                val librarySortedTracks by viewModel.librarySortedTracks.collectAsStateWithLifecycle()
                                val libraryFolderGroups by viewModel.libraryFolderGroups.collectAsStateWithLifecycle()
                                val animePlaylists by viewModel.animePlaylists.collectAsStateWithLifecycle()
                                val seriesPlaylists by viewModel.seriesPlaylists.collectAsStateWithLifecycle()
                                val filmPlaylists by viewModel.filmPlaylists.collectAsStateWithLifecycle()
                                val artistPlaylists by viewModel.artistPlaylists.collectAsStateWithLifecycle()
                                val personalPlaylists by viewModel.personalPlaylists.collectAsStateWithLifecycle()
                                val personalPlaylistTrackCounts by viewModel.personalPlaylistTrackCounts.collectAsStateWithLifecycle()
                                val smartPlaylists by viewModel.smartPlaylists.collectAsStateWithLifecycle()
                                val probableArtistDuplicates by viewModel.probableArtistDuplicates.collectAsStateWithLifecycle()
                                val probableWorkDuplicates by viewModel.probableWorkDuplicates.collectAsStateWithLifecycle()
                                val favoriteTrackIds by viewModel.favoriteTrackIds.collectAsStateWithLifecycle()
                                val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
                                val isScanning by viewModel.isScanning.collectAsStateWithLifecycle()
                                val profileResearchActive by viewModel.profileResearchActive.collectAsStateWithLifecycle()
                                val searchingProfileKeys by viewModel.searchingProfileKeys.collectAsStateWithLifecycle()
                                val persistedUiState by viewModel.persistedUiState.collectAsStateWithLifecycle()
                                val selectedWorkDetailKey by viewModel.selectedWorkDetailKey.collectAsStateWithLifecycle()
                                val selectedArtistDetailKey by viewModel.selectedArtistDetailKey.collectAsStateWithLifecycle()
                                val syncingCatalogKeys by viewModel.syncingCatalogKeys.collectAsStateWithLifecycle()

                                LibraryScreen(
                                    tracks = filteredTracks,
                                    allLibraryTracks = allTracks,
                                    currentPlayingId = playback.currentTrack?.id,
                                    isPlaying = playback.isPlaying,
                                    searchQuery = searchQuery,
                                    hasAudioPermission = hasAudioPermission,
                                    isScanning = isScanning,
                                    profileResearchActive = profileResearchActive,
                                    searchingProfileKeys = searchingProfileKeys,
                                    personalPlaylists = personalPlaylists,
                                    probableArtistDuplicates = probableArtistDuplicates,
                                    animeGroups = animePlaylists,
                                    seriesGroups = seriesPlaylists,
                                    filmGroups = filmPlaylists,
                                    artistGroups = artistPlaylists,
                                    observePersonalTracks = viewModel::observeTracksInPersonalPlaylist,
                                    onCopyLocalProfileImage = viewModel::copyLocalProfileImage,
                                    onUpdateTrackLocalArtwork = viewModel::updateTrackLocalArtwork,
                                    onRequestAudioPermission = onRequestAudioPermission,
                                    onSearchChange = viewModel::setSearchQuery,
                                    onScanNow = { viewModel.scanLibrary(enrich = false, silent = false) },
                                    onPlayFromIndex = { list, index ->
                                        viewModel.playTracksAndSyncQueue(list, index)
                                    },
                                    onTogglePlayPreview = viewModel::togglePlayPreview,
                                    onAddToQueue = viewModel::addToQueue,
                                    onAddMultipleToQueue = viewModel::addMultipleToQueue,
                                    onAddToPersonalPlaylist = viewModel::addTrackToPersonalPlaylist,
                                    onCreatePlaylistAndAdd = { name, trackId ->
                                        viewModel.createPersonalPlaylist(name, initialTrackId = trackId)
                                    },
                                    onSavePersonalPlaylistProfile = viewModel::savePersonalPlaylistProfile,
                                    onAddTracksToPersonalPlaylist = viewModel::addTracksToPersonalPlaylist,
                                    onCreatePersonalPlaylist = { name -> viewModel.createPersonalPlaylist(name) },
                                    onRenamePersonalPlaylist = viewModel::renamePersonalPlaylist,
                                    onDeletePersonalPlaylist = viewModel::deletePersonalPlaylist,
                                    onDeletePersonalPlaylists = viewModel::deletePersonalPlaylists,
                                    onRemoveFromPersonalPlaylist = viewModel::removeTrackFromPersonalPlaylist,
                                    onReorderPersonalPlaylist = viewModel::reorderPersonalPlaylist,
                                    onReIdentifyWork = viewModel::reIdentifyWorkProfile,
                                    onReIdentifyArtist = viewModel::reIdentifyArtistProfile,
                                    onReIdentifyAllWorks = viewModel::reIdentifyAllIncompleteWorks,
                                    onReIdentifyAllArtists = viewModel::reIdentifyAllIncompleteArtists,
                                    onSaveManualWork = viewModel::saveManualWorkProfile,
                                    onSaveManualArtist = viewModel::saveManualArtistProfile,
                                    onDeleteWorkProfiles = viewModel::deleteWorkProfiles,
                                    onDeleteArtistProfiles = viewModel::deleteArtistProfiles,
                                    onAssignTrackToWork = viewModel::assignTrackToWork,
                                    onAssignTracksToWork = viewModel::assignTracksToWork,
                                    onRemoveTrackFromWork = viewModel::removeTrackFromWork,
                                    onAssignTracksToArtist = viewModel::assignTracksToArtist,
                                    onRemoveTrackFromArtist = viewModel::removeTrackFromArtist,
                                    onFetchAnimeSongSuggestions = viewModel::getAnimeSongSuggestions,
                                    onDismissProbableDuplicate = viewModel::dismissProbableDuplicate,
                                    onMergeProbableDuplicate = viewModel::mergeProbableDuplicate,
                                    onOpenIdentify = { track ->
                                        navController.navigate(IdentificationRoute(trackId = track.id))
                                    },
                                    onRemoveFromLibrary = viewModel::removeFromLibraryOnly,
                                    onDeletePermanently = { track ->
                                        viewModel.deleteDuplicatesPermanently(listOf(track))
                                    },
                                    onPickSafFolder = onPickSafFolder,
                                    onExcludeFolder = viewModel::excludeFolder,
                                    onOpenSources = {
                                        navController.navigate(SourcesRoute) { launchSingleTop = true }
                                    },
                                    favoriteTrackIds = favoriteTrackIds,
                                    onToggleFavorite = viewModel::toggleFavoriteTrack,
                                    probableWorkDuplicates = probableWorkDuplicates,
                                    smartPlaylists = smartPlaylists,
                                    onOpenStatistics = {
                                        navController.navigate(StatisticsRoute) { launchSingleTop = true }
                                    },
                                    persistedActiveTab = persistedUiState.libraryActiveTab,
                                    onSelectActiveTab = viewModel::setLibraryActiveTab,
                                    persistedTrackSortOption = persistedUiState.trackSortOption,
                                    onSelectTrackSortOption = viewModel::setTrackSortOption,
                                    persistedFolderSortOption = persistedUiState.folderSortOption,
                                    onSelectFolderSortOption = viewModel::setFolderSortOption,
                                    persistedIdentificationFilter = persistedUiState.trackIdentificationFilter,
                                    onSelectIdentificationFilter = viewModel::setTrackIdentificationFilter,
                                    persistedPlaylistsTab = persistedUiState.playlistsActiveTab,
                                    onSelectPlaylistsTab = viewModel::setPlaylistsActiveTab,
                                    persistedWorkSortOption = persistedUiState.workSortOption,
                                    onSelectWorkSortOption = viewModel::setWorkSortOption,
                                    persistedArtistSortOption = persistedUiState.artistSortOption,
                                    onSelectArtistSortOption = viewModel::setArtistSortOption,
                                    persistedPersonalSortOption = persistedUiState.personalSortOption,
                                    onSelectPersonalSortOption = viewModel::setPersonalSortOption,
                                    persistedWorkIdentificationFilter = persistedUiState.workIdentificationFilter,
                                    onSelectWorkIdentificationFilter = viewModel::setWorkIdentificationFilter,
                                    externalSelectedWorkKey = selectedWorkDetailKey,
                                    externalSelectedArtistKey = selectedArtistDetailKey,
                                    onSelectWorkDetail = viewModel::selectWorkDetailInPlaylists,
                                    onSelectArtistDetail = viewModel::selectArtistDetailInPlaylists,
                                    syncingCatalogKeys = syncingCatalogKeys,
                                    onRefreshCatalog = { ownerType, ownerName ->
                                        viewModel.refreshCatalogForOwner(ownerType, ownerName, onlyIfMissing = false)
                                    },
                                    onLinkCatalogToTrack = viewModel::linkLocalTrackToCatalogItem,
                                    onUnlinkCatalog = viewModel::unlinkCatalogItem,
                                    onOpenArtist = viewModel::openArtistPage,
                                    onOpenWork = { workName, category ->
                                        if (category != null) {
                                            viewModel.openWorkPage(workName, category)
                                        } else {
                                            viewModel.openWorkByName(workName)
                                        }
                                    },
                                    savedScrollPositions = persistedUiState.scrollPositions,
                                    onSaveScroll = viewModel::saveScrollPosition,
                                    personalPlaylistTrackCounts = personalPlaylistTrackCounts,
                                    onPlayAllPersonalPlaylists = viewModel::playAllPersonalPlaylists,
                                    precomputedSortedTracks = librarySortedTracks,
                                    precomputedFolderGroups = libraryFolderGroups
                                )
                            }

                            composable<IdentificationRoute> { entry ->
                                val args = entry.toRoute<IdentificationRoute>()
                                val allTracks by viewModel.allTracks.collectAsStateWithLifecycle()
                                val artistPlaylists by viewModel.artistPlaylists.collectAsStateWithLifecycle()
                                val identifyingIds by viewModel.identifyingTrackIds.collectAsStateWithLifecycle()
                                val autoResearchActive by viewModel.autoResearchActive.collectAsStateWithLifecycle()
                                val persistedUiState by viewModel.persistedUiState.collectAsStateWithLifecycle()
                                val existingArtistNames = remember(artistPlaylists) {
                                    artistPlaylists.map { it.artistName }
                                }
                                IdentificationScreen(
                                    tracks = allTracks,
                                    existingArtistNames = existingArtistNames,
                                    identifyingIds = identifyingIds,
                                    autoResearchActive = autoResearchActive,
                                    focusedTrackId = args.trackId.takeIf { it > 0L },
                                    currentPlayingTrackId = playback.currentTrack?.id,
                                    isPlaying = playback.isPlaying,
                                    persistedFilterKey = persistedUiState.idScreenFilter,
                                    onPersistFilterKey = viewModel::setIdScreenFilter,
                                    savedScrollPositions = persistedUiState.scrollPositions,
                                    onSaveScroll = viewModel::saveScrollPosition,
                                    onTogglePlayPreview = viewModel::togglePlayPreview,
                                    onReIdentify = viewModel::reIdentifyTrack,
                                    onReIdentifyField = viewModel::reIdentifyTrackField,
                                    onReIdentifyAllIncomplete = viewModel::reIdentifyAllIncomplete,
                                    onCopyLocalImage = viewModel::copyLocalProfileImage,
                                    onSaveAndConfirm = viewModel::saveAndConfirmTrack,
                                    onSaveAndConfirmChoice = viewModel::saveAndConfirmTrack,
                                    onExportLrc = viewModel::requestExportLrc,
                                    onExportLyrics = viewModel::requestExportLyrics,
                                    onImportSyncedLyrics = viewModel::requestImportLyrics,
                                    onOpenArtist = viewModel::openArtistPage,
                                    onOpenWork = { workName, category ->
                                        if (category != null) {
                                            viewModel.openWorkPage(workName, category)
                                        } else {
                                            viewModel.openWorkByName(workName)
                                        }
                                    }
                                )
                            }

                            composable<PlayerRoute> {
                                val favoriteTrackIds by viewModel.favoriteTrackIds.collectAsStateWithLifecycle()
                                val persistedUiState by viewModel.persistedUiState.collectAsStateWithLifecycle()
                                PlayerScreen(
                                    playback = playback,
                                    progressFlow = viewModel.playbackProgressState,
                                    isFavorite = playback.currentTrack?.id in favoriteTrackIds,
                                    selectedTab = persistedUiState.playerSelectedTab,
                                    onSelectTab = viewModel::setPlayerSelectedTab,
                                    lyricsAppearance = persistedUiState.lyricsAppearance,
                                    onUpdateLyricsAppearance = viewModel::updateLyricsAppearance,
                                    onToggleFavorite = {
                                        playback.currentTrack?.id?.let(viewModel::toggleFavoriteTrack)
                                    },
                                    onBack = { navController.popBackStack() },
                                    onTogglePlayPause = { viewModel.playerController.togglePlayPause() },
                                    onSeekTo = { viewModel.playerController.seekTo(it) },
                                    onSeekBack10s = { viewModel.playerController.seekBack10s() },
                                    onSeekForward10s = { viewModel.playerController.seekForward10s() },
                                    onSkipNext = { viewModel.playerController.skipNext() },
                                    onSkipPrevious = { viewModel.playerController.skipPrevious() },
                                    onToggleShuffle = { viewModel.playerController.toggleShuffle() },
                                    onCycleRepeat = { viewModel.playerController.cycleRepeatMode() },
                                    onOpenQueue = { navController.navigate(QueueRoute) { launchSingleTop = true } },
                                    onOpenIdentify = {
                                        val id = playback.currentTrack?.id ?: -1L
                                        navController.navigate(IdentificationRoute(trackId = id))
                                    },
                                    onSetPlaybackSpeed = { viewModel.playerController.setPlaybackSpeed(it) },
                                    onSetSleepTimerMinutes = { viewModel.playerController.setSleepTimerMinutes(it) },
                                    onSetSleepTimerEndOfTrack = { viewModel.playerController.setSleepTimerEndOfTrack() },
                                    onCancelSleepTimer = { viewModel.playerController.cancelSleepTimer() },
                                    onExportLrc = viewModel::requestExportLrc,
                                    onExportLyrics = viewModel::requestExportLyrics,
                                    onImportSyncedLyrics = viewModel::requestImportLyrics,
                                    onEditLyricLine = viewModel::updateLyricLine,
                                    onDeleteLyricLine = viewModel::deleteLyricLine,
                                    onOpenArtist = viewModel::openArtistPage,
                                    onOpenWork = { workName, category ->
                                        if (category != null) {
                                            viewModel.openWorkPage(workName, category)
                                        } else {
                                            viewModel.openWorkByName(workName)
                                        }
                                    }
                                )
                            }

                            composable<QueueRoute> {
                                val queueItems by viewModel.queueItems.collectAsStateWithLifecycle()
                                val persistedUiState by viewModel.persistedUiState.collectAsStateWithLifecycle()
                                QueueScreen(
                                    queueItems = queueItems,
                                    currentTrackId = playback.currentTrack?.id,
                                    onPlayAtIndex = viewModel::playFromQueueIndex,
                                    onMoveItem = viewModel::moveQueueItem,
                                    onRemoveItem = viewModel::removeQueueItem,
                                    onClearQueue = viewModel::clearQueue,
                                    onEditTrack = { track ->
                                        navController.navigate(IdentificationRoute(trackId = track.id))
                                    },
                                    savedScrollPositions = persistedUiState.scrollPositions,
                                    onSaveScroll = viewModel::saveScrollPosition
                                )
                            }

                            composable<DuplicatesRoute> {
                                val duplicateGroups by viewModel.duplicateGroups.collectAsStateWithLifecycle()
                                val allProbableDuplicates by viewModel.allProbableEntityDuplicates.collectAsStateWithLifecycle()
                                val isAnalyzingDuplicates by viewModel.isAnalyzingDuplicates.collectAsStateWithLifecycle()
                                val persistedUiState by viewModel.persistedUiState.collectAsStateWithLifecycle()
                                DuplicatesScreen(
                                    groups = duplicateGroups,
                                    probableArtistDuplicates = allProbableDuplicates,
                                    isAnalyzing = isAnalyzingDuplicates,
                                    currentPlayingTrackId = playback.currentTrack?.id,
                                    isPlaying = playback.isPlaying,
                                    onTogglePlayPreview = viewModel::togglePlayPreview,
                                    onAnalyze = viewModel::analyzeDuplicates,
                                    onDeletePermanently = viewModel::deleteDuplicatesPermanently,
                                    onDismissProbableDuplicate = viewModel::dismissProbableDuplicate,
                                    onMergeProbableDuplicate = viewModel::mergeProbableDuplicate,
                                    onEditTrack = { track ->
                                        navController.navigate(IdentificationRoute(trackId = track.id))
                                    },
                                    savedScrollPositions = persistedUiState.scrollPositions,
                                    onSaveScroll = viewModel::saveScrollPosition
                                )
                            }

                            composable<SourcesRoute> {
                                val allTracks by viewModel.allTracks.collectAsStateWithLifecycle()
                                val folderRules by viewModel.folderRules.collectAsStateWithLifecycle()
                                val excludedTracks by viewModel.excludedTracks.collectAsStateWithLifecycle()
                                val analysisLogs by viewModel.analysisLogs.collectAsStateWithLifecycle()
                                val persistedUiState by viewModel.persistedUiState.collectAsStateWithLifecycle()
                                SourcesScreen(
                                    tracks = allTracks,
                                    rules = folderRules,
                                    excludedTracks = excludedTracks,
                                    logs = analysisLogs,
                                    onPickSafFolder = onPickSafFolder,
                                    onAddCustomRule = { pattern, label, type ->
                                        viewModel.addFolderRule(pattern, label, type, isSafTree = false)
                                    },
                                    onToggleExcludeFolder = viewModel::excludeFolder,
                                    onDeleteRule = viewModel::deleteFolderRule,
                                    onRestoreExcludedTrack = viewModel::restoreExcludedTrack,
                                    savedScrollPositions = persistedUiState.scrollPositions,
                                    onSaveScroll = viewModel::saveScrollPosition
                                )
                            }

                            composable<StatisticsRoute> {
                                val listeningStats by viewModel.listeningStats.collectAsStateWithLifecycle()
                                val persistedUiState by viewModel.persistedUiState.collectAsStateWithLifecycle()
                                StatisticsScreen(
                                    stats = listeningStats,
                                    onPlayTracks = viewModel::playTracksAndSyncQueue,
                                    onResetStats = viewModel::resetAllListeningStats,
                                    onOpenArtist = viewModel::openArtistPage,
                                    onOpenWork = { workName, category ->
                                        if (category != null) {
                                            viewModel.openWorkPage(workName, category)
                                        } else {
                                            viewModel.openWorkByName(workName)
                                        }
                                    },
                                    savedScrollPositions = persistedUiState.scrollPositions,
                                    onSaveScroll = viewModel::saveScrollPosition
                                )
                            }

                            composable<SettingsRoute> {
                                val sleepConfig by viewModel.sleepConfig.collectAsStateWithLifecycle()
                                val persistedUiState by viewModel.persistedUiState.collectAsStateWithLifecycle()
                                val maintenanceStatus by viewModel.maintenanceStatus.collectAsStateWithLifecycle()
                                SettingsScreen(
                                    sleepConfig = sleepConfig,
                                    lyricsAppearance = persistedUiState.lyricsAppearance,
                                    savedScrollPositions = persistedUiState.scrollPositions,
                                    onSaveScroll = viewModel::saveScrollPosition,
                                    onUpdateLyricsAppearance = viewModel::updateLyricsAppearance,
                                    onSaveSleepSchedule = viewModel::updateSleepSchedule,
                                    onUpdatePreferences = viewModel::updatePreferences,
                                    onToggleLockScreenPlayer = viewModel::updateLockScreenPlayerEnabled,
                                    onPreviewLockScreenPlayer = {
                                        context.startActivity(
                                            Intent(context, LockScreenPlayerActivity::class.java)
                                        )
                                    },
                                    onOpenStatistics = {
                                        navController.navigate(StatisticsRoute) { launchSingleTop = true }
                                    },
                                    onRefreshWidget = viewModel::refreshWidget,
                                    onResetListeningStats = viewModel::resetAllListeningStats,
                                    maintenanceStatus = maintenanceStatus,
                                    onUpdateMaintenanceGuards = viewModel::updateMaintenanceGuards,
                                    onTriggerMaintenanceNowIfReady = viewModel::runNocturnalMaintenanceNowIfReady
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showConfirmImportZipDialog) {
        AlertDialog(
            onDismissRequest = { showConfirmImportZipDialog = false },
            title = { Text("Restaurer depuis un ZIP ?") },
            text = {
                Text(
                    "KotoNote va restaurer vos fiches Animes, Séries, Films, Artistes, playlists personnelles, paroles, pochettes locales et paramètres de veille, puis réassocier les fichiers audio correspondants."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showConfirmImportZipDialog = false
                        onImportAllFromZip()
                    },
                    modifier = Modifier.testTag("confirm_import_zip_btn")
                ) {
                    Text("Choisir un .zip")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showConfirmImportZipDialog = false },
                    modifier = Modifier.testTag("cancel_import_zip_btn")
                ) {
                    Text("Annuler")
                }
            }
        )
    }

    if (showGlobalSearchDialog) {
        val globalSearchQuery by viewModel.globalSearchQuery.collectAsStateWithLifecycle()
        val globalSearchResults by viewModel.globalSearchResults.collectAsStateWithLifecycle()
        GlobalSearchDialog(
            query = globalSearchQuery,
            results = globalSearchResults,
            onQueryChange = viewModel::setGlobalSearchQuery,
            onPlayTrack = { trackList, index ->
                showGlobalSearchDialog = false
                viewModel.playTracksAndSyncQueue(trackList, index)
            },
            onOpenIdentify = { track ->
                showGlobalSearchDialog = false
                navController.navigate(IdentificationRoute(trackId = track.id))
            },
            onOpenArtist = { artistName ->
                showGlobalSearchDialog = false
                viewModel.openArtistPage(artistName)
            },
            onOpenWork = { workName, category ->
                showGlobalSearchDialog = false
                viewModel.openWorkPage(workName, category)
            },
            onDismiss = { showGlobalSearchDialog = false }
        )
    }
}

@Composable
private fun MiniPlayerSection(
    track: TrackEntity,
    isPlaying: Boolean,
    shuffleEnabled: Boolean,
    repeatMode: Int,
    progressFlow: StateFlow<PlaybackProgressState>,
    onOpenPlayer: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onOpenQueue: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSeekBack10s: () -> Unit,
    onSeekForward10s: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit
) {
    val progress by progressFlow.collectAsStateWithLifecycle()
    MiniPlayerBar(
        track = track,
        isPlaying = isPlaying,
        positionMs = progress.positionMs,
        durationMs = progress.durationMs,
        onOpenPlayer = onOpenPlayer,
        onTogglePlayPause = onTogglePlayPause,
        onSkipNext = onSkipNext,
        onOpenQueue = onOpenQueue,
        onSkipPrevious = onSkipPrevious,
        shuffleEnabled = shuffleEnabled,
        repeatMode = repeatMode,
        onSeekBack10s = onSeekBack10s,
        onSeekForward10s = onSeekForward10s,
        onToggleShuffle = onToggleShuffle,
        onCycleRepeat = onCycleRepeat
    )
}

@Composable
private fun GlobalSearchDialog(
    query: String,
    results: GlobalSearchResults,
    onQueryChange: (String) -> Unit,
    onPlayTrack: (List<com.example.data.local.TrackEntity>, Int) -> Unit,
    onOpenIdentify: (com.example.data.local.TrackEntity) -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenWork: (String, WorkCategory) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Recherche globale") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("global_search_dialog"),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    placeholder = { Text("Fichier, titre, OP/ED/OST, artiste, animé, film, série…") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { onQueryChange("") }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Effacer")
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("global_search_input")
                )

                if (query.isBlank()) {
                    Text(
                        text = "Recherchez n'importe quel titre, fichier local, artiste, animé, film ou série depuis n'importe quelle page.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else if (results.isEmpty) {
                    Text(
                        text = "Aucun résultat pertinent pour « $query ».",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 380.dp),
                        contentPadding = PaddingValues(vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (results.artists.isNotEmpty()) {
                            item {
                                Text(
                                    text = "Artistes",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = VinylAmber,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            items(results.artists.size, key = { idx -> "gs_art_${results.artists[idx].artistName}" }) { idx ->
                                val artist = results.artists[idx]
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { onOpenArtist(artist.artistName) }
                                        .testTag("gs_artist_${artist.artistName}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(Icons.Rounded.Person, null, tint = VinylAmber)
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(artist.artistName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(
                                                "${artist.tracks.size} morceau(x) • ${artist.catalogTracks.size} titre(s) au catalogue",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (results.works.isNotEmpty()) {
                            item {
                                Text(
                                    text = "Animes, Séries & Films",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = StudioCyan,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            items(results.works.size, key = { idx -> "gs_work_${results.works[idx].workCategory.name}_${results.works[idx].animeTitle}" }) { idx ->
                                val work = results.works[idx]
                                val icon = when (work.workCategory) {
                                    WorkCategory.ANIME -> Icons.Rounded.AutoAwesome
                                    WorkCategory.SERIES -> Icons.Rounded.LiveTv
                                    WorkCategory.FILM -> Icons.Rounded.Movie
                                }
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { onOpenWork(work.animeTitle, work.workCategory) }
                                        .testTag("gs_work_${work.animeTitle}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(icon, null, tint = StudioCyan)
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(work.animeTitle, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(
                                                "${work.workCategory.singularFr} • ${work.totalCount} morceau(x)",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (results.tracks.isNotEmpty()) {
                            item {
                                Text(
                                    text = "Morceaux locaux",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            items(results.tracks.size, key = { idx -> "gs_trk_${results.tracks[idx].id}" }) { idx ->
                                val track = results.tracks[idx]
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { onPlayTrack(results.tracks, idx) }
                                        .testTag("gs_track_${track.id}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        TrackCoverArt(track = track, size = 38.dp, cornerRadius = 8.dp)
                                        Spacer(Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(track.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            val meta = listOfNotNull(
                                                track.artist.takeIf { it.isNotBlank() },
                                                track.animeTitle ?: track.ostWorkTitle,
                                                track.fileName.takeIf { !it.equals(track.title, ignoreCase = true) }
                                            ).joinToString(" • ")
                                            Text(
                                                text = meta.ifBlank { track.fileName },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        IconButton(onClick = { onOpenIdentify(track) }) {
                                            Icon(Icons.Rounded.Edit, contentDescription = "Modifier")
                                        }
                                    }
                                }
                            }
                        }

                        if (results.catalogItems.isNotEmpty()) {
                            item {
                                Text(
                                    text = "Catalogue (OP / ED / OST / Discographies)",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = OstCoral,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            items(results.catalogItems.size, key = { idx -> "gs_cat_${results.catalogItems[idx].id}" }) { idx ->
                                val item = results.catalogItems[idx]
                                val role = when (item.themeType) {
                                    AnimeThemeType.OPENING -> item.themeNumber?.let { "OP$it" } ?: "OP"
                                    AnimeThemeType.ENDING -> item.themeNumber?.let { "ED$it" } ?: "ED"
                                    AnimeThemeType.INSERT_SONG -> "Insert"
                                    AnimeThemeType.OST -> "OST"
                                    null -> if (item.ownerType == CatalogOwnerType.ARTIST) "Titre" else "OST"
                                }
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            when (item.ownerType) {
                                                CatalogOwnerType.ARTIST -> onOpenArtist(item.ownerDisplayName)
                                                CatalogOwnerType.ANIME -> onOpenWork(item.ownerDisplayName, WorkCategory.ANIME)
                                                CatalogOwnerType.SERIES -> onOpenWork(item.ownerDisplayName, WorkCategory.SERIES)
                                                CatalogOwnerType.FILM -> onOpenWork(item.ownerDisplayName, WorkCategory.FILM)
                                            }
                                        }
                                        .testTag("gs_catalog_${item.id}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(Icons.Rounded.MusicNote, null, tint = OstCoral, modifier = Modifier.size(18.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("[$role] ${item.title}", style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(
                                                text = listOfNotNull(
                                                    item.ownerDisplayName,
                                                    item.artistCredit.takeIf { it.isNotBlank() }
                                                ).joinToString(" • "),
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
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("global_search_close_btn")
            ) {
                Text("Fermer")
            }
        }
    )
}

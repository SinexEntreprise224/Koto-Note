package com.example.ui.navigation

import androidx.compose.animation.core.tween
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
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
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Storage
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
import androidx.compose.material3.NavigationDrawerItemDefaults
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
import com.example.ui.screens.HomeScreen
import com.example.ui.components.PageHeader
import com.example.ui.components.NocturneTopBar
import com.example.ui.components.NocturneNavItem
import com.example.ui.components.NocturneBottomBar
import androidx.compose.ui.unit.sp
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Home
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
import com.example.ui.screens.PlayerScreen
import com.example.ui.screens.QueueScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SourcesScreen
import com.example.ui.screens.StatisticsScreen
import com.example.ui.screens.DiscoverScreen
import com.example.ui.screens.StorageScreen
import com.example.ui.theme.OstCoral
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.VinylAmber
import com.example.ui.viewmodel.GlobalSearchResults
import com.example.ui.viewmodel.KotoNoteViewModel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable object HomeRoute
@Serializable object LibraryRoute
@Serializable data class IdentificationRoute(val trackId: Long = -1L)
@Serializable object PlayerRoute
@Serializable object QueueRoute
@Serializable object DuplicatesRoute
@Serializable object SourcesRoute
@Serializable object SettingsRoute
@Serializable object StatisticsRoute
@Serializable object DiscoverRoute
@Serializable object StorageRoute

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
    val isHome = currentDest == null || currentDest.hasRoute<HomeRoute>()
    val isLibraryRoot = currentDest?.hasRoute<LibraryRoute>() == true
    val isQueueTab = currentDest?.hasRoute<QueueRoute>() == true
    val scope = rememberCoroutineScope()
    val drawerState = androidx.compose.material3.rememberDrawerState(androidx.compose.material3.DrawerValue.Closed)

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
            navController.navigate(LibraryRoute) {
                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                launchSingleTop = true
            }
        }
    }

    val drawerItems = listOf(
        NavEntryItem("Identifier", Icons.Rounded.AutoAwesome, IdentificationRoute(), "drawer_identification"),
        NavEntryItem("Doublons d'artistes", Icons.Rounded.ContentCopy, DuplicatesRoute, "drawer_duplicates"),
        NavEntryItem("Découverte", Icons.Rounded.Explore, DiscoverRoute, "drawer_discover"),
        NavEntryItem("Statistiques", Icons.Rounded.BarChart, StatisticsRoute, "drawer_stats"),
        NavEntryItem("Stockage & corbeille", Icons.Rounded.Storage, StorageRoute, "drawer_storage"),
        NavEntryItem("Sources et dossiers", Icons.Rounded.FolderOpen, SourcesRoute, "drawer_sources"),
        NavEntryItem("Paramètres & Veille", Icons.Rounded.Settings, SettingsRoute, "drawer_settings")
    )

    fun isRouteSelected(route: Any): Boolean = when (route) {
        is LibraryRoute -> isLibraryRoot
        is HomeRoute -> isHome
        is IdentificationRoute -> currentDest?.hasRoute<IdentificationRoute>() == true
        is QueueRoute -> currentDest?.hasRoute<QueueRoute>() == true
        is DuplicatesRoute -> currentDest?.hasRoute<DuplicatesRoute>() == true
        is StatisticsRoute -> currentDest?.hasRoute<StatisticsRoute>() == true
        is DiscoverRoute -> currentDest?.hasRoute<DiscoverRoute>() == true
        is StorageRoute -> currentDest?.hasRoute<StorageRoute>() == true
        is SourcesRoute -> currentDest?.hasRoute<SourcesRoute>() == true
        is SettingsRoute -> currentDest?.hasRoute<SettingsRoute>() == true
        else -> false
    }

    fun navigateFromDrawer(route: Any) {
        if (route is HomeRoute) {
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
        isHome -> "Accueil"
        isLibraryRoot -> "Bibliothèque"
        currentDest.hasRoute<IdentificationRoute>() -> "Identification"
        currentDest.hasRoute<QueueRoute>() -> "File d'attente"
        currentDest.hasRoute<DuplicatesRoute>() -> "Doublons d'artistes"
        currentDest.hasRoute<StatisticsRoute>() -> "Statistiques"
        currentDest.hasRoute<DiscoverRoute>() -> "Découverte"
        currentDest.hasRoute<StorageRoute>() -> "Stockage & corbeille"
        currentDest.hasRoute<SourcesRoute>() -> "Sources et dossiers"
        currentDest.hasRoute<SettingsRoute>() -> "Paramètres"
        else -> "Bibliothèque"
    }

    Box(modifier = Modifier.fillMaxSize()) {
        androidx.compose.material3.ModalNavigationDrawer(
            drawerState = drawerState,
            gesturesEnabled = isHome || isLibraryRoot || isQueueTab || drawerState.isOpen,
            drawerContent = {
                androidx.compose.material3.ModalDrawerSheet(
                    drawerContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                    modifier = Modifier.testTag("app_drawer")
                ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp)
                    .padding(bottom = 24.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    com.example.ui.components.NocturneLogo(size = 44.dp)
                    Spacer(Modifier.width(14.dp))
                    Text(
                        "Anime Music",
                        fontFamily = com.example.ui.theme.SoraFontFamily,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                        fontSize = 24.sp
                    )
                }
                MoreSheetRow(Icons.Rounded.Home, "Accueil", 0, isHome, "drawer_home") {
                    scope.launch { drawerState.close() }; navigateFromDrawer(HomeRoute)
                }
                MoreSheetRow(Icons.Rounded.LibraryMusic, "Bibliothèque", 0, isLibraryRoot, "drawer_library") {
                    scope.launch { drawerState.close() }; navigateFromDrawer(LibraryRoute)
                }
                MoreSheetRow(Icons.AutoMirrored.Rounded.QueueMusic, "File d'attente", queueSize, isQueueTab, "drawer_queue") {
                    scope.launch { drawerState.close() }; navigateFromDrawer(QueueRoute)
                }
                MoreSheetRow(Icons.Rounded.Search, "Recherche", 0, false, "drawer_search") {
                    scope.launch { drawerState.close() }; showGlobalSearchDialog = true
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                drawerItems.forEach { item ->
                    MoreSheetRow(
                        icon = item.icon,
                        label = item.label,
                        badge = when {
                            item.route is IdentificationRoute && reviewCount > 0 -> reviewCount
                            item.route is QueueRoute && queueSize > 0 -> queueSize
                            else -> 0
                        },
                        selected = isRouteSelected(item.route),
                        tag = item.tag,
                        onClick = {
                            scope.launch { drawerState.close() }
                            navigateFromDrawer(item.route)
                        }
                    )
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                MoreSheetRow(
                    icon = Icons.Rounded.Archive,
                    label = if (isExportingBackup) "Export en cours..." else "Exporter (.zip)",
                    badge = 0,
                    selected = false,
                    tag = "drawer_export_zip",
                    onClick = {
                        if (!isExportingBackup) {
                            scope.launch { drawerState.close() }
                            onExportAllToZip()
                        }
                    }
                )
                MoreSheetRow(
                    icon = Icons.Rounded.Restore,
                    label = if (isImportingBackup) "Restauration en cours..." else "Importer / Restaurer (.zip)",
                    badge = 0,
                    selected = false,
                    tag = "drawer_import_zip",
                    onClick = {
                        if (!isImportingBackup) {
                            scope.launch { drawerState.close() }
                            showConfirmImportZipDialog = true
                        }
                    }
                )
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
                            shape = RoundedCornerShape(20.dp)
                        )
                    }
                },
                topBar = {
                    if (!isPlayerFullScreen) {
                        NocturneTopBar(
                            showBack = !(isHome || isLibraryRoot || isQueueTab),
                            onBack = { navController.popBackStack() },
                            title = if (isHome || isLibraryRoot || isQueueTab) "Anime Music" else currentTitle,
                            onMenu = { scope.launch { drawerState.open() } },
                            onSearch = { showGlobalSearchDialog = true }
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
                        pageHeaderFor(currentDest)?.let { (title, subtitle) ->
                            PageHeader(title = title, subtitle = subtitle)
                        }
                        NavHost(
                            navController = navController,
                            startDestination = HomeRoute,
                            modifier = Modifier.weight(1f),
                            // Transitions courtes : fondu + léger glissement (peu coûteux, rien de bloquant)
                            enterTransition = { fadeIn(tween(220)) + slideInHorizontally(tween(260)) { it / 14 } },
                            exitTransition = { fadeOut(tween(140)) },
                            popEnterTransition = { fadeIn(tween(220)) + slideInHorizontally(tween(260)) { -it / 14 } },
                            popExitTransition = { fadeOut(tween(140)) + slideOutHorizontally(tween(220)) { it / 14 } }
                        ) {
                            composable<HomeRoute> {
                                val allTracks by viewModel.allTracks.collectAsStateWithLifecycle()
                                HomeScreen(
                                    tracks = allTracks,
                                    reviewCount = reviewCount,
                                    onPlayTracks = viewModel::playTracksAndSyncQueue,
                                    onOpenLibrary = { navigateFromDrawer(LibraryRoute) },
                                    onOpenIdentify = { navigateFromDrawer(IdentificationRoute()) },
                                    onOpenDiscover = { navigateFromDrawer(DiscoverRoute) }
                                )
                            }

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
                                val playerUpNext by viewModel.upNext.collectAsStateWithLifecycle()
                                PlayerScreen(
                                    playback = playback,
                                    progressFlow = viewModel.playbackProgressState,
                                    isFavorite = playback.currentTrack?.id in favoriteTrackIds,
                                    selectedTab = persistedUiState.playerSelectedTab,
                                    onSelectTab = viewModel::setPlayerSelectedTab,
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
                                    upNext = playerUpNext,
                                    onPlayUpNext = viewModel.playerController::playUpNext,
                                    onRemoveUpNext = viewModel.playerController::removeUpNext,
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
                                val allProbableDuplicates by viewModel.allProbableEntityDuplicates.collectAsStateWithLifecycle()
                                val isAnalyzingDuplicates by viewModel.isAnalyzingDuplicates.collectAsStateWithLifecycle()
                                DuplicatesScreen(
                                    probableArtistDuplicates = allProbableDuplicates,
                                    isAnalyzing = isAnalyzingDuplicates,
                                    onAnalyze = viewModel::analyzeDuplicates,
                                    onDismissProbableDuplicate = viewModel::dismissProbableDuplicate,
                                    onMergeProbableDuplicate = viewModel::mergeProbableDuplicate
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

                            composable<DiscoverRoute> {
                                val allTracks by viewModel.allTracks.collectAsStateWithLifecycle()
                                DiscoverScreen(
                                    tracks = allTracks,
                                    onPlayTracks = viewModel::playTracksAndSyncQueue
                                )
                            }

                            composable<StorageRoute> {
                                val allTracks by viewModel.allTracks.collectAsStateWithLifecycle()
                                val excludedTracks by viewModel.excludedTracks.collectAsStateWithLifecycle()
                                StorageScreen(
                                    tracks = allTracks,
                                    excludedTracks = excludedTracks,
                                    onRestoreExcludedTrack = viewModel::restoreExcludedTrack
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
                                    savedScrollPositions = persistedUiState.scrollPositions,
                                    onSaveScroll = viewModel::saveScrollPosition,
                                    onSaveSleepSchedule = viewModel::updateSleepSchedule,
                                    onToggleLockScreenPlayer = viewModel::updateLockScreenPlayerEnabled,
                                    onPreviewLockScreenPlayer = {
                                        context.startActivity(
                                            Intent(context, com.example.ui.screens.LockScreenPlayerActivity::class.java)
                                        )
                                    },
                                    onUpdatePreferences = viewModel::updatePreferences,
                                    onOpenStatistics = {
                                        navController.navigate(StatisticsRoute) { launchSingleTop = true }
                                    },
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
    }

    if (showConfirmImportZipDialog) {
        AlertDialog(
            onDismissRequest = { showConfirmImportZipDialog = false },
            title = { Text("Restaurer depuis un ZIP ?") },
            text = {
                Text(
                    "Anime Music va restaurer vos fiches Animes, Séries, Films, Artistes, playlists personnelles, paroles, pochettes locales et paramètres de veille, puis réassocier les fichiers audio correspondants."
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

/** Titre + sous-titre de page (style Downtify) pour les écrans secondaires ; null = l'écran gère son propre en-tête. */
private fun pageHeaderFor(dest: androidx.navigation.NavDestination?): Pair<String, String>? = when {
    dest == null -> null
    dest.hasRoute<QueueRoute>() -> "File d'attente" to "Ce qui sera lu ensuite."
    dest.hasRoute<DuplicatesRoute>() -> "Doublons d'artistes" to "Des artistes qui semblent être les mêmes."
    dest.hasRoute<StatisticsRoute>() -> "Statistiques" to "Ce que tu écoutes et ce que tu possèdes."
    dest.hasRoute<DiscoverRoute>() -> "Découverte" to "Des morceaux proches de ce que tu écoutes."
    dest.hasRoute<StorageRoute>() -> "Stockage & corbeille" to "Taille de la bibliothèque, répartition et corbeille."
    dest.hasRoute<SourcesRoute>() -> "Sources et dossiers" to "Les dossiers analysés par l'app."
    dest.hasRoute<SettingsRoute>() -> "Réglages" to "Apparence, veille et reconnaissance en arrière-plan."
    else -> null
}

@Composable
private fun MoreSheetRow(
    icon: ImageVector,
    label: String,
    badge: Int,
    selected: Boolean,
    tag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) MaterialTheme.colorScheme.primaryContainer else androidx.compose.ui.graphics.Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 14.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            icon, null,
            tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(16.dp))
        Text(
            label,
            style = MaterialTheme.typography.titleMedium,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        if (badge > 0) {
            Badge(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary) {
                Text(badge.toString())
            }
        }
        Spacer(Modifier.width(6.dp))
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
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

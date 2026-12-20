package com.example

import android.app.Application
import android.graphics.Bitmap
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.example.data.KotoNoteRepository
import com.example.data.backup.KotoNoteBackupExporter
import com.example.data.backup.KotoNoteBackupImporter
import com.example.data.library.AudioFileStorageManager
import com.example.data.library.LocalLibraryScanner
import com.example.data.local.KotoNoteDatabase
import com.example.data.metadata.AudioMetadataEngine
import com.example.data.preferences.AppPreferencesDataStore
import com.example.data.preferences.SleepScheduleDataStore
import com.example.data.recognition.CatalogMatchingEngine
import com.example.data.recognition.RecognitionEngine
import com.example.player.PlayerController
import com.example.widget.WidgetSyncManager
import com.example.worker.AppLifecycleMonitor
import com.example.worker.AndroidDeviceStateProvider
import com.example.worker.DeviceMaintenanceGuard
import com.example.worker.MaintenanceCoordinator
import com.example.worker.SleepScanScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class KotoNoteApp : Application(), ImageLoaderFactory {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val lifecycleMonitor by lazy { AppLifecycleMonitor() }
    val database by lazy { KotoNoteDatabase.getInstance(this) }
    val metadataEngine by lazy { AudioMetadataEngine(this) }
    val scanner by lazy { LocalLibraryScanner(this, database.dao(), metadataEngine) }
    val recognitionEngine by lazy {
        RecognitionEngine(
            context = this,
            metadataEngine = metadataEngine,
            registeredWorkNamesProvider = {
                buildSet {
                    val dao = database.dao()
                    dao.getAnimeProfilesOnce().forEach { add(it.displayName) }
                    dao.getAllActiveTracksOnce().forEach { t ->
                        t.animeTitle?.takeIf { it.isNotBlank() }?.let(::add)
                        t.ostWorkTitle?.takeIf { it.isNotBlank() }?.let(::add)
                    }
                }
            }
        )
    }
    val catalogMatchingEngine by lazy { CatalogMatchingEngine(recognitionEngine) }
    val storageManager by lazy { AudioFileStorageManager(this, database.dao()) }
    val sleepDataStore by lazy { SleepScheduleDataStore(this) }
    val appPreferencesDataStore by lazy { AppPreferencesDataStore(this) }
    val backupExporter by lazy { KotoNoteBackupExporter(this, database, database.dao(), sleepDataStore, appPreferencesDataStore) }
    val backupImporter by lazy { KotoNoteBackupImporter(this, database.dao(), sleepDataStore, appPreferencesDataStore) }

    val repository by lazy {
        KotoNoteRepository(
            context = this,
            dao = database.dao(),
            metadataEngine = metadataEngine,
            scanner = scanner,
            recognitionEngine = recognitionEngine,
            catalogMatchingEngine = catalogMatchingEngine,
            storageManager = storageManager,
            sleepDataStore = sleepDataStore,
            backupExporter = backupExporter,
            backupImporter = backupImporter
        )
    }

    val deviceGuard by lazy {
        DeviceMaintenanceGuard(
            lifecycleMonitor = lifecycleMonitor,
            stateProvider = AndroidDeviceStateProvider(this)
        )
    }

    val maintenanceCoordinator by lazy {
        MaintenanceCoordinator(
            context = this,
            dao = database.dao(),
            repository = repository,
            lifecycleMonitor = lifecycleMonitor,
            guard = deviceGuard
        )
    }

    val playerController by lazy {
        PlayerController(this).apply {
            onTrackEffectivePlay = { trackId ->
                appScope.launch {
                    runCatching { repository.recordTrackPlay(trackId) }
                }
            }
            onTrackListeningProgress = { trackId, deltaMs ->
                appScope.launch {
                    runCatching { repository.addListeningDuration(trackId, deltaMs) }
                }
            }
            onPlaybackStateSnapshotChanged = { _ ->
                appScope.launch {
                    runCatching { WidgetSyncManager.syncFromApp(this@KotoNoteApp) }
                }
            }
            onPersistPlaybackPrefs = { shuffle, repeat, speed, trackId, posMs ->
                appScope.launch {
                    runCatching {
                        appPreferencesDataStore.updatePlaybackState(
                            shuffleEnabled = shuffle,
                            repeatMode = repeat,
                            playbackSpeed = speed,
                            lastTrackId = trackId,
                            lastPositionMs = posMs
                        )
                    }
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        com.example.data.remote.NetworkModule.init(cacheDir)
        registerActivityLifecycleCallbacks(lifecycleMonitor)
        com.example.worker.MaintenanceTriggerReceiver.register(this)
        lifecycleMonitor.registerOnEnterForeground {
            maintenanceCoordinator.suspendImmediatelyForForeground()
        }
        lifecycleMonitor.registerOnEnterBackground {
            runCatching { playerController.flushPlaybackPersistence() }
            appScope.launch {
                runCatching { maintenanceCoordinator.refreshStatusSnapshot() }
            }
        }
        appScope.launch {
            runCatching { scanner.ensureDefaultFolderRules() }
            runCatching {
                val config = sleepDataStore.getCurrent()
                SleepScanScheduler.applySchedule(this@KotoNoteApp, config)
            }
            runCatching { maintenanceCoordinator.refreshStatusSnapshot() }
            runCatching { WidgetSyncManager.syncFromApp(this@KotoNoteApp) }
        }
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.20)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("coil_artwork_cache"))
                    .maxSizeBytes(48L * 1024L * 1024L)
                    .build()
            }
            .bitmapConfig(Bitmap.Config.RGB_565)
            .respectCacheHeaders(false)
            .crossfade(false)
            .build()
    }
}

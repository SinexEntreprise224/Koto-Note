package com.example

import android.app.Application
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
import com.example.worker.SleepScanScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class KotoNoteApp : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val database by lazy { KotoNoteDatabase.getInstance(this) }
    val metadataEngine by lazy { AudioMetadataEngine(this) }
    val scanner by lazy { LocalLibraryScanner(this, database.dao(), metadataEngine) }
    val recognitionEngine by lazy { RecognitionEngine(this, metadataEngine) }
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
        appScope.launch {
            runCatching { scanner.ensureDefaultFolderRules() }
            runCatching {
                val config = sleepDataStore.getCurrent()
                SleepScanScheduler.applySchedule(this@KotoNoteApp, config)
            }
            runCatching { WidgetSyncManager.syncFromApp(this@KotoNoteApp) }
        }
    }
}

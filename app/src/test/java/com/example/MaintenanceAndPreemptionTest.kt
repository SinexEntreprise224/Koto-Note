package com.example

import android.content.Context
import android.os.PowerManager
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.KotoNoteRepository
import com.example.data.library.AudioFileStorageManager
import com.example.data.library.LocalLibraryScanner
import com.example.data.local.CatalogTrackEntity
import com.example.data.local.KotoNoteDatabase
import com.example.data.local.MaintenanceCheckpointEntity
import com.example.data.local.TrackEntity
import com.example.data.metadata.AudioMetadataEngine
import com.example.data.preferences.SleepScheduleDataStore
import com.example.data.recognition.CatalogMatchingEngine
import com.example.data.recognition.RecognitionEngine
import com.example.domain.model.AnimeThemeType
import com.example.domain.model.CatalogOwnerType
import com.example.domain.model.ConfidenceStatus
import com.example.domain.model.MaintenancePhase
import com.example.domain.model.ManualLockField
import com.example.domain.model.RecognitionMode
import com.example.domain.model.SleepScheduleConfig
import com.example.domain.model.WorkCategory
import com.example.worker.AppLifecycleMonitor
import com.example.worker.DeviceHealthSnapshot
import com.example.worker.DeviceMaintenanceGuard
import com.example.worker.DeviceStateProvider
import com.example.worker.MaintenanceCoordinator
import com.example.worker.SleepWindowCalculator
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MaintenanceAndPreemptionTest {

    private class FakeDeviceStateProvider(
        var snapshot: DeviceHealthSnapshot,
        var onCapture: ((Int) -> Unit)? = null
    ) : DeviceStateProvider {
        var calls: Int = 0
            private set

        override fun captureSnapshot(): DeviceHealthSnapshot {
            calls++
            onCapture?.invoke(calls)
            return snapshot
        }
    }

    private fun healthyNightSnapshot(
        hour: Int = 1,
        minute: Int = 30,
        isCharging: Boolean = true,
        batteryPercent: Int = 85,
        batteryTempTenthsC: Int = 290,
        thermalStatus: Int = PowerManager.THERMAL_STATUS_NONE,
        isNetworkConnected: Boolean = true,
        isUnmeteredWifi: Boolean = true
    ) = DeviceHealthSnapshot(
        isCharging = isCharging,
        batteryPercent = batteryPercent,
        batteryTempTenthsC = batteryTempTenthsC,
        thermalStatus = thermalStatus,
        isNetworkConnected = isNetworkConnected,
        isUnmeteredWifi = isUnmeteredWifi,
        currentHour = hour,
        currentMinute = minute
    )

    private fun baseConfig(
        enabled: Boolean = true,
        requireCharging: Boolean = true,
        requireWifi: Boolean = true,
        respectThermalGuard: Boolean = true,
        minBatteryPercent: Int = 20
    ) = SleepScheduleConfig(
        enabled = enabled,
        startHour = 23,
        startMinute = 0,
        endHour = 7,
        endMinute = 0,
        requireWifi = requireWifi,
        requireCharging = requireCharging,
        respectThermalGuard = respectThermalGuard,
        minBatteryPercent = minBatteryPercent
    )

    @Test
    fun `device maintenance guard enforces foreground, sleep window, charging, battery, thermal, and wifi rules`() {
        val lifecycle = AppLifecycleMonitor().apply { setForegroundForTest(false) }
        val provider = FakeDeviceStateProvider(healthyNightSnapshot())
        val guard = DeviceMaintenanceGuard(lifecycle, provider)

        // All conditions valid at 01:30
        assertTrue(guard.evaluate(baseConfig(), requireNetworkForStep = true).canRun)

        // Midnight-wrapping window check (23:15 in window, 14:00 outside)
        assertTrue(SleepWindowCalculator.isWithinSleepWindow(23, 15, 23, 0, 7, 0))
        assertTrue(SleepWindowCalculator.isWithinSleepWindow(6, 59, 23, 0, 7, 0))
        assertFalse(SleepWindowCalculator.isWithinSleepWindow(14, 0, 23, 0, 7, 0))

        // 1. Blocked if disabled
        assertFalse(guard.evaluate(baseConfig(enabled = false)).canRun)

        // 2. Blocked when app is in foreground
        lifecycle.setForegroundForTest(true)
        val fgRes = guard.evaluate(baseConfig())
        assertFalse(fgRes.canRun)
        assertTrue(fgRes.blockReason?.contains("premier", ignoreCase = true) == true ||
            fgRes.blockReason?.contains("utilisation", ignoreCase = true) == true)
        lifecycle.setForegroundForTest(false)

        // 3. Blocked outside nocturnal window
        provider.snapshot = healthyNightSnapshot(hour = 14, minute = 0)
        assertFalse(guard.evaluate(baseConfig()).canRun)

        // 4. Blocked when not charging (if requireCharging = true)
        provider.snapshot = healthyNightSnapshot(isCharging = false, batteryPercent = 90)
        assertFalse(guard.evaluate(baseConfig(requireCharging = true)).canRun)

        // 5. Blocked when battery < minBatteryPercent (and not charging)
        provider.snapshot = healthyNightSnapshot(isCharging = false, batteryPercent = 15)
        assertFalse(guard.evaluate(baseConfig(requireCharging = false, minBatteryPercent = 20)).canRun)

        // 6. Blocked on elevated battery temperature (>= 42.0C) or severe thermal status
        provider.snapshot = healthyNightSnapshot(batteryTempTenthsC = 435)
        assertFalse(guard.evaluate(baseConfig(respectThermalGuard = true)).canRun)
        provider.snapshot = healthyNightSnapshot(thermalStatus = PowerManager.THERMAL_STATUS_SEVERE)
        assertFalse(guard.evaluate(baseConfig(respectThermalGuard = true)).canRun)

        // 7. Blocked on metered connection when requireWifi = true for network step
        provider.snapshot = healthyNightSnapshot(isNetworkConnected = true, isUnmeteredWifi = false)
        assertTrue(guard.evaluate(baseConfig(requireWifi = true), requireNetworkForStep = false).canRun)
        assertFalse(guard.evaluate(baseConfig(requireWifi = true), requireNetworkForStep = true).canRun)
    }

    @Test
    fun `maintenance coordinator suspends immediately on foreground, saves checkpoint, and resumes cleanly`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, KotoNoteDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val dao = db.dao()
            val sleepStore = SleepScheduleDataStore(context)
            sleepStore.updateSleepSchedule(
                enabled = true,
                startHour = 23,
                startMinute = 0,
                endHour = 7,
                endMinute = 0,
                requireWifi = false,
                requireCharging = true
            )
            sleepStore.updatePreferences(autoWriteTags = false, defaultMode = RecognitionMode.CLASSIC_MUSIC)

            val metadataEngine = AudioMetadataEngine(context)
            val scanner = LocalLibraryScanner(context, dao, metadataEngine)
            val recognitionEngine = RecognitionEngine(context, metadataEngine)
            val catalogEngine = CatalogMatchingEngine(recognitionEngine)
            val storageManager = AudioFileStorageManager(context, dao)
            val repository = KotoNoteRepository(
                context = context,
                dao = dao,
                metadataEngine = metadataEngine,
                scanner = scanner,
                recognitionEngine = recognitionEngine,
                catalogMatchingEngine = catalogEngine,
                storageManager = storageManager,
                sleepDataStore = sleepStore
            )

            // Seed library tracks and a dangling catalog match (pointing to a non-existent track id 9999)
            val trackId = dao.insertTrack(
                TrackEntity(
                    contentUri = "content://kotonote.test/audio/701",
                    filePath = "/storage/emulated/0/Music/Naruto Shippuden - OP 20 - Silhouette.mp3",
                    fileName = "Naruto Shippuden - OP 20 - Silhouette.mp3",
                    folderPath = "/storage/emulated/0/Music",
                    sizeBytes = 3_500_000L,
                    dateModifiedSec = 100L,
                    format = "MP3",
                    mimeType = "audio/mpeg",
                    title = "Silhouette",
                    artist = "KANA-BOON",
                    artworkLocalPath = "/nonexistent/stale/cover.jpg",
                    lastAnalyzedAt = System.currentTimeMillis(),
                    syncedLyricsLrc = "[00:05.00]Isse no se"
                )
            )
            dao.upsertCatalogTracks(
                listOf(
                    CatalogTrackEntity(
                        ownerType = CatalogOwnerType.ARTIST,
                        ownerKey = "kana-boon",
                        ownerDisplayName = "KANA-BOON",
                        title = "Unmatched Missing Song",
                        normalizedTitle = "unmatched missing song",
                        matchedTrackId = 9999L,
                        matchScore = 95,
                        isManualMatch = true
                    )
                )
            )
            val staleCatId = dao.getAllCatalogTracksOnce().first().id

            val lifecycle = AppLifecycleMonitor().apply { setForegroundForTest(false) }
            val provider = FakeDeviceStateProvider(healthyNightSnapshot())
            // Deterministically simulate user opening the app mid-run during Phase 2/3
            provider.onCapture = { count ->
                if (count >= 4) {
                    lifecycle.setForegroundForTest(true)
                }
            }
            val guard = DeviceMaintenanceGuard(lifecycle, provider)
            val coordinator = MaintenanceCoordinator(context, dao, repository, lifecycle, guard)

            val interrupted = coordinator.runMaintenanceCycle("TEST_INTERRUPTED")
            assertTrue("Expected cycle to suspend immediately on foreground entry", interrupted.suspended)
            assertFalse(interrupted.completed)

            val savedCp = dao.getMaintenanceCheckpointOnce()
            assertNotNull(savedCp)
            assertTrue(
                "Checkpoint should persist non-COMPLETED phase when interrupted, got ${savedCp?.activePhase}",
                savedCp!!.activePhase != MaintenancePhase.COMPLETED.name &&
                    savedCp.activePhase != MaintenancePhase.IDLE.name
            )

            // Crucial priority rule: manual edits & associations remain 100% unblocked while maintenance is suspended!
            val track = dao.getTrackById(trackId)!!
            val edited = repository.confirmAndSaveTrackEdit(
                edited = track.copy(title = "Silhouette (Manual Priority)", animeTitle = "Naruto Shippuden", animeThemeType = AnimeThemeType.OPENING, animeThemeNumber = 16),
                writeToFile = false
            )
            assertEquals("Silhouette (Manual Priority)", edited.title)
            assertEquals(ConfidenceStatus.CONFIRMED_USER, edited.confidenceStatus)
            assertTrue(edited.manualOverrideFields.contains(ManualLockField.TITLE.name))

            val assigned = repository.assignTrackToWork(
                track = edited,
                workName = "Naruto Shippuden",
                role = AnimeThemeType.OPENING,
                themeNumber = 16,
                workCategory = WorkCategory.ANIME
            )
            assertEquals(16, assigned.animeThemeNumber)

            // User closes the app -> next nocturnal cycle resumes from checkpoint & completes consistency cleanup
            provider.onCapture = null
            lifecycle.setForegroundForTest(false)
            val resumed = coordinator.runMaintenanceCycle("TEST_RESUMED")
            assertTrue("Expected resumed nocturnal cycle to complete", resumed.completed)
            assertFalse(resumed.suspended)
            assertEquals(MaintenancePhase.COMPLETED, resumed.lastPhase)

            // Verify Phase 6 cleaned stale artwork path & dangling catalog reference
            val postTrack = dao.getTrackById(trackId)!!
            assertEquals(null, postTrack.artworkLocalPath)
            val postCat = dao.getCatalogTrackById(staleCatId)!!
            assertEquals(null, postCat.matchedTrackId)

            val finalCp = dao.getMaintenanceCheckpointOnce()!!
            assertEquals(MaintenancePhase.COMPLETED.name, finalCp.activePhase)
            assertTrue(finalCp.lastCompletedAt > 0L)
        } finally {
            db.close()
        }
    }

    @Test
    fun `checkpoint persists across interrupted phase cursor without resetting completed work`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, KotoNoteDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val dao = db.dao()
            dao.upsertMaintenanceCheckpoint(
                MaintenanceCheckpointEntity(
                    activePhase = MaintenancePhase.CONSISTENCY_STATS_AND_TAGS.name,
                    phaseCursor = 0L,
                    processedInRun = 7,
                    cycleId = 12345L,
                    statusMessage = "Suspendue : retour utilisateur"
                )
            )
            val sleepStore = SleepScheduleDataStore(context)
            sleepStore.updateSleepSchedule(true, 23, 0, 7, 0, requireWifi = false, requireCharging = true)
            sleepStore.updatePreferences(autoWriteTags = false, defaultMode = RecognitionMode.CLASSIC_MUSIC)

            val metadataEngine = AudioMetadataEngine(context)
            val recognitionEngine = RecognitionEngine(context, metadataEngine)
            val repository = KotoNoteRepository(
                context = context,
                dao = dao,
                metadataEngine = metadataEngine,
                scanner = LocalLibraryScanner(context, dao, metadataEngine),
                recognitionEngine = recognitionEngine,
                catalogMatchingEngine = CatalogMatchingEngine(recognitionEngine),
                storageManager = AudioFileStorageManager(context, dao),
                sleepDataStore = sleepStore
            )

            val lifecycle = AppLifecycleMonitor().apply { setForegroundForTest(false) }
            val provider = FakeDeviceStateProvider(healthyNightSnapshot())
            val coordinator = MaintenanceCoordinator(
                context = context,
                dao = dao,
                repository = repository,
                lifecycleMonitor = lifecycle,
                guard = DeviceMaintenanceGuard(lifecycle, provider)
            )

            val outcome = coordinator.runMaintenanceCycle("RESUME_PHASE_6")
            assertTrue(outcome.completed)
            // Carried over processed count from checkpoint rather than starting over at 0
            assertTrue(outcome.processedItems >= 7)
            assertEquals(MaintenancePhase.COMPLETED, outcome.lastPhase)
        } finally {
            db.close()
        }
    }
}

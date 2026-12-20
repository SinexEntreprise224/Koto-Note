package com.example

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.work.NetworkType
import com.example.data.KotoNoteRepository
import com.example.data.library.AudioFileStorageManager
import com.example.data.library.LocalLibraryScanner
import com.example.data.local.AnimeProfileEntity
import com.example.data.local.ArtistProfileEntity
import com.example.data.local.CatalogTrackEntity
import com.example.data.local.KotoNoteDatabase
import com.example.data.local.TrackEntity
import com.example.data.lyrics.SyncedLyricsCodec
import com.example.data.metadata.AudioMetadataEngine
import com.example.data.preferences.SleepScheduleDataStore
import com.example.data.recognition.AnimeArtistExclusionTracker
import com.example.data.recognition.CatalogMatchingEngine
import com.example.data.recognition.LocalConflictTrackers
import com.example.data.recognition.RecognitionEngine
import com.example.data.recognition.SourceFieldCategory
import com.example.data.recognition.SourceRotationCodec
import com.example.domain.model.AnimeThemeType
import com.example.domain.model.CatalogOwnerType
import com.example.domain.model.ConfidenceStatus
import com.example.domain.model.ManualLockField
import com.example.domain.model.RecognitionMode
import com.example.domain.model.SleepScheduleConfig
import com.example.domain.model.WorkCategory
import com.example.ui.screens.IdentificationScreen
import com.example.worker.MaintenanceTriggerReceiver
import com.example.worker.SleepScanScheduler
import com.example.worker.SleepWindowCalculator
import kotlinx.coroutines.runBlocking
import java.util.concurrent.atomic.AtomicLong
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TrackersSourceRotationAndBackgroundTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val uriCounter = AtomicLong(1000L)

    private fun buildTrack(
        id: Long = 1L,
        title: String = "Gurenge",
        artist: String = "LiSA",
        fileName: String = "LiSA - Gurenge.mp3",
        folderPath: String = "/storage/emulated/0/Music",
        recognitionMode: RecognitionMode = RecognitionMode.CLASSIC_MUSIC,
        confidenceStatus: ConfidenceStatus = ConfidenceStatus.NEEDS_REVIEW,
        syncedLyricsLrc: String? = null,
        animeTitle: String? = null,
        animeThemeType: AnimeThemeType? = null,
        albumArtist: String = "",
        manualOverrideFields: String = ""
    ) = TrackEntity(
        id = id,
        contentUri = "content://kotonote.test/audio/${if (id == 0L) uriCounter.incrementAndGet() else id}",
        filePath = "$folderPath/$fileName",
        fileName = fileName,
        folderPath = folderPath,
        sizeBytes = 4_200_000L,
        dateModifiedSec = 1_700_000_000L,
        format = "MP3",
        mimeType = "audio/mpeg",
        bitrateKbps = 320,
        durationMs = 235_000L,
        title = title,
        artist = artist,
        recognitionMode = recognitionMode,
        confidenceStatus = confidenceStatus,
        syncedLyricsLrc = syncedLyricsLrc,
        animeTitle = animeTitle,
        animeThemeType = animeThemeType,
        albumArtist = albumArtist,
        manualOverrideFields = manualOverrideFields
    )

    @Test
    fun `probabilistic anime-as-artist tracker scores variants at least 75 percent while sparing legitimate artists`() {
        val works = listOf(
            AnimeProfileEntity(normalizedKey = "shingeki no kyojin", displayName = "Attack on Titan"),
            AnimeProfileEntity(normalizedKey = "kimetsu no yaiba", displayName = "Demon Slayer"),
            AnimeProfileEntity(normalizedKey = "naruto shippuden", displayName = "Naruto Shippuden"),
            AnimeProfileEntity(normalizedKey = "bleach", displayName = "Bleach")
        )
        val corpus = AnimeArtistExclusionTracker.buildCorpus(workProfiles = works)

        val seasonVariant = AnimeArtistExclusionTracker.scoreArtistAsWorkConfidence(
            candidateArtist = "Naruto Shippuuden Season 2",
            corpus = corpus
        )
        assertTrue(
            "Expected season/spelling variant >= 75%, got ${seasonVariant?.confidencePercent}",
            (seasonVariant?.confidencePercent ?: 0) >= 75
        )

        val aliasVariant = AnimeArtistExclusionTracker.scoreArtistAsWorkConfidence(
            candidateArtist = "Shingeki no Kyojin OST",
            corpus = corpus
        )
        assertTrue(
            "Expected alias+OST variant >= 75%, got ${aliasVariant?.confidencePercent}",
            (aliasVariant?.confidencePercent ?: 0) >= 75
        )

        val partialCueWithTracks = AnimeArtistExclusionTracker.scoreArtistAsWorkConfidence(
            candidateArtist = "Demon Slayer Kimetsu",
            corpus = corpus,
            associatedTracks = listOf(
                buildTrack(
                    id = 10L,
                    title = "Kamado Tanjiro no Uta",
                    artist = "Demon Slayer Kimetsu",
                    fileName = "Demon Slayer - Kamado Tanjiro no Uta.mp3",
                    animeTitle = "Demon Slayer"
                )
            )
        )
        assertTrue(
            "Expected partial+track cue >= 75%, got ${partialCueWithTracks?.confidencePercent}",
            (partialCueWithTracks?.confidencePercent ?: 0) >= 75
        )

        val genuineShortArtist = AnimeArtistExclusionTracker.scoreArtistAsWorkConfidence(
            candidateArtist = "Ado",
            corpus = corpus
        )
        assertTrue(
            "Genuine artist 'Ado' must stay well below 75%, got ${genuineShortArtist?.confidencePercent}",
            (genuineShortArtist?.confidencePercent ?: 0) < 75
        )
    }

    @Test
    fun `trackers 2 and 3 dissociate wrong artist conflicts, fix local consistency, and log silent internal audit`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, KotoNoteDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val dao = db.dao()
            val tConflictId = dao.insertTrack(
                buildTrack(
                    id = 0L,
                    title = "Sign",
                    artist = "Ado",
                    fileName = "FLOW - Sign.mp3",
                    albumArtist = "FLOW",
                    confidenceStatus = ConfidenceStatus.CONFIRMED_AUTO
                )
            )
            val tCollabId = dao.insertTrack(
                buildTrack(
                    id = 0L,
                    title = "New Genesis",
                    artist = "Ado",
                    fileName = "Ado feat. FLOW - New Genesis.mp3",
                    confidenceStatus = ConfidenceStatus.CONFIRMED_AUTO
                )
            )
            val tSwappedId = dao.insertTrack(
                buildTrack(
                    id = 0L,
                    title = "Ado (Official Video)",
                    artist = "Usseewa",
                    fileName = "Ado - Usseewa [Official MV].mp3",
                    recognitionMode = RecognitionMode.CLASSIC_MUSIC,
                    confidenceStatus = ConfidenceStatus.CONFIRMED_AUTO
                )
            )
            val tGenericAnimeId = dao.insertTrack(
                buildTrack(
                    id = 0L,
                    title = "Track 01",
                    artist = "LiSA [MP3 320kbps]",
                    fileName = "Demon Slayer - OP 1 - Gurenge.mp3",
                    recognitionMode = RecognitionMode.CLASSIC_MUSIC,
                    animeTitle = "Demon Slayer",
                    animeThemeType = AnimeThemeType.OPENING,
                    confidenceStatus = ConfidenceStatus.CONFIRMED_AUTO
                )
            )

            // Seed catalog claim for FLOW on track tConflictId + mistaken claim for Ado
            dao.upsertCatalogTracks(
                listOf(
                    CatalogTrackEntity(
                        ownerType = CatalogOwnerType.ARTIST,
                        ownerKey = "flow",
                        ownerDisplayName = "FLOW",
                        title = "Sign",
                        normalizedTitle = "sign",
                        matchedTrackId = tConflictId,
                        matchScore = 96,
                        isManualMatch = true
                    ),
                    CatalogTrackEntity(
                        ownerType = CatalogOwnerType.ARTIST,
                        ownerKey = "ado",
                        ownerDisplayName = "Ado",
                        title = "Sign",
                        normalizedTitle = "sign",
                        matchedTrackId = tConflictId,
                        matchScore = 78,
                        isManualMatch = false
                    )
                )
            )

            val recognitionEngine = RecognitionEngine(context, AudioMetadataEngine(context))
            val conflictRes = LocalConflictTrackers.resolveCrossArtistConflicts(
                tracks = dao.getAllActiveTracksOnce(),
                catalogItems = dao.getAllCatalogTracksOnce(),
                artistMatchesFn = recognitionEngine::artistMatches
            )
            conflictRes.updatedTracks.forEach { dao.updateTrack(it) }
            conflictRes.clearedCatalogItems.forEach { dao.updateCatalogTrack(it) }
            dao.insertConflictAudits(conflictRes.auditEntries)

            val resolvedConflict = dao.getTrackById(tConflictId)!!
            assertEquals("FLOW", resolvedConflict.artist)
            // Mistaken Ado catalog association must be dissociated
            val adoCat = dao.getAllCatalogTracksOnce().first { it.ownerKey == "ado" }
            assertNull(adoCat.matchedTrackId)
            // True collaboration must stay untouched
            val collab = dao.getTrackById(tCollabId)!!
            assertEquals("Ado", collab.artist)

            val workCorpus = AnimeArtistExclusionTracker.buildCorpus(emptyList())
            val consistencyRes = LocalConflictTrackers.verifyLocalConsistency(
                tracks = dao.getAllActiveTracksOnce(),
                workCorpus = workCorpus,
                artistMatchesFn = recognitionEngine::artistMatches
            )
            consistencyRes.updatedTracks.forEach { dao.updateTrack(it) }
            dao.insertConflictAudits(consistencyRes.auditEntries)

            val fixedSwapped = dao.getTrackById(tSwappedId)!!
            assertEquals("Ado", fixedSwapped.artist)
            assertEquals("Usseewa", fixedSwapped.title)

            val fixedGeneric = dao.getTrackById(tGenericAnimeId)!!
            assertEquals("LiSA", fixedGeneric.artist)
            assertEquals("Gurenge", fixedGeneric.title)
            assertEquals(RecognitionMode.ANIME, fixedGeneric.recognitionMode)

            val audits = dao.getConflictAuditsOnce()
            assertTrue("Expected silent audit entries to be recorded", audits.size >= 3)
        } finally {
            db.close()
        }
    }

    @Test
    fun `source rotation rejects removed source for 24h and automatically re-allows after cooldown`() {
        val base = buildTrack(id = 99L, syncedLyricsLrc = "[00:05.00]Hello")
        val resolved = SourceRotationCodec.withResolvedSource(base, SourceFieldCategory.LYRICS, SourceRotationCodec.Sources.LRCLIB)
        val t0 = 1_000_000_000L
        val rejected = SourceRotationCodec.withRejectedCurrentSource(resolved, SourceFieldCategory.LYRICS, nowMs = t0)

        assertTrue(
            SourceRotationCodec.Sources.LRCLIB in SourceRotationCodec.activeRejectedSources(
                rejected,
                SourceFieldCategory.LYRICS,
                nowMs = t0 + 1_000L
            )
        )
        assertNull(SourceRotationCodec.getResolvedSource(rejected, SourceFieldCategory.LYRICS))

        // Still blocked 23h later
        assertTrue(
            SourceRotationCodec.Sources.LRCLIB in SourceRotationCodec.activeRejectedSources(
                rejected,
                SourceFieldCategory.LYRICS,
                nowMs = t0 + SourceRotationCodec.SOURCE_COOLDOWN_MS - 60_000L
            )
        )

        // Automatically re-allowed after 24h + 1ms
        val after24h = t0 + SourceRotationCodec.SOURCE_COOLDOWN_MS + 1L
        assertFalse(
            SourceRotationCodec.Sources.LRCLIB in SourceRotationCodec.activeRejectedSources(
                rejected,
                SourceFieldCategory.LYRICS,
                nowMs = after24h
            )
        )
        // L'entrée reste en mémoire (inactive) pour l'exclusion croissante, puis est oubliée après 30 jours
        val pruned = SourceRotationCodec.pruneExpiredRejections(rejected, nowMs = after24h)
        assertFalse(pruned.rejectedSourcesJson.isBlank())
        val forgotten = SourceRotationCodec.pruneExpiredRejections(
            rejected,
            nowMs = t0 + SourceRotationCodec.STRIKE_MEMORY_MS + 1L
        )
        assertEquals("", forgotten.rejectedSourcesJson)
    }

    @Test
    fun `repeated rejections of the same source escalate 24h then 72h then 7 days`() {
        val day = SourceRotationCodec.SOURCE_COOLDOWN_MS
        val src = SourceRotationCodec.Sources.LRCLIB
        val cat = SourceFieldCategory.LYRICS
        fun active(t: com.example.data.local.TrackEntity, now: Long) =
            src in SourceRotationCodec.activeRejectedSources(t, cat, now)

        var t = buildTrack(id = 1L, title = "Song", artist = "Artist", fileName = "Artist - Song.mp3")
        val t0 = 1_700_000_000_000L
        t = SourceRotationCodec.withRejectedSource(t, cat, src, t0)
        assertTrue(active(t, t0 + day - 1))
        assertFalse(active(t, t0 + day + 1))

        val t1 = t0 + day + 1000
        t = SourceRotationCodec.withRejectedSource(t, cat, src, t1)
        assertTrue(active(t, t1 + 3 * day - 1))
        assertFalse(active(t, t1 + 3 * day + 1))

        val t2 = t1 + 3 * day + 1000
        t = SourceRotationCodec.withRejectedSource(t, cat, src, t2)
        assertTrue(active(t, t2 + 7 * day - 1))
        assertFalse(active(t, t2 + 7 * day + 1))

        // plafond : un 4e rejet reste à 7 jours
        val t3 = t2 + 7 * day + 1000
        t = SourceRotationCodec.withRejectedSource(t, cat, src, t3)
        assertTrue(active(t, t3 + 7 * day - 1))
        assertFalse(active(t, t3 + 7 * day + 1))

        // mémoire oubliée après 30 jours sans rejet : retour à 24 h
        val t4 = t3 + SourceRotationCodec.STRIKE_MEMORY_MS + 1000
        t = SourceRotationCodec.withRejectedSource(SourceRotationCodec.pruneExpiredRejections(t, t4), cat, src, t4)
        assertFalse(active(t, t4 + day + 1))
    }

    @Test
    fun `legacy rejection json without strike counters stays readable`() {
        val legacy = buildTrack(id = 2L, title = "B", artist = "A", fileName = "A - B.mp3").copy(
            rejectedSourcesJson = """{"LYRICS":{"LRCLIB":1700000000000}}"""
        )
        val now = 1_700_000_000_000L + 1000
        assertTrue(
            SourceRotationCodec.Sources.LRCLIB in
                SourceRotationCodec.activeRejectedSources(legacy, SourceFieldCategory.LYRICS, now)
        )
    }

    @Test
    fun `app launch counter triggers purely local trackers strictly 1 out of 5 openings`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = SleepScheduleDataStore(context)
        store.resetAppLaunchCounter()
        val results = (1..10).map { store.recordAppLaunchAndShouldRunLocalTrackers() }
        // 1st launch triggers, 2..4 skip, 5th triggers, 6..9 skip, 10th triggers
        assertEquals(
            listOf(true, false, false, false, true, false, false, false, false, true),
            results
        )
    }

    @Test
    fun `matched catalog track promotes complete artist metadata and artwork to library`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, KotoNoteDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val dao = db.dao()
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
                sleepDataStore = SleepScheduleDataStore(context)
            )
            dao.upsertArtistProfile(
                ArtistProfileEntity(
                    normalizedKey = "chris brown",
                    displayName = "Chris Brown",
                    imageRemoteUrl = "https://example.invalid/cb.jpg"
                )
            )
            val trackId = dao.insertTrack(
                buildTrack(
                    id = 0L,
                    title = "Look At Me Now.mp3",
                    artist = "",
                    fileName = "01 - Look At Me Now.mp3",
                    albumArtist = "Chris Brown"
                )
            )
            dao.upsertCatalogTracks(
                listOf(
                    CatalogTrackEntity(
                        ownerType = CatalogOwnerType.ARTIST,
                        ownerKey = "chris brown",
                        ownerDisplayName = "Chris Brown",
                        title = "Look At Me Now",
                        normalizedTitle = "look at me now",
                        artistCredit = "Chris Brown",
                        durationMs = 235_000L
                    )
                )
            )

            repository.rematchExistingCatalogsAgainstLibrary()

            val promoted = dao.getTrackById(trackId)!!
            assertEquals("Chris Brown", promoted.artist)
            assertEquals("Look At Me Now", promoted.title)
            assertEquals("https://example.invalid/cb.jpg", promoted.artworkRemoteUrl)
            assertTrue(promoted.modeValidated)
            assertTrue(promoted.confidenceScore >= 50)
        } finally {
            db.close()
        }
    }

    @Test
    fun `background scheduler schedules window alarm, builds constraints, and receiver handles boot cleanly`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val cfg = SleepScheduleConfig(
            enabled = true,
            startHour = 23,
            startMinute = 30,
            endHour = 6,
            endMinute = 30,
            requireWifi = true,
            requireCharging = true
        )
        val nextStart = SleepWindowCalculator.computeNextWindowStartEpochMillis(cfg, nowMillis = 1_700_000_000_000L)
        assertTrue(nextStart > 1_700_000_000_000L)

        val constraints = SleepScanScheduler.buildConstraints(cfg)
        assertEquals(NetworkType.NOT_REQUIRED, constraints.requiredNetworkType)
        assertTrue(constraints.requiresCharging())
        assertTrue(constraints.requiresBatteryNotLow())

        SleepScanScheduler.applySchedule(context, cfg)
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val shadowAm = Shadows.shadowOf(am)
        assertTrue("Expected AlarmManager window wakeup to be scheduled", shadowAm.scheduledAlarms.isNotEmpty())

        // Appel synchrone (le receiver réel travaille en tâche asynchrone et pourrait réarmer l'alarme
        // après l'annulation ci-dessous, rendant le test non déterministe).
        kotlinx.coroutines.runBlocking { MaintenanceTriggerReceiver.rearmAndResume(context.applicationContext) }

        SleepScanScheduler.applySchedule(context, cfg.copy(enabled = false))
        assertTrue("Expected AlarmManager window wakeup to be cancelled when disabled", shadowAm.scheduledAlarms.isEmpty())
    }

    @Test
    fun `track edit dialog removes synced lyrics with source rejection and reveals zero source names`() {
        val sample = SourceRotationCodec.withResolvedSource(
            buildTrack(
                id = 77L,
                title = "Unravel",
                artist = "TK from Ling tosite sigure",
                syncedLyricsLrc = "[00:05.00]Oshiete oshiete yo"
            ),
            SourceFieldCategory.LYRICS,
            SourceRotationCodec.Sources.LRCLIB
        )
        var savedTrack: TrackEntity? = null

        composeRule.setContent {
            MaterialTheme {
                IdentificationScreen(
                    tracks = listOf(sample),
                    existingArtistNames = listOf("TK from Ling tosite sigure"),
                    identifyingIds = emptySet(),
                    autoResearchActive = false,
                    focusedTrackId = 77L,
                    currentPlayingTrackId = null,
                    isPlaying = false,
                    onTogglePlayPreview = {},
                    onReIdentify = { _, _ -> },
                    onReIdentifyField = { _, _ -> },
                    onReIdentifyAllIncomplete = {},
                    onCopyLocalImage = { _, _ -> null },
                    onSaveAndConfirm = { t, _ -> savedTrack = t }
                )
            }
        }

        composeRule.waitForIdle()
        // Never leak provider names to the user
        listOf("LRCLIB", "LiriQo", "Deezer", "iTunes", "MusicBrainz", "Jikan", "AniList", "AnimeThemes", "TVMaze").forEach { provider ->
            composeRule.onNodeWithText(provider, substring = true, ignoreCase = true).assertDoesNotExist()
        }

        composeRule.onNodeWithTag("track_edit_remove_lyrics_btn").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("edit_dialog_confirm_btn").performClick()
        composeRule.waitForIdle()

        val confirmed = savedTrack!!
        assertFalse(SyncedLyricsCodec.hasValidSyncedTimecodes(confirmed.syncedLyricsLrc))
        assertTrue(
            SourceRotationCodec.Sources.LRCLIB in SourceRotationCodec.activeRejectedSources(
                confirmed,
                SourceFieldCategory.LYRICS
            )
        )
    }
}

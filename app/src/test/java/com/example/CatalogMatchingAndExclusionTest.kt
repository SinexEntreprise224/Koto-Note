package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.KotoNoteRepository
import com.example.data.library.AudioFileStorageManager
import com.example.data.library.LocalLibraryScanner
import com.example.data.local.AnimeProfileEntity
import com.example.data.local.ArtistProfileEntity
import com.example.data.local.CatalogTrackEntity
import com.example.data.local.KotoNoteDatabase
import com.example.data.local.TrackEntity
import com.example.data.metadata.AudioMetadataEngine
import com.example.data.preferences.SleepScheduleDataStore
import com.example.data.recognition.CatalogMatchingEngine
import com.example.data.recognition.RecognitionEngine
import com.example.domain.model.CatalogAssociationStatus
import com.example.domain.model.CatalogOwnerType
import com.example.domain.model.NameSimilarity
import com.example.domain.model.RecognitionMode
import com.example.domain.model.WorkCategory
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CatalogMatchingAndExclusionTest {

    private fun track(
        id: Long,
        title: String,
        fileName: String,
        artist: String = "",
        featuredArtists: String = "",
        albumArtist: String = "",
        composer: String = "",
        grouping: String = "",
        folderPath: String = "/storage/emulated/0/Music",
        durationMs: Long = 240_000L,
        animeTitle: String? = null
    ): TrackEntity = TrackEntity(
        id = id,
        contentUri = "content://kotonote.test/audio/$id",
        filePath = "$folderPath/$fileName",
        fileName = fileName,
        folderPath = folderPath,
        sizeBytes = 4_000_000L,
        dateModifiedSec = 100L + id,
        format = "MP3",
        mimeType = "audio/mpeg",
        bitrateKbps = 320,
        durationMs = durationMs,
        title = title,
        artist = artist,
        featuredArtists = featuredArtists,
        albumArtist = albumArtist,
        composer = composer,
        grouping = grouping,
        animeTitle = animeTitle
    )

    @Test
    fun `adaptive thresholds prevent false positives on single-word titles and require metadata corroboration`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val recognitionEngine = RecognitionEngine(context, AudioMetadataEngine(context))
        val matchingEngine = CatalogMatchingEngine(recognitionEngine)

        val oneWordShort = CatalogTrackEntity(
            id = 1L,
            ownerType = CatalogOwnerType.ARTIST,
            ownerKey = "chris brown",
            ownerDisplayName = "Chris Brown",
            title = "Run",
            normalizedTitle = "run",
            artistCredit = "Chris Brown",
            durationMs = 220_000L
        )
        val oneWordStandard = CatalogTrackEntity(
            id = 2L,
            ownerType = CatalogOwnerType.ARTIST,
            ownerKey = "chris brown",
            ownerDisplayName = "Chris Brown",
            title = "Forever",
            normalizedTitle = "forever",
            artistCredit = "Chris Brown",
            durationMs = 278_000L
        )
        val threeWordDistinctive = CatalogTrackEntity(
            id = 3L,
            ownerType = CatalogOwnerType.ARTIST,
            ownerKey = "chris brown",
            ownerDisplayName = "Chris Brown",
            title = "Look At Me Now",
            normalizedTitle = "look at me now",
            artistCredit = "Chris Brown",
            durationMs = 223_000L
        )

        assertEquals(95, matchingEngine.adaptiveMatchThresholdFor(oneWordShort))
        assertEquals(90, matchingEngine.adaptiveMatchThresholdFor(oneWordStandard))
        assertEquals(76, matchingEngine.adaptiveMatchThresholdFor(threeWordDistinctive))

        // Uncorroborated 1-word track ("Forever.mp3" with empty artist/metadata) MUST NOT auto-match
        val uncorroboratedSingleWord = track(
            id = 10L,
            title = "Forever",
            fileName = "Forever.mp3",
            artist = "",
            durationMs = 278_000L
        )
        // Multi-word partial title containing 1-word catalog title ("Forever Young") MUST NOT match
        val multiWordFalseFriend = track(
            id = 11L,
            title = "Forever Young",
            fileName = "Forever Young.mp3",
            artist = "Chris Brown",
            durationMs = 278_000L
        )
        // Corroborated 1-word track (matching albumArtist/artist + duration) MUST match
        val corroboratedSingleWord = track(
            id = 12L,
            title = "Forever",
            fileName = "04 - Forever.mp3",
            artist = "",
            albumArtist = "Chris Brown",
            durationMs = 278_000L
        )
        // 3-word distinctive title matches cleanly
        val distinctiveLocal = track(
            id = 13L,
            title = "Look At Me Now",
            fileName = "Look At Me Now.mp3",
            artist = "Chris Brown",
            durationMs = 223_000L
        )

        val matched = matchingEngine.matchCatalogWithLibrary(
            listOf(oneWordShort, oneWordStandard, threeWordDistinctive),
            listOf(uncorroboratedSingleWord, multiWordFalseFriend, corroboratedSingleWord, distinctiveLocal)
        )

        assertNull("1-word 'Run' must not match unrelated tracks", matched[0].matchedTrackId)
        assertEquals("Corroborated 'Forever' should match track 12", 12L, matched[1].matchedTrackId)
        assertTrue(matched[1].matchScore >= 90)
        assertEquals("3-word title should match track 13", 13L, matched[2].matchedTrackId)

        // Check evaluation status on uncorroborated 'Forever' alone: stays UNCERTAIN (never auto-associated)
        val evalUncorroborated = matchingEngine.evaluateCatalogStatuses(
            listOf(oneWordStandard),
            listOf(uncorroboratedSingleWord, multiWordFalseFriend)
        )
        assertEquals(CatalogAssociationStatus.UNCERTAIN, evalUncorroborated.first().status)
        assertEquals(10L, evalUncorroborated.first().bestLocalCandidate?.id)
    }

    @Test
    fun `catalog matching never touches tracks already associated with a different artist`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val recognitionEngine = RecognitionEngine(context, AudioMetadataEngine(context))
        val matchingEngine = CatalogMatchingEngine(recognitionEngine)

        val drakeForever = track(
            id = 21L,
            title = "Forever",
            fileName = "Drake - Forever.mp3",
            artist = "Drake",
            durationMs = 278_000L
        )
        val collabTrack = track(
            id = 22L,
            title = "No Guidance",
            fileName = "Chris Brown feat. Drake - No Guidance.mp3",
            artist = "Chris Brown feat. Drake",
            durationMs = 260_000L
        )
        val unknownTrackAlreadyClaimedByDrake = track(
            id = 23L,
            title = "Loyal",
            fileName = "Loyal.mp3",
            artist = "",
            durationMs = 225_000L
        )

        val catalog = listOf(
            CatalogTrackEntity(
                id = 100L,
                ownerType = CatalogOwnerType.ARTIST,
                ownerKey = "drake",
                ownerDisplayName = "Drake",
                title = "Loyal",
                normalizedTitle = "loyal",
                matchedTrackId = 23L,
                matchScore = 100,
                isManualMatch = true
            ),
            CatalogTrackEntity(
                id = 101L,
                ownerType = CatalogOwnerType.ARTIST,
                ownerKey = "chris brown",
                ownerDisplayName = "Chris Brown",
                title = "Forever",
                normalizedTitle = "forever",
                artistCredit = "Chris Brown",
                durationMs = 278_000L
            ),
            CatalogTrackEntity(
                id = 102L,
                ownerType = CatalogOwnerType.ARTIST,
                ownerKey = "chris brown",
                ownerDisplayName = "Chris Brown",
                title = "No Guidance",
                normalizedTitle = "no guidance",
                artistCredit = "Chris Brown",
                durationMs = 260_000L
            ),
            CatalogTrackEntity(
                id = 103L,
                ownerType = CatalogOwnerType.ARTIST,
                ownerKey = "chris brown",
                ownerDisplayName = "Chris Brown",
                title = "Loyal",
                normalizedTitle = "loyal",
                artistCredit = "Chris Brown",
                durationMs = 225_000L
            )
        )

        val rematched = matchingEngine.matchCatalogWithLibrary(
            catalog,
            listOf(drakeForever, collabTrack, unknownTrackAlreadyClaimedByDrake)
        )

        // Drake's "Forever" must NEVER be matched or even flagged uncertain for Chris Brown
        assertNull(rematched[1].matchedTrackId)
        val eval = matchingEngine.evaluateCatalogStatuses(
            rematched,
            listOf(drakeForever, collabTrack, unknownTrackAlreadyClaimedByDrake)
        )
        assertEquals(CatalogAssociationStatus.ABSENT, eval[1].status)
        assertNull(eval[1].bestLocalCandidate)

        // True collaboration still matches Chris Brown
        assertEquals(22L, rematched[2].matchedTrackId)

        // Track 23 already claimed by Drake's catalog must not be claimed by Chris Brown
        assertNull(rematched[3].matchedTrackId)

        // Present unassociated helper must also exclude tracks owned by Drake
        val unassociatedForChris = matchingEngine.findPresentUnassociatedTracksForOwner(
            ownerType = CatalogOwnerType.ARTIST,
            ownerDisplayName = "Chris Brown",
            catalogItems = emptyList(),
            allLibraryTracks = listOf(drakeForever, collabTrack)
        )
        assertFalse(unassociatedForChris.any { it.id == 21L })
        assertTrue(unassociatedForChris.any { it.id == 22L })
    }

    @Test
    fun `silent offscreen tracker deletes anime registered as artist and blocks re-registering it`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, KotoNoteDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val dao = db.dao()
            val metadataEngine = AudioMetadataEngine(context)
            val scanner = LocalLibraryScanner(context, dao, metadataEngine)
            val recognitionEngine = RecognitionEngine(
                context = context,
                metadataEngine = metadataEngine,
                registeredWorkNamesProvider = {
                    buildSet {
                        dao.getAnimeProfilesOnce().forEach { add(it.displayName) }
                        dao.getAllActiveTracksOnce().forEach { t ->
                            t.animeTitle?.takeIf { it.isNotBlank() }?.let(::add)
                            t.ostWorkTitle?.takeIf { it.isNotBlank() }?.let(::add)
                        }
                    }
                }
            )
            val repository = KotoNoteRepository(
                context = context,
                dao = dao,
                metadataEngine = metadataEngine,
                scanner = scanner,
                recognitionEngine = recognitionEngine,
                catalogMatchingEngine = CatalogMatchingEngine(recognitionEngine),
                storageManager = AudioFileStorageManager(context, dao),
                sleepDataStore = SleepScheduleDataStore(context)
            )

            // Registered anime in the app
            dao.upsertAnimeProfile(
                AnimeProfileEntity(
                    normalizedKey = "naruto shippuden",
                    displayName = "Naruto Shippuden",
                    workCategory = WorkCategory.ANIME
                )
            )

            // Mistaken artist profile + ARTIST catalog + track with artist = "Naruto Shippuden" + variant "Naruto Shippuuden"
            dao.upsertArtistProfile(
                ArtistProfileEntity(
                    normalizedKey = "naruto shippuden",
                    displayName = "Naruto Shippuden"
                )
            )
            dao.upsertArtistProfile(
                ArtistProfileEntity(
                    normalizedKey = "naruto shippuuden",
                    displayName = "Naruto Shippuuden"
                )
            )
            dao.upsertArtistProfile(
                ArtistProfileEntity(
                    normalizedKey = "chris brown",
                    displayName = "Chris Brown"
                )
            )
            dao.upsertCatalogTracks(
                listOf(
                    CatalogTrackEntity(
                        ownerType = CatalogOwnerType.ARTIST,
                        ownerKey = "naruto shippuden",
                        ownerDisplayName = "Naruto Shippuden",
                        title = "Sign",
                        normalizedTitle = "sign"
                    ),
                    CatalogTrackEntity(
                        ownerType = CatalogOwnerType.ARTIST,
                        ownerKey = "chris brown",
                        ownerDisplayName = "Chris Brown",
                        title = "Forever",
                        normalizedTitle = "forever"
                    )
                )
            )
            val badTrackId = dao.insertTrack(
                TrackEntity(
                    contentUri = "content://kotonote.test/audio/501",
                    filePath = "/storage/emulated/0/Music/Naruto Shippuden - Sign.mp3",
                    fileName = "Naruto Shippuden - Sign.mp3",
                    folderPath = "/storage/emulated/0/Music",
                    sizeBytes = 3_000_000L,
                    dateModifiedSec = 501L,
                    format = "MP3",
                    mimeType = "audio/mpeg",
                    title = "Sign",
                    artist = "Naruto Shippuden"
                )
            )

            // 1. Automatic offscreen cleanup deletes anime from artist_profiles & ARTIST catalogs and cleans track.artist
            repository.runSilentAnimeAsArtistCleanup()

            val remainingArtists = dao.getArtistProfilesOnce().map { it.normalizedKey }
            assertFalse(remainingArtists.contains("naruto shippuden"))
            assertFalse(remainingArtists.contains("naruto shippuuden"))
            assertTrue(remainingArtists.contains("chris brown"))

            val remainingArtistCatalogs = dao.getAllCatalogTracksOnce().filter { it.ownerType == CatalogOwnerType.ARTIST }
            assertFalse(remainingArtistCatalogs.any { it.ownerKey == "naruto shippuden" })
            assertTrue(remainingArtistCatalogs.any { it.ownerKey == "chris brown" })

            val cleanedTrack = dao.getTrackById(badTrackId)!!
            assertEquals("", cleanedTrack.artist)
            assertEquals("Naruto Shippuden", cleanedTrack.animeTitle)

            // 2. Blocking during manual artist save, catalog sync, track assignment, and recognition search
            repository.saveManualArtistProfile(
                originalKey = null,
                name = "Naruto: Shippuden",
                imageUrl = null,
                localImagePath = null,
                removeImage = false,
                autoSearchMissing = false
            )
            assertFalse(dao.getArtistProfilesOnce().any { NameSimilarity.normalize(it.displayName).contains("naruto") })

            val blockedCatalog = repository.fetchAndMatchCatalogForOwner(CatalogOwnerType.ARTIST, "Naruto Shippuden")
            assertTrue(blockedCatalog.isEmpty())

            val assignedAttempt = repository.assignTrackToArtist(cleanedTrack, "Naruto Shippuden")
            assertEquals("", assignedAttempt.artist)

            // RecognitionEngine blocks identifying an already-known anime ("Naruto Shippuden") as the track artist
            val rawAnimeFile = TrackEntity(
                contentUri = "content://kotonote.test/audio/502",
                filePath = "/storage/emulated/0/Music/Naruto Shippuden - Silhouette.mp3",
                fileName = "Naruto Shippuden - Silhouette.mp3",
                folderPath = "/storage/emulated/0/Music",
                sizeBytes = 3_200_000L,
                dateModifiedSec = 502L,
                format = "MP3",
                mimeType = "audio/mpeg",
                title = "Silhouette",
                artist = "Naruto Shippuden",
                recognitionMode = RecognitionMode.CLASSIC_MUSIC
            )
            val identified = recognitionEngine.identifyTrack(rawAnimeFile, modeOverride = RecognitionMode.CLASSIC_MUSIC)
            assertFalse(
                "Track artist must never remain a registered anime title",
                NameSimilarity.normalize(identified.artist).contains("naruto")
            )
        } finally {
            db.close()
        }
    }
}

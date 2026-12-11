package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.CatalogTrackEntity
import com.example.data.local.TrackEntity
import com.example.data.lyrics.LyricsAggregator
import com.example.data.lyrics.SyncedLyricsCodec
import com.example.data.metadata.AudioMetadataEngine
import com.example.data.preferences.AppPreferencesDataStore
import com.example.data.recognition.CatalogMatchingEngine
import com.example.data.recognition.RecognitionEngine
import com.example.data.remote.LiriQoLineItem
import com.example.data.remote.LiriQoLineWord
import com.example.data.remote.LiriQoResponse
import com.example.domain.model.AnimeThemeType
import com.example.domain.model.CatalogOwnerType
import com.example.domain.model.IdentificationFilter
import com.example.domain.model.LyricsAlignment
import com.example.domain.model.LyricsAppearanceConfig
import com.example.domain.model.LyricsFontPreset
import com.example.domain.model.LyricsFormat
import com.example.domain.model.LyricsHighlightStyle
import com.example.domain.model.SortOption
import com.example.domain.model.WorkCategory
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CatalogAndSyncedLyricsTest {

    private fun track(
        id: Long,
        title: String,
        fileName: String,
        artist: String = "",
        durationMs: Long = 210_000L,
        animeTitle: String? = null,
        themeType: AnimeThemeType? = null,
        themeNumber: Int? = null
    ): TrackEntity = TrackEntity(
        id = id,
        contentUri = "content://media/audio/$id",
        filePath = "/storage/emulated/0/Music/$fileName",
        fileName = fileName,
        folderPath = "/storage/emulated/0/Music",
        sizeBytes = 4_000_000L,
        dateModifiedSec = 100L + id,
        format = "MP3",
        mimeType = "audio/mpeg",
        bitrateKbps = 320,
        durationMs = durationMs,
        title = title,
        artist = artist,
        animeTitle = animeTitle,
        animeThemeType = themeType,
        animeThemeNumber = themeNumber
    )

    @Test
    fun `synced lyrics codec parses LRC SRT VTT CSV TXT TTML and rejects plain text`() {
        val enhancedLrc = "[00:05.00]<00:05.00>Hello <00:05.60>karaoke <00:06.30>world"
        val parsedEnhanced = SyncedLyricsCodec.parse(enhancedLrc)
        assertEquals(1, parsedEnhanced.size)
        assertEquals(3, parsedEnhanced.first().words.size)
        assertEquals(5600L, parsedEnhanced.first().words[1].startMs)

        val srt = """
            1
            00:00:02,500 --> 00:00:06,000
            First SRT line

            2
            00:00:07,000 --> 00:00:10,500
            Second SRT line
        """.trimIndent()
        val srtImport = SyncedLyricsCodec.importAndNormalizeToLrc(srt)
        assertTrue(srtImport.isSuccess)
        assertTrue(srtImport.getOrThrow().contains("[00:02.50]"))

        val vtt = """
            WEBVTT

            00:00:01.200 --> 00:00:04.000
            Hello VTT
        """.trimIndent()
        assertTrue(SyncedLyricsCodec.importAndNormalizeToLrc(vtt).isSuccess)

        val ttml = """
            <tt xmlns="http://www.w3.org/ns/ttml"><body><div>
              <p begin="00:00:03.000" end="00:00:07.000"><span begin="00:00:03.000" end="00:00:04.500">Word1</span> <span begin="00:00:04.500" end="00:00:06.500">Word2</span></p>
            </div></body></tt>
        """.trimIndent()
        val parsedTtml = SyncedLyricsCodec.parse(ttml)
        assertEquals(1, parsedTtml.size)
        assertEquals(2, parsedTtml.first().words.size)

        val csv = """
            start_ms,end_ms,start_tc,text
            1500,4000,"00:01.50","Line from CSV"
        """.trimIndent()
        assertTrue(SyncedLyricsCodec.importAndNormalizeToLrc(csv).isSuccess)

        val txtTimestamped = "[00:10.25] Timestamped plain line"
        assertTrue(SyncedLyricsCodec.importAndNormalizeToLrc(txtTimestamped).isSuccess)

        val unsyncedPlain = """
            This is a song without any timecode
            Just raw plain text lines
        """.trimIndent()
        assertFalse(SyncedLyricsCodec.hasValidSyncedTimecodes(unsyncedPlain))
        assertTrue(SyncedLyricsCodec.importAndNormalizeToLrc(unsyncedPlain).isFailure)

        val sampleTrack = track(1L, "Test Song", "test_song.mp3", artist = "Artist")
        val exportedTtml = SyncedLyricsCodec.export(parsedTtml, sampleTrack, LyricsFormat.TTML)
        assertTrue(exportedTtml.contains("<span begin="))
    }

    @Test
    fun `liriQo converter preserves word timings and rejects unsynced lyrics`() {
        val syncedWordResp = LiriQoResponse(
            artist = "YOASOBI",
            lines = listOf(
                LiriQoLineItem(
                    startTimeMs = 1200L,
                    words = "Yoru ni kakeru",
                    syllables = listOf(
                        LiriQoLineWord(words = "Yoru", startTimeMs = 1200L, duration = 400L),
                        LiriQoLineWord(words = "ni", startTimeMs = 1600L, duration = 200L),
                        LiriQoLineWord(words = "kakeru", startTimeMs = 1800L, duration = 600L)
                    )
                )
            )
        )
        val converted = LyricsAggregator.convertLiriQoToLrc(syncedWordResp)
        assertNotNull(converted)
        assertTrue(converted!!.contains("<00:01.60>ni"))

        val plainOnlyResp = LiriQoResponse(
            lrc = "Plain text without timestamps\nAnother line"
        )
        assertNull(LyricsAggregator.convertLiriQoToLrc(plainOnlyResp))

        // Cross-source trust ranking: corroborated & word-timed candidate beats uncorroborated single-line entry
        val weak = com.example.data.lyrics.SyncedLyricsCandidate(
            sourceWeight = 28,
            syncedLrc = "[00:01.00]Unrelated text",
            parsedLines = SyncedLyricsCodec.parse("[00:01.00]Unrelated text"),
            hasWordTimings = false,
            durationMatchBonus = 0,
            artistMatched = false,
            titleMatched = true,
            discoveredArtist = null
        )
        val strong = com.example.data.lyrics.SyncedLyricsCandidate(
            sourceWeight = 45,
            syncedLrc = converted,
            parsedLines = SyncedLyricsCodec.parse(converted),
            hasWordTimings = true,
            durationMatchBonus = 10,
            artistMatched = true,
            titleMatched = true,
            discoveredArtist = "YOASOBI"
        )
        val winner = LyricsAggregator.selectHighestTrustCandidate(listOf(weak, strong))
        assertEquals("YOASOBI", winner?.discoveredArtist)
        assertTrue(winner?.hasWordTimings == true)
    }

    @Test
    fun `catalog matching engine matches fuzzy filenames preserves manual links and separates series osts`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val recognitionEngine = RecognitionEngine(context, AudioMetadataEngine(context))
        val matchingEngine = CatalogMatchingEngine(recognitionEngine)

        val local1 = track(
            id = 101L,
            title = "Gurenge",
            fileName = "01_LiSA - Gurenge [OP1 FLAC].mp3",
            artist = "LiSA",
            durationMs = 237_000L
        )
        val local2 = track(
            id = 102L,
            title = "Custom File",
            fileName = "track_unknown_02.mp3",
            durationMs = 90_000L
        )

        val catalog = listOf(
            CatalogTrackEntity(
                id = 1L,
                ownerType = CatalogOwnerType.ANIME,
                ownerKey = "demon slayer",
                ownerDisplayName = "Demon Slayer",
                title = "Gurenge",
                normalizedTitle = "gurenge",
                themeType = AnimeThemeType.OPENING,
                themeNumber = 1,
                artistCredit = "LiSA",
                durationMs = 237_000L
            ),
            CatalogTrackEntity(
                id = 2L,
                ownerType = CatalogOwnerType.ANIME,
                ownerKey = "demon slayer",
                ownerDisplayName = "Demon Slayer",
                title = "Kamado Tanjiro no Uta",
                normalizedTitle = "kamado tanjiro no uta",
                themeType = AnimeThemeType.OST,
                matchedTrackId = 102L,
                isManualMatch = true
            ),
            CatalogTrackEntity(
                id = 3L,
                ownerType = CatalogOwnerType.ANIME,
                ownerKey = "demon slayer",
                ownerDisplayName = "Demon Slayer",
                title = "From the Edge",
                normalizedTitle = "from the edge",
                themeType = AnimeThemeType.ENDING,
                themeNumber = 1
            )
        )

        val matched = matchingEngine.matchCatalogWithLibrary(catalog, listOf(local1, local2))
        assertEquals(101L, matched[0].matchedTrackId)
        assertFalse(matched[0].isManualMatch)
        assertTrue(matched[0].matchScore >= 70)

        // Manual match is always preserved even if title differs completely
        assertEquals(102L, matched[1].matchedTrackId)
        assertTrue(matched[1].isManualMatch)

        // Unowned track remains unmatched
        assertNull(matched[2].matchedTrackId)

        // Applying Film/Series association forces OST-only mode
        val filmCatalog = CatalogTrackEntity(
            ownerType = CatalogOwnerType.FILM,
            ownerKey = "your name",
            ownerDisplayName = "Your Name",
            title = "Sparkle",
            normalizedTitle = "sparkle",
            themeType = AnimeThemeType.OST
        )
        val appliedFilm = matchingEngine.applyCatalogAssociationToTrack(local2, filmCatalog, userConfirmed = true)
        assertEquals(AnimeThemeType.OST, appliedFilm.animeThemeType)
        assertNull(appliedFilm.animeThemeNumber)
        assertEquals("Your Name", appliedFilm.ostWorkTitle)
    }

    @Test
    fun `app preferences datastore persists sorts filters appearance and scroll positions`() {
        runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val store = AppPreferencesDataStore(context)
            store.updateTrackSort(SortOption.RECENT_FIRST)
            store.updateWorkSort(SortOption.Z_TO_A)
            store.updateTrackIdentificationFilter(IdentificationFilter.PARTIAL)
            store.updateWorkCategory(WorkCategory.FILM)
            store.updateLyricsAppearance(
                LyricsAppearanceConfig(
                    fontPreset = LyricsFontPreset.EDITORIAL,
                    fontSizeSp = 24f,
                    lineSpacingMultiplier = 1.6f,
                    isBold = false,
                    highlightStyle = LyricsHighlightStyle.GLOW_PULSE,
                    alignment = LyricsAlignment.START
                )
            )
            store.saveScrollPosition("artist_lisa", 7, 240)

            val loaded = store.getCurrent()
            assertEquals(SortOption.RECENT_FIRST, loaded.trackSortOption)
            assertEquals(SortOption.Z_TO_A, loaded.workSortOption)
            assertEquals(IdentificationFilter.PARTIAL, loaded.trackIdentificationFilter)
            assertEquals(WorkCategory.FILM, loaded.workSelectedCategory)
            assertEquals(LyricsFontPreset.EDITORIAL, loaded.lyricsAppearance.fontPreset)
            assertEquals(24f, loaded.lyricsAppearance.fontSizeSp)
            assertEquals(LyricsHighlightStyle.GLOW_PULSE, loaded.lyricsAppearance.highlightStyle)
            assertEquals(7, loaded.scrollPositions["artist_lisa"]?.index)
            assertEquals(240, loaded.scrollPositions["artist_lisa"]?.offset)
        }
    }
}

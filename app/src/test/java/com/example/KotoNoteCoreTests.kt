package com.example

import com.example.data.duplicates.DuplicateAnalyzer
import com.example.data.library.FolderExclusionPolicy
import com.example.data.local.FolderRuleEntity
import com.example.data.local.TrackEntity
import com.example.data.local.computeCompleteness
import com.example.data.lyrics.FrenchTransliterator
import com.example.data.lyrics.LrcParser
import com.example.domain.model.DuplicateCategory
import com.example.domain.model.FolderRuleType
import com.example.domain.model.RecognitionMode
import com.example.ui.components.folderDisplayName
import com.example.ui.components.formatDisplayFolderPath
import com.example.ui.components.matchesIdentificationFilter
import com.example.ui.components.matchesProfileIdentificationFilter
import com.example.worker.SleepWindowCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KotoNoteCoreTests {

    @Test
    fun `lrc parser parses timestamps and finds active line`() {
        val raw = """
            [ti:Silhouette]
            [00:05.50]Isse no se de fumikomu
            [00:12.00][01:10.00]Bokura wa nanimo kamo
            [00:20.250]Oboetenai koto mo
        """.trimIndent()

        val lines = LrcParser.parse(raw)
        assertEquals(4, lines.size)
        assertEquals(5500L, lines[0].timestampMs)
        assertEquals("Isse no se de fumikomu", lines[0].text)
        assertEquals(12000L, lines[1].timestampMs)
        assertEquals(20250L, lines[2].timestampMs)
        assertEquals(70000L, lines[3].timestampMs)

        assertEquals(0, LrcParser.findActiveLineIndex(lines, 6000L))
        assertEquals(1, LrcParser.findActiveLineIndex(lines, 15000L))
        assertEquals(3, LrcParser.findActiveLineIndex(lines, 75000L))
    }

    @Test
    fun `folder exclusion policy includes telegram music but excludes voice notes and caches`() {
        val rules = emptyList<FolderRuleEntity>()
        assertTrue(
            FolderExclusionPolicy.isPathIncluded(
                "/storage/emulated/0/Telegram/Telegram Audio",
                "Aimer - Brave Shine.mp3",
                232_000L,
                rules
            )
        )
        assertFalse(
            FolderExclusionPolicy.isPathIncluded(
                "/storage/emulated/0/Telegram/Telegram Audio",
                "audio_2026-12-01.ogg",
                15_000L,
                rules
            )
        )
        assertFalse(
            FolderExclusionPolicy.isPathIncluded(
                "/storage/emulated/0/Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Voice Notes",
                "PTT-20261201.opus",
                45_000L,
                rules
            )
        )
        assertTrue(
            FolderExclusionPolicy.isPathIncluded(
                "/storage/emulated/0/WhatsApp Audio",
                "SpecialTrack.mp3",
                180_000L,
                listOf(
                    FolderRuleEntity(
                        pathOrUri = "WhatsApp Audio",
                        displayName = "Custom",
                        ruleType = FolderRuleType.INCLUDE,
                        isSystemDefault = false
                    )
                )
            )
        )
    }

    @Test
    fun `duplicate analyzer separates exact duplicates, quality variants, and distinct versions`() {
        val exact1 = TrackEntity(
            id = 1, contentUri = "u1", filePath = "/a/1.mp3", fileName = "1.mp3", folderPath = "/a",
            sizeBytes = 4_000_000L, dateModifiedSec = 1L, format = "MP3", mimeType = "audio/mpeg",
            bitrateKbps = 320, durationMs = 240_000L, title = "Idol", artist = "YOASOBI"
        )
        val exact2 = exact1.copy(id = 2, contentUri = "u2", filePath = "/b/1_copy.mp3", fileName = "1_copy.mp3", folderPath = "/b")

        val flac = TrackEntity(
            id = 3, contentUri = "u3", filePath = "/c/unravel.flac", fileName = "unravel.flac", folderPath = "/c",
            sizeBytes = 28_000_000L, dateModifiedSec = 1L, format = "FLAC", mimeType = "audio/flac",
            bitrateKbps = 1020, durationMs = 238_000L, title = "Unravel", artist = "TK"
        )
        val mp3 = TrackEntity(
            id = 4, contentUri = "u4", filePath = "/d/unravel.mp3", fileName = "unravel.mp3", folderPath = "/d",
            sizeBytes = 5_500_000L, dateModifiedSec = 1L, format = "MP3", mimeType = "audio/mpeg",
            bitrateKbps = 192, durationMs = 238_500L, title = "Unravel", artist = "TK"
        )

        val tvSize = TrackEntity(
            id = 5, contentUri = "u5", filePath = "/e/blue_bird_tv.mp3", fileName = "Blue Bird (TV Size).mp3", folderPath = "/e",
            sizeBytes = 2_100_000L, dateModifiedSec = 1L, format = "MP3", mimeType = "audio/mpeg",
            bitrateKbps = 320, durationMs = 89_000L, title = "Blue Bird (TV Size)", artist = "Ikimonogakari"
        )
        val fullVer = TrackEntity(
            id = 6, contentUri = "u6", filePath = "/e/blue_bird_full.mp3", fileName = "Blue Bird (Full).mp3", folderPath = "/e",
            sizeBytes = 8_200_000L, dateModifiedSec = 1L, format = "MP3", mimeType = "audio/mpeg",
            bitrateKbps = 320, durationMs = 216_000L, title = "Blue Bird", artist = "Ikimonogakari"
        )

        val groups = DuplicateAnalyzer.analyze(
            listOf(exact1, exact2, flac, mp3, tvSize, fullVer)
        ) { uri -> if (uri in listOf("u1", "u2")) "same_sha256" else uri }

        assertEquals(3, groups.size)
        assertTrue(groups.any { it.category == DuplicateCategory.EXACT_DUPLICATE && it.tracks.size == 2 })
        assertTrue(groups.any { it.category == DuplicateCategory.FORMAT_QUALITY_VARIANT && it.tracks.size == 2 })
        assertTrue(groups.any { it.category == DuplicateCategory.DISTINCT_VERSION && it.tracks.size == 2 })
    }

    @Test
    fun `sleep window calculator handles overnight windows accurately`() {
        assertTrue(SleepWindowCalculator.isWithinSleepWindow(23, 45, 23, 30, 6, 30))
        assertTrue(SleepWindowCalculator.isWithinSleepWindow(2, 15, 23, 30, 6, 30))
        assertFalse(SleepWindowCalculator.isWithinSleepWindow(6, 30, 23, 30, 6, 30))
        assertFalse(SleepWindowCalculator.isWithinSleepWindow(14, 0, 23, 30, 6, 30))

        val delay = SleepWindowCalculator.computeInitialDelayMinutes(22, 0, 23, 30, 6, 30)
        assertEquals(90L, delay)
    }

    @Test
    fun `completeness gauge requires all four elements before marking identification finished`() {
        val empty = TrackEntity(
            id = 10, contentUri = "u10", filePath = "/m/track.mp3", fileName = "track.mp3",
            folderPath = "/m", sizeBytes = 1_000_000L, dateModifiedSec = 1L,
            format = "MP3", mimeType = "audio/mpeg", title = "track"
        )
        val c0 = empty.computeCompleteness()
        assertEquals(0, c0.completedCount)
        assertEquals(0, c0.percent)
        assertFalse(c0.isComplete)
        assertEquals(listOf("Image", "Artiste", "Type", "Paroles"), c0.missingLabels)

        val partial = empty.copy(
            artist = "Sawano Hiroyuki",
            recognitionMode = RecognitionMode.OST,
            modeValidated = true,
            artworkRemoteUrl = "https://example.com/cover.jpg"
        )
        val c3 = partial.computeCompleteness()
        assertEquals(3, c3.completedCount)
        assertEquals(75, c3.percent)
        assertFalse(c3.isComplete)
        assertEquals(listOf("Paroles"), c3.missingLabels)

        val completeVocal = partial.copy(
            syncedLyricsLrc = "[00:01.00]Sample lyric"
        ).computeCompleteness()
        assertEquals(4, completeVocal.completedCount)
        assertEquals(100, completeVocal.percent)
        assertTrue(completeVocal.isComplete)
        assertTrue(completeVocal.missingLabels.isEmpty())

        // Plain lyrics without timecodes must NEVER count as complete
        val unsyncedOnly = partial.copy(
            plainLyrics = "Sample unsynced text without timecodes"
        ).computeCompleteness()
        assertFalse(unsyncedOnly.isComplete)
        assertEquals(75, unsyncedOnly.percent)
    }

    @Test
    fun `french transliterator converts arabic kana and cyrillic into readable latin while keeping lrc timestamps`() {
        assertEquals("bismilah", FrenchTransliterator.toFrenchLatin("بسم الله"))
        assertEquals("bismilah", FrenchTransliterator.toFrenchLatin("بِسْمِ اللّٰهِ"))
        assertEquals("habibi", FrenchTransliterator.toFrenchLatin("حبيبي"))
        assertEquals("in cha Allah", FrenchTransliterator.toFrenchLatin("إن شاء الله"))
        assertEquals("shizuka", FrenchTransliterator.toFrenchLatin("しずか"))
        assertEquals("arigatou", FrenchTransliterator.toFrenchLatin("ありがとう"))
        assertEquals("privet", FrenchTransliterator.toFrenchLatin("привет"))

        val lrc = """
            [offset:1000]
            [00:05.00]بسم الله
            [00:12.50]ありがとう
        """.trimIndent()
        val parsed = LrcParser.parse(lrc)
        assertEquals(2, parsed.size)
        assertEquals(4000L, parsed[0].timestampMs)
        assertEquals("bismilah", parsed[0].text)
        assertEquals(11500L, parsed[1].timestampMs)
        assertEquals("arigatou", parsed[1].text)
    }

    @Test
    fun `folder path formatter converts android storage paths to friendly French labels`() {
        assertEquals("/Stockage interne/Music/Telegram", formatDisplayFolderPath("/storage/emulated/0/Music/Telegram"))
        assertEquals("/Stockage interne/Download", formatDisplayFolderPath("/sdcard/Download/"))
        assertEquals("/Stockage interne", formatDisplayFolderPath("/storage/emulated/0"))
        assertEquals("Telegram", folderDisplayName("/storage/emulated/0/Music/Telegram"))
        assertEquals("Stockage interne", folderDisplayName("/storage/emulated/0"))
    }

    @Test
    fun `profile completeness requires name and image to reach 100 percent`() {
        val incomplete = com.example.domain.model.ProfileCompleteness(
            hasName = true,
            hasImage = false
        )
        assertEquals(1, incomplete.completedCount)
        assertEquals(50, incomplete.percent)
        assertFalse(incomplete.isComplete)
        assertEquals(listOf("Image"), incomplete.missingLabels)

        val complete = com.example.domain.model.ProfileCompleteness(
            hasName = true,
            hasImage = true
        )
        assertEquals(2, complete.completedCount)
        assertEquals(100, complete.percent)
        assertTrue(complete.isComplete)
        assertTrue(complete.missingLabels.isEmpty())
    }

    @Test
    fun `anime playlist group merges openings endings and osts under single anime while series and film are ost only`() {
        val op = TrackEntity(
            id = 21, contentUri = "u21", filePath = "/m/op.mp3", fileName = "op.mp3", folderPath = "/m",
            sizeBytes = 1000L, dateModifiedSec = 1L, format = "MP3", mimeType = "audio/mpeg",
            title = "Guren no Yumiya", animeTitle = "Attack on Titan",
            animeThemeType = com.example.domain.model.AnimeThemeType.OPENING
        )
        val ed = op.copy(
            id = 22, title = "Utsukushiki Zankoku na Sekai",
            animeThemeType = com.example.domain.model.AnimeThemeType.ENDING
        )
        val ost = op.copy(
            id = 23, title = "YouSeeBIGGIRL",
            recognitionMode = RecognitionMode.OST,
            animeThemeType = com.example.domain.model.AnimeThemeType.OST,
            ostWorkTitle = "Attack on Titan"
        )
        val animeGroup = com.example.domain.model.AnimePlaylistGroup(
            animeTitle = "Attack on Titan",
            workCategory = com.example.domain.model.WorkCategory.ANIME,
            imageRemoteUrl = "https://example.com/aot.jpg",
            openings = listOf(op),
            endings = listOf(ed),
            osts = listOf(ost)
        )
        assertEquals(3, animeGroup.totalCount)
        assertEquals(3, animeGroup.allTracks.size)
        assertTrue(animeGroup.completeness.isComplete)

        val seriesGroup = com.example.domain.model.AnimePlaylistGroup(
            animeTitle = "Stranger Things",
            workCategory = com.example.domain.model.WorkCategory.SERIES,
            osts = listOf(ost.copy(id = 24, ostWorkTitle = "Stranger Things", animeTitle = null))
        )
        assertEquals(1, seriesGroup.totalCount)
        assertTrue(seriesGroup.openings.isEmpty())
        assertTrue(seriesGroup.endings.isEmpty())
        assertFalse(seriesGroup.completeness.isComplete)
    }

    @Test
    fun `name similarity detects typos accents and word proximity while ignoring unrelated names`() {
        val candidates = listOf("Shingeki no Kyojin", "Sawano Hiroyuki", "Demon Slayer")

        val exactMatch = com.example.domain.model.NameSimilarity.findClosestMatch(
            "  shingeki   no kyojin ",
            candidates
        )
        assertEquals("Shingeki no Kyojin", exactMatch?.existingName)
        assertEquals(100, exactMatch?.similarityPercent)

        val typoMatch = com.example.domain.model.NameSimilarity.findClosestMatch(
            "Shingeki no Kyojjin",
            candidates
        )
        assertEquals("Shingeki no Kyojin", typoMatch?.existingName)

        val artistTypoMatch = com.example.domain.model.NameSimilarity.findClosestMatch(
            "Hiroyuki Sawano",
            candidates
        )
        assertEquals("Sawano Hiroyuki", artistTypoMatch?.existingName)

        val unrelated = com.example.domain.model.NameSimilarity.findClosestMatch(
            "Fullmetal Alchemist",
            candidates
        )
        assertEquals(null, unrelated)
    }

    @Test
    fun `sortTracksByOption sorts alphabetically ascending descending and by most recent`() {
        val t1 = TrackEntity(
            id = 1, contentUri = "u1", filePath = "/m/a.mp3", fileName = "a.mp3", folderPath = "/m",
            sizeBytes = 1000L, dateModifiedSec = 100L, addedAt = 1000L,
            format = "MP3", mimeType = "audio/mpeg", title = "Alpha"
        )
        val t2 = t1.copy(id = 2, contentUri = "u2", title = "Zulu", dateModifiedSec = 200L, addedAt = 2000L)
        val t3 = t1.copy(id = 3, contentUri = "u3", title = "Bravo", dateModifiedSec = 300L, addedAt = 3000L)

        val az = com.example.ui.components.sortTracksByOption(listOf(t2, t1, t3), com.example.domain.model.SortOption.A_TO_Z)
        assertEquals(listOf("Alpha", "Bravo", "Zulu"), az.map { it.title })

        val za = com.example.ui.components.sortTracksByOption(listOf(t1, t3, t2), com.example.domain.model.SortOption.Z_TO_A)
        assertEquals(listOf("Zulu", "Bravo", "Alpha"), za.map { it.title })

        val recent = com.example.ui.components.sortTracksByOption(listOf(t1, t2, t3), com.example.domain.model.SortOption.RECENT_FIRST)
        assertEquals(listOf(3L, 2L, 1L), recent.map { it.id })
    }

    @Test
    fun `anime track multi-selection supports mixed OP ED OST and excludes already added ids`() {
        val op = TrackEntity(
            id = 11, contentUri = "u11", filePath = "/m/11.mp3", fileName = "11.mp3", folderPath = "/m",
            sizeBytes = 1000L, dateModifiedSec = 10L, format = "MP3", mimeType = "audio/mpeg", title = "Track OP"
        )
        val ed = op.copy(id = 12, contentUri = "u12", title = "Track ED")
        val ost = op.copy(id = 13, contentUri = "u13", title = "Track OST")
        val alreadyAdded = op.copy(id = 14, contentUri = "u14", title = "Existing")

        val excludedIds = setOf(alreadyAdded.id)
        val available = listOf(op, ed, ost, alreadyAdded).filter { it.id !in excludedIds }
        assertEquals(listOf(11L, 12L, 13L), available.map { it.id })

        val drafts = listOf(
            com.example.domain.model.AnimeTrackDraft(op, com.example.domain.model.AnimeThemeType.OPENING, 1),
            com.example.domain.model.AnimeTrackDraft(ed, com.example.domain.model.AnimeThemeType.ENDING, 1),
            com.example.domain.model.AnimeTrackDraft(ost, com.example.domain.model.AnimeThemeType.OST, null)
        )
        assertEquals(3, drafts.map { it.role }.toSet().size)
    }

    @Test
    fun `duplicate analyzer detects probable similar tracks while preserving distinct versions`() {
        val t1 = TrackEntity(
            id = 51, contentUri = "u51", filePath = "/m/gurenge_orig.mp3", fileName = "gurenge_orig.mp3",
            folderPath = "/m", sizeBytes = 4_200_000L, dateModifiedSec = 10L, format = "MP3",
            mimeType = "audio/mpeg", bitrateKbps = 320, durationMs = 237_000L,
            title = "Gurenge", artist = "LiSA"
        )
        val t2 = t1.copy(
            id = 52, contentUri = "u52", filePath = "/d/gurenge_typo.m4a", fileName = "gurenge_typo.m4a",
            folderPath = "/d", sizeBytes = 3_900_000L, format = "M4A", bitrateKbps = 256,
            durationMs = 238_000L, title = "Gurengge", artist = "LiSA"
        )
        val tTv = t1.copy(
            id = 53, contentUri = "u53", filePath = "/d/gurenge_tv.mp3", fileName = "Gurenge (TV Size).mp3",
            durationMs = 89_000L, title = "Gurenge (TV Size)", artist = "LiSA"
        )

        val groups = DuplicateAnalyzer.analyze(listOf(t1, t2, tTv)) { it }
        assertTrue(groups.any { it.category == DuplicateCategory.PROBABLE_SIMILAR && it.tracks.size == 2 })
        assertFalse(groups.any { it.category == DuplicateCategory.PROBABLE_SIMILAR && it.tracks.any { tr -> tr.id == 53L } })
    }

    @Test
    fun `probable artist duplicate tracker detects close artist names and remembers dismissed pairs`() {
        val sampleTrack = TrackEntity(
            id = 61, contentUri = "u61", filePath = "/m/61.mp3", fileName = "61.mp3",
            folderPath = "/m", sizeBytes = 1000L, dateModifiedSec = 1L, format = "MP3",
            mimeType = "audio/mpeg", title = "Song A", album = "Best Of"
        )
        val a1 = com.example.domain.model.ArtistPlaylistGroup(
            artistName = "Sawano Hiroyuki",
            tracks = listOf(sampleTrack)
        )
        val a2 = com.example.domain.model.ArtistPlaylistGroup(
            artistName = "Hiroyuki Sawano",
            tracks = listOf(sampleTrack.copy(id = 62, contentUri = "u62"))
        )
        val a3 = com.example.domain.model.ArtistPlaylistGroup(
            artistName = "Ikimonogakari",
            tracks = listOf(sampleTrack.copy(id = 63, contentUri = "u63", album = "Other"))
        )

        val found = DuplicateAnalyzer.findProbableArtistDuplicates(listOf(a1, a2, a3), emptySet())
        assertEquals(1, found.size)
        assertEquals("ARTIST", found[0].entityKind)

        val dismissed = setOf(found[0].pairKey)
        val afterDismiss = DuplicateAnalyzer.findProbableArtistDuplicates(listOf(a1, a2, a3), dismissed)
        assertTrue(afterDismiss.isEmpty())
    }

    @Test
    fun `identification filters accurately classify tracks and profiles`() {
        val far = TrackEntity(
            id = 71, contentUri = "u71", filePath = "/m/71.mp3", fileName = "71.mp3",
            folderPath = "/m", sizeBytes = 1000L, dateModifiedSec = 1L, format = "MP3",
            mimeType = "audio/mpeg", title = "Unknown Track"
        )
        val partial = far.copy(
            id = 72,
            artist = "TK",
            recognitionMode = RecognitionMode.ANIME,
            modeValidated = true
        )
        val complete = partial.copy(
            id = 73,
            artworkRemoteUrl = "https://example.com/art.jpg",
            syncedLyricsLrc = "[00:01.00]oshiete oshiete"
        )

        assertTrue(far.matchesIdentificationFilter(com.example.domain.model.IdentificationFilter.FAR_FROM_COMPLETE))
        assertFalse(far.matchesIdentificationFilter(com.example.domain.model.IdentificationFilter.PARTIAL))
        assertTrue(partial.matchesIdentificationFilter(com.example.domain.model.IdentificationFilter.PARTIAL))
        assertTrue(complete.matchesIdentificationFilter(com.example.domain.model.IdentificationFilter.COMPLETE))
        assertTrue(far.matchesIdentificationFilter(com.example.domain.model.IdentificationFilter.ALL))

        val personalComplete = com.example.domain.model.PersonalPlaylistGroup(
            playlist = com.example.data.local.PersonalPlaylistEntity(
                id = 1L,
                name = "Favoris",
                imageRemoteUrl = "https://example.com/fav.jpg"
            ),
            tracks = listOf(complete)
        )
        assertTrue(personalComplete.completeness.isComplete)
        assertTrue(
            matchesProfileIdentificationFilter(
                personalComplete.completeness,
                personalComplete.tracks,
                com.example.domain.model.IdentificationFilter.COMPLETE
            )
        )
        assertFalse(
            matchesProfileIdentificationFilter(
                personalComplete.completeness,
                personalComplete.tracks,
                com.example.domain.model.IdentificationFilter.FAR_FROM_COMPLETE
            )
        )
    }

    @Test
    fun `probable artist duplicates with identical normalized forms yield distinct pairKeys`() {
        val baseTrack = TrackEntity(
            id = 81, contentUri = "u81", filePath = "/m/81.mp3", fileName = "81.mp3",
            folderPath = "/m", sizeBytes = 1000L, dateModifiedSec = 1L, format = "MP3",
            mimeType = "audio/mpeg", title = "Theme", album = "Soundtrack"
        )
        val artists = listOf(
            com.example.domain.model.ArtistPlaylistGroup(artistName = "A.B", tracks = listOf(baseTrack)),
            com.example.domain.model.ArtistPlaylistGroup(artistName = "A-B", tracks = listOf(baseTrack.copy(id = 82, contentUri = "u82"))),
            com.example.domain.model.ArtistPlaylistGroup(artistName = "AB", tracks = listOf(baseTrack.copy(id = 83, contentUri = "u83")))
        )

        val candidates = DuplicateAnalyzer.findProbableArtistDuplicates(artists, emptySet())
        assertEquals(3, candidates.size)
        assertEquals(candidates.size, candidates.map { it.pairKey }.toSet().size)
    }

    @Test
    fun `duplicate analyzer gracefully handles hashResolver exceptions`() {
        val t1 = TrackEntity(
            id = 91, contentUri = "bad_uri_1", filePath = "/m/91.mp3", fileName = "91.mp3",
            folderPath = "/m", sizeBytes = 3_000_000L, dateModifiedSec = 1L, format = "MP3",
            mimeType = "audio/mpeg", bitrateKbps = 320, durationMs = 200_000L,
            title = "Same Song", artist = "Artist X"
        )
        val t2 = t1.copy(id = 92, contentUri = "bad_uri_2", filePath = "/d/92.mp3", fileName = "92.mp3")

        val groups = DuplicateAnalyzer.analyze(listOf(t1, t2)) {
            throw SecurityException("Permission denied on URI")
        }
        assertTrue(groups.isNotEmpty())
        assertEquals(groups.size, groups.map { it.id }.toSet().size)
    }

    @Test
    fun `probable work duplicate tracker detects close works per category and respects dismissed pairs`() {
        val t1 = TrackEntity(
            id = 101, contentUri = "u101", filePath = "/m/101.mp3", fileName = "101.mp3",
            folderPath = "/m", sizeBytes = 1000L, dateModifiedSec = 1L, format = "MP3",
            mimeType = "audio/mpeg", title = "OP 1", artist = "Linked Horizon"
        )
        val anime1 = com.example.domain.model.AnimePlaylistGroup(
            animeTitle = "Shingeki no Kyojin",
            workCategory = com.example.domain.model.WorkCategory.ANIME,
            openings = listOf(t1)
        )
        val anime2 = com.example.domain.model.AnimePlaylistGroup(
            animeTitle = "Shingeki no Kyojjin",
            workCategory = com.example.domain.model.WorkCategory.ANIME,
            openings = listOf(t1.copy(id = 102, contentUri = "u102"))
        )
        // Same name in SERIES should NOT match ANIME
        val seriesDifferentCat = com.example.domain.model.AnimePlaylistGroup(
            animeTitle = "Shingeki no Kyojin",
            workCategory = com.example.domain.model.WorkCategory.SERIES,
            osts = listOf(t1.copy(id = 103, contentUri = "u103"))
        )
        val film1 = com.example.domain.model.AnimePlaylistGroup(
            animeTitle = "Your Name",
            workCategory = com.example.domain.model.WorkCategory.FILM,
            osts = listOf(t1.copy(id = 104, contentUri = "u104", artist = "RADWIMPS"))
        )
        val film2 = com.example.domain.model.AnimePlaylistGroup(
            animeTitle = "Your Name (2016)",
            workCategory = com.example.domain.model.WorkCategory.FILM,
            osts = listOf(t1.copy(id = 105, contentUri = "u105", artist = "RADWIMPS"))
        )

        val detected = DuplicateAnalyzer.findProbableWorkDuplicates(
            works = listOf(anime1, anime2, seriesDifferentCat, film1, film2),
            dismissedPairKeys = emptySet()
        )
        assertEquals(2, detected.size)
        assertTrue(detected.any { it.entityKind == "ANIME" })
        assertTrue(detected.any { it.entityKind == "FILM" })
        assertFalse(detected.any { it.entityKind == "SERIES" })

        val afterDismiss = DuplicateAnalyzer.findProbableWorkDuplicates(
            works = listOf(anime1, anime2, seriesDifferentCat, film1, film2),
            dismissedPairKeys = setOf(detected.first().pairKey)
        )
        assertEquals(1, afterDismiss.size)
    }
}

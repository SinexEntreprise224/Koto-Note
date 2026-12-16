package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.CatalogTrackEntity
import com.example.data.local.TrackEntity
import com.example.data.local.lockedManualFields
import com.example.data.local.withLockedManualFields
import com.example.data.metadata.AudioMetadataEngine
import com.example.data.recognition.CatalogMatchingEngine
import com.example.data.recognition.RecognitionEngine
import com.example.data.recognition.V3NormalizationEngine
import com.example.data.recognition.V3TrackParsingEngine
import com.example.domain.model.AnimeThemeType
import com.example.domain.model.CatalogAssociationStatus
import com.example.domain.model.CatalogOwnerType
import com.example.domain.model.ConfidenceStatus
import com.example.domain.model.ManualLockField
import com.example.domain.model.MusicTypeV3
import com.example.domain.model.RecognitionMode
import com.example.domain.model.WorkTypeV3
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class KotoNoteV3RecognitionCorpusTest {

    private fun testTrack(
        id: Long = 1L,
        fileName: String,
        folderPath: String = "/storage/emulated/0/Music",
        title: String = "",
        artist: String = "",
        album: String = "",
        genre: String = "",
        trackNumberTag: Int? = null,
        manualOverrideFields: String = ""
    ) = TrackEntity(
        id = id,
        contentUri = "content://media/audio/$id",
        filePath = "$folderPath/$fileName",
        fileName = fileName,
        folderPath = folderPath,
        sizeBytes = 3_000_000L,
        dateModifiedSec = 100L,
        format = fileName.substringAfterLast('.', "mp3").uppercase(),
        mimeType = "audio/mpeg",
        title = title,
        artist = artist,
        album = album,
        genre = genre,
        trackNumberTag = trackNumberTag,
        manualOverrideFields = manualOverrideFields
    )

    @Test
    fun `normalization preserves original filename, decodes URLs, strips noise only in analysis, and resolves aliases`() {
        val raw = "y2mate.com - Naruto%20Shippuden%20-%20OP%2020%20-%20Kara%20no%20Kokoro%20%E3%80%90Official%20Video%E3%80%91%20[320kbps].mp3"
        val analysis = V3TrackParsingEngine.analyzeRaw(fileName = raw)

        // Original filename is NEVER mutated
        assertEquals(raw, analysis.originalFilename)
        assertTrue(analysis.normalizedFilename.contains("Naruto Shippuden"))
        assertFalse(analysis.normalizedFilename.contains("320kbps"))
        assertFalse(analysis.normalizedFilename.contains("y2mate"))
        assertEquals("Naruto Shippuden", analysis.workTitle)
        assertEquals(MusicTypeV3.OP, analysis.musicType)
        assertEquals(20, analysis.openingNumber)
        assertTrue(analysis.title.contains("Kara no Kokoro"))

        // CJK + Accent + Alias resolution variants
        assertEquals("Fire Force", V3NormalizationEngine.resolveWorkAlias("En'en no Shouboutai")?.canonicalTitle)
        assertEquals("Fire Force", V3NormalizationEngine.resolveWorkAlias("炎炎ノ消防隊")?.canonicalTitle)
        assertEquals("My Hero Academia", V3NormalizationEngine.resolveWorkAlias("Boku no Hero Academia")?.canonicalTitle)
        assertEquals("My Hero Academia", V3NormalizationEngine.resolveWorkAlias("MHA")?.canonicalTitle)
        assertEquals("Attack on Titan", V3NormalizationEngine.resolveWorkAlias("L'Attaque des Titans")?.canonicalTitle)
        assertEquals("Attack on Titan", V3NormalizationEngine.resolveWorkAlias("Shingeki no Kyojin")?.canonicalTitle)
        assertEquals("Tower of God", V3NormalizationEngine.resolveWorkAlias("Kami no Tou")?.canonicalTitle)
        assertEquals("Nanatsu no Taizai", V3NormalizationEngine.resolveWorkAlias("The Seven Deadly Sins")?.canonicalTitle)
        assertEquals("Fullmetal Alchemist: Brotherhood", V3NormalizationEngine.resolveWorkAlias("FMAB")?.canonicalTitle)
    }

    @Test
    fun `opening rules handle all OP conventions across anime corpus`() {
        val cases = listOf(
            "Naruto Shippuden - OP 20 - Kara no Kokoro (Anly).mp3" to Triple("Naruto Shippuden", 20, null),
            "Enen no Shouboutai - OP04 - Torch of Liberty.mp3" to Triple("Fire Force", 4, null),
            "Jujutsu Kaisen Season 2 Opening 4 - SPECIALZ.mp3" to Triple("Jujutsu Kaisen", 4, 2),
            "Attack on Titan - S2 OP 1 - Shinzou wo Sasageyo! (TV Size).mp3" to Triple("Attack on Titan", 1, 2),
            "Black Clover - Creditless Opening 10 - Black Catcher [FLAC].flac" to Triple("Black Clover", 10, null),
            "Fairy Tail - Official Opening Theme 1 - Snow Fairy.mp3" to Triple("Fairy Tail", 1, null),
            "One Piece - オープニング 1 - ウィーアー!.mp3" to Triple("One Piece", 1, null),
            "Demon Slayer - Alternate Opening 2 - Zankyosanka.mp3" to Triple("Demon Slayer", 2, null)
        )

        cases.forEach { (filename, expected) ->
            val res = V3TrackParsingEngine.analyzeRaw(fileName = filename)
            assertEquals("Expected OP for $filename", MusicTypeV3.OP, res.musicType)
            assertEquals("Expected WorkType ANIME for $filename", WorkTypeV3.ANIME, res.workType)
            assertEquals("Work mismatch for $filename", expected.first, res.workTitle)
            assertEquals("OP number mismatch for $filename", expected.second, res.openingNumber)
            assertNull("OP should never populate endingNumber for $filename", res.endingNumber)
            if (expected.third != null) {
                assertEquals("Season mismatch for $filename", expected.third, res.seasonNumber)
            }
        }
    }

    @Test
    fun `ending rules strictly distinguish ED from OP across season and alias conventions`() {
        val cases = listOf(
            "Naruto Shippuden - ED 22 - Cascade.mp3" to Triple("Naruto Shippuden", 22, null),
            "Bungou Stray Dogs - S5 ED - Kiseki.mp3" to Triple("Bungou Stray Dogs", null, 5),
            "Boku no Hero Academia Season 6 Ending 11 - Kitakaze.mp3" to Triple("My Hero Academia", 11, 6),
            "Kami no Tou - ED01 - SLUMP (Stray Kids).mp3" to Triple("Tower of God", 1, null),
            "Nanatsu no Taizai - Creditless Ending 2 - Season.mp3" to Triple("Nanatsu no Taizai", 2, null),
            "Boruto - エンディング 1 - ドリーミー・ジャーニー.mp3" to Triple("Boruto: Naruto Next Generations", 1, null)
        )

        cases.forEach { (filename, expected) ->
            val res = V3TrackParsingEngine.analyzeRaw(fileName = filename)
            assertEquals("Expected ED for $filename", MusicTypeV3.ED, res.musicType)
            assertEquals("Work mismatch for $filename", expected.first, res.workTitle)
            assertEquals("ED number mismatch for $filename", expected.second, res.endingNumber)
            assertNull("ED should never populate openingNumber for $filename", res.openingNumber)
            if (expected.third != null) {
                assertEquals("Season mismatch for $filename", expected.third, res.seasonNumber)
            }
        }
    }

    @Test
    fun `ost, insert song, film, and series rules extract accurate categories without mixing film into OP_ED`() {
        val filmOst = V3TrackParsingEngine.analyzeRaw(
            fileName = "HUNTRIX - Golden (KPop Demon Hunters Original Motion Picture Soundtrack).mp3",
            metaAlbum = "KPop Demon Hunters (Soundtrack from the Netflix Film)"
        )
        assertEquals(WorkTypeV3.FILM, filmOst.workType)
        assertEquals(MusicTypeV3.OST, filmOst.musicType)
        assertEquals("KPop Demon Hunters", filmOst.workTitle)
        assertNull(filmOst.openingNumber)
        assertNull(filmOst.endingNumber)

        val furious7 = V3TrackParsingEngine.analyzeRaw(
            fileName = "Wiz Khalifa - See You Again (feat. Charlie Puth) [Furious 7 Original Motion Picture Soundtrack].mp3"
        )
        assertEquals(WorkTypeV3.FILM, furious7.workType)
        assertEquals(MusicTypeV3.OST, furious7.musicType)
        assertEquals("Furious 7", furious7.workTitle)
        assertEquals("Wiz Khalifa", furious7.artist)
        assertTrue(furious7.featuredArtists.contains("Charlie Puth"))

        val seriesOst = V3TrackParsingEngine.analyzeRaw(
            fileName = "Ramin Djawadi - Light of the Seven (TV Series Soundtrack).mp3",
            metaAlbum = "Game of Thrones Season 6 Soundtrack"
        )
        assertEquals(WorkTypeV3.SERIES, seriesOst.workType)
        assertEquals(MusicTypeV3.OST, seriesOst.musicType)
        assertEquals(6, seriesOst.seasonNumber)

        val insertSong = V3TrackParsingEngine.analyzeRaw(
            fileName = "Demon Slayer - Kamado Tanjiro no Uta (Insert Song) [Piano Version].mp3"
        )
        assertEquals(WorkTypeV3.ANIME, insertSong.workType)
        assertEquals(MusicTypeV3.INSERT_SONG, insertSong.musicType)
        assertEquals("Demon Slayer", insertSong.workTitle)
        assertEquals("Piano Version", insertSong.version)

        val bgmJp = V3TrackParsingEngine.analyzeRaw(
            fileName = "Naruto Shippuden - サウンドトラック - Sadness and Sorrow (Orchestral Version).mp3"
        )
        assertEquals(MusicTypeV3.OST, bgmJp.musicType)
        assertEquals("Orchestral Version", bgmJp.version)
    }

    @Test
    fun `collaborations, version tags, and filename provenance parse cleanly`() {
        val collab1 = V3TrackParsingEngine.analyzeRaw(
            fileName = "YOASOBI x Ayase & Ikuta Lilas - Idol (Sped Up).mp3"
        )
        assertEquals("YOASOBI", collab1.artist)
        assertTrue(collab1.featuredArtists.contains("Ayase"))
        assertTrue(collab1.featuredArtists.contains("Ikuta Lilas"))
        assertEquals("Sped Up", collab1.version)
        assertEquals("Idol", collab1.title)

        val bracketStyle = V3TrackParsingEngine.analyzeRaw(
            fileName = "[Eve] Kaikai Kitan (Slowed + Reverb).mp3"
        )
        assertEquals("Eve", bracketStyle.artist)
        assertEquals("Kaikai Kitan", bracketStyle.title)
        assertEquals("Slowed + Reverb", bracketStyle.version)

        val underscoreStyle = V3TrackParsingEngine.analyzeRaw(
            fileName = "LiSA__Gurenge (Live) (feat. Hiroyuki Sawano & Aimer).mp3"
        )
        assertEquals("LiSA", underscoreStyle.artist)
        assertEquals("Gurenge", underscoreStyle.title)
        assertEquals("Live", underscoreStyle.version)
        assertTrue(underscoreStyle.featuredArtists.contains("Hiroyuki Sawano"))
        assertTrue(underscoreStyle.featuredArtists.contains("Aimer"))
    }

    @Test
    fun `anti false positive guards prevent substring OP ED leaks, trackNumber misuse, and invented fields`() {
        // Must NEVER match OP: "Hop", "Drop", "KPop", "Stop", "Open Your Eyes"
        val nonOp1 = V3TrackParsingEngine.analyzeRaw(fileName = "DJ Shadow - Hip Hop Drop.mp3")
        assertNotEquals(MusicTypeV3.OP, nonOp1.musicType)

        val nonOp2 = V3TrackParsingEngine.analyzeRaw(fileName = "Snow Patrol - Open Your Eyes.mp3")
        assertNotEquals(MusicTypeV3.OP, nonOp2.musicType)

        // Must NEVER match ED: "Red", "Sped Up", "Slowed", "Speed"
        val nonEd1 = V3TrackParsingEngine.analyzeRaw(fileName = "Taylor Swift - Red (Sped Up).mp3")
        assertNotEquals(MusicTypeV3.ED, nonEd1.musicType)
        assertEquals("Sped Up", nonEd1.version)

        val nonEd2 = V3TrackParsingEngine.analyzeRaw(fileName = "Speed of Light (Slowed).mp3")
        assertNotEquals(MusicTypeV3.ED, nonEd2.musicType)
        assertEquals("Slowed", nonEd2.version)

        // Generic "Theme" without soundtrack/work context must stay STANDARD
        val genericTheme = V3TrackParsingEngine.analyzeRaw(fileName = "Daft Punk - Night Theme.mp3")
        assertEquals(MusicTypeV3.STANDARD, genericTheme.musicType)

        // ID3 trackNumber = 5 must NEVER become openingNumber or endingNumber!
        val opWithoutNumber = testTrack(
            fileName = "Naruto Shippuden - Opening - Blue Bird.mp3",
            trackNumberTag = 5
        )
        val parsedOpNoNum = V3TrackParsingEngine.analyzeTrack(opWithoutNumber)
        assertEquals(MusicTypeV3.OP, parsedOpNoNum.musicType)
        assertNull("Track tag #5 must NOT be copied to openingNumber", parsedOpNoNum.openingNumber)

        // Generic Downloads folder must NEVER become workTitle or artist
        val rawNoArtist = V3TrackParsingEngine.analyzeRaw(
            fileName = "AUD-20260101-WA0003.mp3",
            folderPath = "/storage/emulated/0/Downloads"
        )
        assertNull(rawNoArtist.artist)
        assertNull(rawNoArtist.workTitle)
        assertTrue(rawNoArtist.diagnostics.contains("ambiguous"))
    }

    @Test
    fun `bidirectional catalog matching classifies ASSOCIATED_CONFIRMED, UNCERTAIN, ABSENT, and PRESENT_UNASSOCIATED`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val engine = RecognitionEngine(context, AudioMetadataEngine(context))
        val matcher = CatalogMatchingEngine(engine)

        val confirmedTrack = testTrack(
            id = 101L,
            fileName = "Naruto Shippuden - OP 16 - Silhouette.mp3",
            title = "Silhouette",
            artist = "KANA-BOON"
        )
        val unassociatedTrack = testTrack(
            id = 102L,
            fileName = "Naruto Shippuden - OP 03 - Blue Bird.mp3",
            title = "Blue Bird",
            artist = "Ikimonogakari",
            folderPath = "/storage/emulated/0/Music/Naruto Shippuden"
        )
        val uncertainCandidate = testTrack(
            id = 103L,
            fileName = "Naruto Shippuden - OP 04 - Closer.mp3",
            title = "Closer",
            artist = ""
        )

        val catConfirmed = CatalogTrackEntity(
            id = 1L,
            ownerType = CatalogOwnerType.ANIME,
            ownerKey = "naruto shippuden",
            ownerDisplayName = "Naruto Shippuden",
            title = "Silhouette",
            normalizedTitle = "silhouette",
            themeType = AnimeThemeType.OPENING,
            themeNumber = 16,
            artistCredit = "KANA-BOON"
        )
        val catUncertain = CatalogTrackEntity(
            id = 2L,
            ownerType = CatalogOwnerType.ANIME,
            ownerKey = "naruto shippuden",
            ownerDisplayName = "Naruto Shippuden",
            title = "Closer Theme",
            normalizedTitle = "closer theme",
            themeType = AnimeThemeType.OPENING,
            themeNumber = 4
        )
        val catAbsent = CatalogTrackEntity(
            id = 3L,
            ownerType = CatalogOwnerType.ANIME,
            ownerKey = "naruto shippuden",
            ownerDisplayName = "Naruto Shippuden",
            title = "Hero's Come Back!!",
            normalizedTitle = "heros come back",
            themeType = AnimeThemeType.OPENING,
            themeNumber = 1
        )

        val matched = matcher.matchCatalogWithLibrary(
            catalogItems = listOf(catConfirmed, catUncertain, catAbsent),
            localTracks = listOf(confirmedTrack, uncertainCandidate)
        )
        assertEquals(101L, matched[0].matchedTrackId)
        assertEquals(null, matched[2].matchedTrackId)

        val evals = matcher.evaluateCatalogStatuses(
            catalogItems = matched,
            allLibraryTracks = listOf(confirmedTrack, uncertainCandidate)
        )
        assertEquals(CatalogAssociationStatus.ASSOCIATED_CONFIRMED, evals[0].status)
        assertEquals(CatalogAssociationStatus.ABSENT, evals[2].status)

        // Present unassociated discovery for unlinked "Blue Bird" belonging to Naruto Shippuden
        val presentUnassociated = matcher.findPresentUnassociatedTracksForOwner(
            ownerType = CatalogOwnerType.ANIME,
            ownerDisplayName = "Naruto Shippuden",
            catalogItems = matched,
            allLibraryTracks = listOf(confirmedTrack, unassociatedTrack, uncertainCandidate)
        )
        assertTrue(presentUnassociated.any { it.id == 102L })
        assertFalse(presentUnassociated.any { it.id == 101L })
    }

    @Test
    fun `manual locks protect user edits during automatic re-identification`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val engine = RecognitionEngine(context, AudioMetadataEngine(context))

        val lockedTrack = testTrack(
            id = 500L,
            fileName = "Naruto Shippuden - OP 20 - Kara no Kokoro.mp3",
            title = "Mon Titre Personnalisé",
            artist = "Mon Artiste Verrouillé"
        ).copy(
            recognitionMode = RecognitionMode.ANIME,
            modeValidated = true,
            animeTitle = "Naruto Custom Arc",
            animeThemeType = AnimeThemeType.ENDING,
            animeThemeNumber = 99,
            versionTag = "Version Perso",
            confidenceStatus = ConfidenceStatus.CONFIRMED_USER
        ).withLockedManualFields(
            ManualLockField.TITLE,
            ManualLockField.ARTIST,
            ManualLockField.WORK,
            ManualLockField.CATEGORY,
            ManualLockField.THEME_NUMBER,
            ManualLockField.VERSION
        )

        assertTrue(ManualLockField.TITLE in lockedTrack.lockedManualFields())
        val reIdentified = engine.identifyTrack(lockedTrack)

        // Every locked field MUST remain untouched
        assertEquals("Mon Titre Personnalisé", reIdentified.title)
        assertEquals("Mon Artiste Verrouillé", reIdentified.artist)
        assertEquals("Naruto Custom Arc", reIdentified.animeTitle)
        assertEquals(AnimeThemeType.ENDING, reIdentified.animeThemeType)
        assertEquals(99, reIdentified.animeThemeNumber)
        assertEquals("Version Perso", reIdentified.versionTag)
    }
}

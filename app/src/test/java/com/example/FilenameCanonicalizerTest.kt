package com.example

import com.example.data.recognition.FilenameCanonicalizer
import com.example.data.recognition.V3TrackParsingEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Motifs réels de noms de fichiers (téléchargeurs, KuGou, Samsung, Xender, Telegram). */
class FilenameCanonicalizerTest {

    private fun c(s: String) = FilenameCanonicalizer.canonicalize(s)

    @Test fun stripsBitrateAndCopyCounters() {
        assertEquals("Vanessa Carlton - A Thousand Miles", c("Vanessa_Carlton_-_A_Thousand_Miles(256k)"))
        assertEquals("Song Name", c("Song Name (128k) (1)"))
        assertEquals("Artist - Song", c("Artist_-_Song(251)"))
    }

    @Test fun stripsKugouQualityAndContainerTail() {
        assertEquals("AiNA THE END - Blue Shining Star", c("AiNA THE END - Blue Shining Star_MQ.kgg"))
        assertEquals("OneRepublic - Counting Stars", c("OneRepublic - Counting Stars.kgm"))
        assertEquals("Aqua Timez - Velonica", c("Aqua Timez - Velonica_HQ.kgg"))
    }

    @Test fun decodesUnderscoreStyleAndDropsOfficialNoise() {
        assertEquals("24kGoldn - Mood ft. iann dior", c("24kGoldn_-_Mood__Official_Video__ft._iann_dior(256k)"))
        assertEquals("Clean Bandit - Rockabye feat. Sean Paul, Anne-Marie", c("Clean_Bandit_-_Rockabye__Lyrics__feat._Sean_Paul___Anne-Marie(251)"))
    }

    @Test fun restoresApostrophesFromUnderscores() {
        assertEquals("Jennifer Lopez - Ain't Your Mama", c("Jennifer_Lopez_-_Ain_t_Your_Mama__Lyrics_(128k)"))
        assertEquals("Macklemore Ryan Lewis - Can't Hold Us feat. Ray Dalton", c("Macklemore___Ryan_Lewis_-_Can_t_Hold_Us__Lyrics__ft._Ray_Dalton(256k)").replace(" ft. ", " feat. "))
    }

    @Test fun reordersTripleSpaceTitleArtist() {
        assertEquals("Zaho - Doucement", c("Doucement   Zaho"))
        assertEquals("Kenshi Yonezu - KICK BACK", c("KICK BACK   Kenshi Yonezu"))
    }

    @Test fun removesSpamPrefixAndSites() {
        assertEquals("Ayra Starr - Rush", c("4393_Ayra Starr - Rush TERRE2BUZZ.COM (1)"))
        assertEquals("Toca Toca", c("Toca Toca(PagalWorld.com.cm)"))
    }

    @Test fun dropsChineseTranslationAfterJapaneseTitleOnly() {
        assertEquals("米津玄師 - ピースサイン", c("米津玄師 - ピースサイン (V字手势)_SQ.kgg"))
        // "(feat.…)" et "(Live)" sont conservés
        assertTrue(c("RADWIMPS、十明 - すずめ (铃芽)(feat.十明)_SQ.kgg").contains("feat.十明"))
        assertTrue(c("GAI周延、戴佩妮 - 用情 (Live).kgg").contains("(Live)"))
    }

    @Test fun keepsRealTitlesUntouched() {
        assertEquals("Radiohead - Creep", c("Radiohead - Creep"))
        assertEquals("India Arie - Video", c("India Arie - Video"))
    }

    @Test fun detectsNonMusicRecordings() {
        assertTrue(FilenameCanonicalizer.isLikelyNonMusic("AUD-20260112-WA0007.mp3"))
        assertTrue(FilenameCanonicalizer.isLikelyNonMusic("4_5800928979124845711.m4a"))
        assertTrue(FilenameCanonicalizer.isLikelyNonMusic("Voix 260721_211033.m4a"))
        assertTrue(FilenameCanonicalizer.isLikelyNonMusic("Enregistrement d'appel Contact_251203_200722.m4a"))
        assertFalse(FilenameCanonicalizer.isLikelyNonMusic("Radiohead - Creep.mp3"))
        assertFalse(FilenameCanonicalizer.isLikelyNonMusic("Voix du silence.mp3"))
    }

    @Test fun v3AnalysisUsesCanonicalNameButKeepsOriginalFilename() {
        val a = V3TrackParsingEngine.analyzeRaw(fileName = "Clean_Bandit_-_Rockabye__Lyrics__feat._Sean_Paul___Anne-Marie(251).mp3")
        assertEquals("Clean Bandit", a.artist)
        assertEquals("Rockabye", a.title)
        assertTrue(a.originalFilename.contains("(251)"))
        val k = V3TrackParsingEngine.analyzeRaw(fileName = "Aqua Timez - Velonica_HQ.kgg.flac")
        assertEquals("Aqua Timez", k.artist)
        assertEquals("Velonica", k.title)
    }

    @Test fun stripsLeadingTrackNumbersWithoutTouchingNumericTitles() {
        assertEquals("Daft Punk - Get Lucky", c("01 - Daft Punk - Get Lucky"))
        assertEquals("Muse - Uprising", c("02. Muse - Uprising"))
        assertEquals("7 Rings", c("7 Rings"))
        assertEquals("21 Guns", c("21 Guns"))
    }

    @Test fun nonMusicFilesAreSkippedByRecognitionEngineMarker() {
        assertTrue(FilenameCanonicalizer.isMarkedNonMusic(FilenameCanonicalizer.NON_MUSIC_ATTEMPTS))
        assertFalse(FilenameCanonicalizer.isMarkedNonMusic(3))
    }
}

package com.example

import com.example.data.local.TrackEntity
import com.example.data.recognition.AnimeArtistExclusionTracker
import com.example.data.recognition.FilenameCanonicalizer
import com.example.data.recognition.LocalConflictTrackers
import com.example.domain.model.NameSimilarity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Tracker 3 (cohérence locale, zéro réseau) sur des noms de fichiers réels. */
class LocalConsistencyTrackerTest {

    private fun track(id: Long, fileName: String, title: String, artist: String, attempts: Int = 0) = TrackEntity(
        id = id,
        contentUri = "content://t/$id",
        filePath = "/storage/emulated/0/Download/$fileName",
        fileName = fileName,
        folderPath = "/storage/emulated/0/Download",
        sizeBytes = 1L,
        dateModifiedSec = 1L,
        format = "MP3",
        mimeType = "audio/mpeg",
        bitrateKbps = 256,
        durationMs = 200_000L,
        title = title,
        artist = artist,
        researchAttempts = attempts
    )

    private val same: (String, String) -> Boolean =
        { a, b -> NameSimilarity.normalize(a) == NameSimilarity.normalize(b) }

    private fun run(vararg t: TrackEntity) = LocalConflictTrackers.verifyLocalConsistency(
        tracks = t.toList(),
        workCorpus = AnimeArtistExclusionTracker.buildCorpus(emptyList()),
        artistMatchesFn = same
    ).updatedTracks.associateBy { it.id }

    @Test
    fun restoresBlankArtistAndCleansLegacyNoisyTitle() {
        val res = run(
            track(1, "Maroon_5_-_Sugar__Official_Music_Video_(256k).mp3", "Sugar (256k)", "Unknown")
        )
        assertEquals("Maroon 5", res[1L]?.artist)
        assertEquals("Sugar", res[1L]?.title)
    }

    @Test
    fun rawFilenameStoredAsTitleKeepsOnlyTheSongTitle() {
        val res = run(track(4, "Drake_-_One_Dance__Lyrics__ft._Wizkid___Kyla(256k).mp3", "Drake_-_One_Dance__Lyrics__ft._Wizkid___Kyla(256k)", "Drake"))
        assertEquals("One Dance", res[4L]?.title)
    }

    @Test
    fun cleansKugouResidueInStoredTitle() {
        val res = run(track(2, "Aqua Timez - Velonica_HQ.kgg.flac", "Velonica_HQ.kgg", "Aqua Timez"))
        assertEquals("Velonica", res[2L]?.title)
    }

    @Test
    fun skipsFilesMarkedAsNonMusic() {
        val res = run(
            track(3, "Voix 260721_211033.m4a", "", "Unknown", attempts = FilenameCanonicalizer.NON_MUSIC_ATTEMPTS)
        )
        assertTrue(res.isEmpty())
    }

    @Test
    fun rawThemeTitleAndCorruptedIdentityAreRepairedFromFilename() {
        val res = run(
            track(10, "My_Hero_Academia_-_Opening_6___Polaris(256k).mp3", "My Hero Academia - Opening 6 Polaris", ""),
            track(11, "なとり_-_プロポーズ(256k).mp3", "なとり_-_プロポーズ(256k)", ""),
            track(12, "Attack_on_Titan_Season_3_Ending_with_Lyrics__English_Sub_____Requiem_der_Morgenröte_(256k).mp3",
                "English Sub Requiem der Morgenröte", "with Lyrics"),
            track(13, "“Path”_KPop_Demon_Hunters__Soundtrack_from_the_Netflix_Film____Jokers(0).mp3",
                "from the Netflix Film Jokers", "Path"),
            track(14, "ロクデナシ「雨景色」__Rokudenashi_-_The_Shape_of_Rain【Official_Music_Video】(256k).mp3",
                "The Shape of Rain", "ロクデナシ\"雨景色\" Rokudenashi")
        )
        assertEquals("Polaris", res.getValue(10).title)
        assertEquals("プロポーズ", res.getValue(11).title)
        assertEquals("なとり", res.getValue(11).artist)
        assertEquals("Requiem der Morgenröte", res.getValue(12).title)
        assertEquals("", res.getValue(12).artist)
        assertEquals("Path", res.getValue(13).title)
        assertEquals("Jokers", res.getValue(13).artist)
        assertEquals("ロクデナシ", res.getValue(14).artist)
    }
}

package com.example

import com.example.data.local.TrackEntity
import com.example.domain.discover.DiscoverEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DiscoverEngineTest {
    private fun t(id: Long, artist: String, work: String? = null, plays: Int = 0, last: Long = 0, size: Long = 1000, fmt: String = "MP3") =
        TrackEntity(
            id = id, contentUri = "c$id", filePath = "/m/$id.mp3", fileName = "$id.mp3", folderPath = "/m",
            sizeBytes = size, dateModifiedSec = 0, format = fmt, mimeType = "audio/mpeg", title = "T$id", artist = artist,
            animeTitle = work, playCount = plays, lastPlayedAt = last
        )

    @Test fun similarPrefersSameArtistThenSameWork() {
        val seed = t(1, "Ado", work = "One Piece", plays = 3, last = 10)
        val all = listOf(seed, t(2, "Ado"), t(3, "Autre", work = "One Piece"), t(4, "Inconnu"))
        assertEquals(listOf(2L, 3L), DiscoverEngine.similarTo(seed, all).map { it.id })
    }

    @Test fun seedIsLastPlayed() {
        val all = listOf(t(1, "A", plays = 9, last = 5), t(2, "B", plays = 1, last = 50))
        assertEquals(2L, DiscoverEngine.pickSeed(all)?.id)
    }

    @Test fun neverPlayedAndRediscover() {
        val now = 100L * 24 * 3600 * 1000
        val all = listOf(t(1, "A"), t(2, "B", plays = 5, last = 1), t(3, "C", plays = 5, last = now - 1000))
        assertEquals(listOf(1L), DiscoverEngine.neverPlayed(all).map { it.id })
        assertEquals(listOf(2L), DiscoverEngine.toRediscover(all, now).map { it.id })
    }

    @Test fun storageReportSumsByFormat() {
        val r = DiscoverEngine.storageReport(listOf(t(1, "A", size = 3000), t(2, "B", size = 1000, fmt = "FLAC")))
        assertEquals(4000L, r.totalBytes)
        assertEquals("MP3", r.byFormat.first().label)
        assertTrue(DiscoverEngine.formatBytes(5L shl 20).contains("Mo"))
    }
}

package com.example

import android.content.Context
import androidx.media3.common.Player
import androidx.test.core.app.ApplicationProvider
import com.example.data.lyrics.LrcParser
import com.example.data.lyrics.SyncedLyricsCodec
import com.example.data.preferences.AppPreferencesDataStore
import com.example.domain.model.LrcLine
import com.example.player.PlaybackProgressState
import com.example.player.PlayerController
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PerformanceOptimizationTest {

    @Test
    fun `player controller enforces 30s persistence intervals and isolated progress state`() {
        assertEquals(30_000L, PlayerController.LISTENING_FLUSH_INTERVAL_MS)
        assertEquals(30_000L, PlayerController.POSITION_PERSIST_INTERVAL_MS)
        assertEquals(33L, PlayerController.TICKER_INTERVAL_MS)

        val context = ApplicationProvider.getApplicationContext<Context>()
        val controller = PlayerController(context)
        var persistedCount = 0
        controller.onPersistPlaybackPrefs = { _, _, _, _, _ ->
            persistedCount++
        }

        // Initial progressState and uiState are independent
        assertEquals(PlaybackProgressState(), controller.progressState.value)
        assertEquals(0L, controller.uiState.value.positionMs)

        // Calling flushPlaybackPersistence persists immediately without throwing when no track is loaded
        controller.flushPlaybackPersistence()
        assertEquals(1, persistedCount)
        controller.release()
    }

    @Test
    fun `uiSettingsFlow ignores playback position writes and emits on real ui changes`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = AppPreferencesDataStore(context)

        val emissions = mutableListOf<Int>()
        val collectJob = launch {
            prefs.uiSettingsFlow.take(2).collect { state ->
                emissions += state.libraryActiveTab
            }
        }
        var waitedMs = 0L
        while (emissions.isEmpty() && waitedMs < 2_000L) {
            delay(20L)
            waitedMs += 20L
        }
        assertEquals(listOf(0), emissions.toList())

        // Playback-only updates must NOT trigger a new uiSettingsFlow emission
        prefs.updatePlaybackState(
            shuffleEnabled = true,
            repeatMode = Player.REPEAT_MODE_ALL,
            playbackSpeed = 1.25f,
            lastTrackId = 42L,
            lastPositionMs = 15_000L
        )
        prefs.updatePlaybackState(
            shuffleEnabled = true,
            repeatMode = Player.REPEAT_MODE_ALL,
            playbackSpeed = 1.25f,
            lastTrackId = 42L,
            lastPositionMs = 45_000L
        )
        delay(100L)
        assertEquals(listOf(0), emissions.toList())

        // Changing a real UI tab triggers the second emission
        prefs.updateLibraryTab(2)
        collectJob.join()
        assertEquals(listOf(0, 2), emissions.toList())

        // Repeated identical scroll saves are deduplicated cleanly
        prefs.saveScrollPosition("tracks_list", 12, 48)
        prefs.saveScrollPosition("tracks_list", 12, 48)
        assertEquals(12, prefs.getCurrent().scrollPositions["tracks_list"]?.index)
        assertEquals(48, prefs.getCurrent().scrollPositions["tracks_list"]?.offset)
    }

    @Test
    fun `lrc parser binary search resolves edge cases accurately`() {
        assertEquals(-1, LrcParser.findActiveLineIndex(emptyList(), 0L))

        val lines = listOf(
            LrcLine(timestampMs = 5_000L, text = "Line 1", endTimestampMs = 10_000L),
            LrcLine(timestampMs = 10_000L, text = "Line 2", endTimestampMs = 15_000L),
            LrcLine(timestampMs = 15_000L, text = "Line 3", endTimestampMs = 20_000L),
            LrcLine(timestampMs = 30_000L, text = "Line 4", endTimestampMs = 35_000L)
        )

        // Before first line (even with +100ms lookahead)
        assertEquals(-1, LrcParser.findActiveLineIndex(lines, 0L))
        assertEquals(-1, LrcParser.findActiveLineIndex(lines, 4_899L))
        // Lookahead activates line at timestamp - 100ms
        assertEquals(0, LrcParser.findActiveLineIndex(lines, 4_900L))
        // Exact match & between lines
        assertEquals(0, LrcParser.findActiveLineIndex(lines, 5_000L))
        assertEquals(0, LrcParser.findActiveLineIndex(lines, 9_899L))
        assertEquals(1, LrcParser.findActiveLineIndex(lines, 9_900L))
        assertEquals(2, LrcParser.findActiveLineIndex(lines, 22_500L))
        // Past last line
        assertEquals(3, LrcParser.findActiveLineIndex(lines, 120_000L))
    }

    @Test
    fun `synced lyrics codec fast path and cache handle all formats and reject plain text`() {
        val standardLrc = """
            [ti:Gurenge]
            [ar:LiSA]
            [00:10.00]Tsuyoku nareru riyuu wo shitta
            [00:15.50]Boku wo tsurete susume
        """.trimIndent()
        val enhancedLrc = "[00:05.00]<00:05.00>Hello <00:05.50>karaoke"
        val metadataOnlyLrc = """
            [ti:Empty]
            [00:10.00]
            [00:20.00]   
        """.trimIndent()
        val plainLyrics = "Tsuyoku nareru riyuu wo shitta\nBoku wo tsurete susume"
        val srtLyrics = """
            1
            00:00:01,000 --> 00:00:04,000
            First subtitle
        """.trimIndent()
        val vttLyrics = """
            WEBVTT

            00:01.000 --> 00:03.500
            Second subtitle
        """.trimIndent()
        val ttmlLyrics = """
            <tt><body><div><p begin="1.5s" end="4.0s">TTML Line</p></div></body></tt>
        """.trimIndent()

        // First call computes; second call hits LRU cache
        repeat(2) {
            assertTrue(SyncedLyricsCodec.hasValidSyncedTimecodes(standardLrc))
            assertTrue(SyncedLyricsCodec.hasValidSyncedTimecodes(enhancedLrc))
            assertTrue(SyncedLyricsCodec.hasValidSyncedTimecodes(srtLyrics))
            assertTrue(SyncedLyricsCodec.hasValidSyncedTimecodes(vttLyrics))
            assertTrue(SyncedLyricsCodec.hasValidSyncedTimecodes(ttmlLyrics))

            assertFalse(SyncedLyricsCodec.hasValidSyncedTimecodes(metadataOnlyLrc))
            assertFalse(SyncedLyricsCodec.hasValidSyncedTimecodes(plainLyrics))
            assertFalse(SyncedLyricsCodec.hasValidSyncedTimecodes(""))
            assertFalse(SyncedLyricsCodec.hasValidSyncedTimecodes(null))
        }
    }
}

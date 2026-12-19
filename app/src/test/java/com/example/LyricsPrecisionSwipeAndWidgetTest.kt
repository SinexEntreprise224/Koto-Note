package com.example

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.TrackEntity
import com.example.data.lyrics.LyricsAggregator
import com.example.data.lyrics.SyncedLyricsCodec
import com.example.data.recognition.RecognitionEngine
import com.example.domain.model.ConfidenceStatus
import com.example.domain.model.RecognitionMode
import com.example.player.PlaybackProgressState
import com.example.player.PlaybackUiState
import com.example.ui.screens.PlayerScreen
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LyricsPrecisionSwipeAndWidgetTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleTrackWithLyrics() = TrackEntity(
        id = 77L,
        contentUri = "content://kotonote.test/audio/77",
        filePath = "/storage/emulated/0/Music/Ado - Usseewa.mp3",
        fileName = "Ado - Usseewa.mp3",
        folderPath = "/storage/emulated/0/Music",
        sizeBytes = 4_200_000L,
        dateModifiedSec = 1_700_000_000L,
        format = "MP3",
        mimeType = "audio/mpeg",
        bitrateKbps = 320,
        durationMs = 206_000L,
        title = "Usseewa",
        artist = "Ado",
        recognitionMode = RecognitionMode.CLASSIC_MUSIC,
        confidenceStatus = ConfidenceStatus.CONFIRMED_AUTO,
        syncedLyricsLrc = "[00:10.00]First line\n[00:16.50]Second line"
    )

    @Test
    fun `lyrics aggregator duration score penalizes tv size vs full size mismatches`() {
        assertEquals(18, LyricsAggregator.computeDurationScore(206_000L, 207_500L))
        assertEquals(12, LyricsAggregator.computeDurationScore(206_000L, 211_000L))
        assertEquals(-12, LyricsAggregator.computeDurationScore(206_000L, 220_000L))
        assertEquals(-35, LyricsAggregator.computeDurationScore(206_000L, 90_000L))
    }

    @Test
    fun `recognition engine titleMatches rejects short single-word substring false positives`() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val engine = RecognitionEngine(ctx, com.example.data.metadata.AudioMetadataEngine(ctx))
        assertTrue(engine.titleMatches("Forever", "Forever"))
        assertFalse(engine.titleMatches("Forever", "Forever Young"))
        assertFalse(engine.titleMatches("Love", "I Love You More Than Anything"))
        assertTrue(engine.titleMatches("Blue Bird", "Blue Bird (TV Size)"))
    }

    @Test
    fun `player screen swipe left and right switches tracks`() {
        var nextClicks = 0
        var prevClicks = 0
        val track = sampleTrackWithLyrics()

        composeRule.setContent {
            MaterialTheme {
                PlayerScreen(
                    playback = PlaybackUiState(currentTrack = track, isPlaying = true, durationMs = track.durationMs),
                    progressFlow = MutableStateFlow(PlaybackProgressState(positionMs = 12_000L, durationMs = track.durationMs)),
                    onBack = {},
                    onTogglePlayPause = {},
                    onSeekTo = {},
                    onSkipNext = { nextClicks++ },
                    onSkipPrevious = { prevClicks++ },
                    onToggleShuffle = {},
                    onCycleRepeat = {},
                    onOpenQueue = {},
                    onOpenIdentify = {}
                )
            }
        }

        composeRule.onNodeWithTag("player_swipe_area").performTouchInput { swipeLeft() }
        composeRule.onNodeWithTag("player_swipe_area").performTouchInput { swipeRight() }

        assertEquals(1, nextClicks)
        assertEquals(1, prevClicks)
    }

    @Test
    fun `player lyrics tab supports quick editing text and timestamp of active line`() {
        var editedIdx = -1
        var editedText = ""
        var editedTs = -1L
        val track = sampleTrackWithLyrics()
        val parsed = SyncedLyricsCodec.parse(track.syncedLyricsLrc)

        composeRule.setContent {
            MaterialTheme {
                PlayerScreen(
                    playback = PlaybackUiState(
                        currentTrack = track,
                        isPlaying = true,
                        positionMs = 11_000L,
                        durationMs = track.durationMs,
                        parsedLrcLines = parsed,
                        activeLyricIndex = 0
                    ),
                    progressFlow = MutableStateFlow(
                        PlaybackProgressState(positionMs = 11_000L, durationMs = track.durationMs, activeLyricIndex = 0)
                    ),
                    selectedTab = 1,
                    onBack = {},
                    onTogglePlayPause = {},
                    onSeekTo = {},
                    onSkipNext = {},
                    onSkipPrevious = {},
                    onToggleShuffle = {},
                    onCycleRepeat = {},
                    onOpenQueue = {},
                    onOpenIdentify = {},
                    onEditLyricLine = { _, idx, text, ts ->
                        editedIdx = idx
                        editedText = text
                        editedTs = ts
                    }
                )
            }
        }

        composeRule.onNodeWithTag("lyric_line_edit_btn_0").performClick()
        composeRule.onNodeWithTag("quick_edit_lyric_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("quick_edit_lyric_input").performTextClearance()
        composeRule.onNodeWithTag("quick_edit_lyric_input").performTextInput("Updated line")
        composeRule.onNodeWithTag("quick_edit_nudge_500").performClick()
        composeRule.onNodeWithTag("quick_edit_lyric_save_btn").performClick()

        assertEquals(0, editedIdx)
        assertEquals("Updated line", editedText)
        assertEquals(10_500L, editedTs)
    }
}

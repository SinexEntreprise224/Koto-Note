package com.example

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import com.example.data.local.TrackEntity
import com.example.domain.model.ConfidenceStatus
import com.example.domain.model.RecognitionMode
import com.example.player.PlaybackProgressState
import com.example.player.PlaybackUiState
import com.example.ui.screens.PlayerScreen
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VinylArtworkAnimationTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleTrack() = TrackEntity(
        id = 101L,
        contentUri = "content://kotonote.test/audio/101",
        filePath = "/storage/emulated/0/Music/Yama - Haru wo Tsugeru.mp3",
        fileName = "Yama - Haru wo Tsugeru.mp3",
        folderPath = "/storage/emulated/0/Music",
        sizeBytes = 3_800_000L,
        dateModifiedSec = 1_700_000_000L,
        format = "MP3",
        mimeType = "audio/mpeg",
        bitrateKbps = 320,
        durationMs = 196_000L,
        title = "Haru wo Tsugeru",
        artist = "yama",
        recognitionMode = RecognitionMode.ANIME,
        animeTitle = "Sample Anime",
        confidenceStatus = ConfidenceStatus.CONFIRMED_AUTO
    )

    @Test
    fun `player screen renders spinning vinyl artwork when playing and toggles playback on tap`() {
        var toggleCount = 0
        val track = sampleTrack()
        composeRule.mainClock.autoAdvance = false

        composeRule.setContent {
            MaterialTheme {
                PlayerScreen(
                    playback = PlaybackUiState(
                        currentTrack = track,
                        isPlaying = true,
                        playbackSpeed = 1.25f,
                        durationMs = track.durationMs
                    ),
                    progressFlow = MutableStateFlow(PlaybackProgressState(positionMs = 15_000L, durationMs = track.durationMs)),
                    onBack = {},
                    onTogglePlayPause = { toggleCount++ },
                    onSeekTo = {},
                    onSkipNext = {},
                    onSkipPrevious = {},
                    onToggleShuffle = {},
                    onCycleRepeat = {},
                    onOpenQueue = {},
                    onOpenIdentify = {}
                )
            }
        }

        composeRule.mainClock.advanceTimeBy(120)
        composeRule.onNodeWithTag("player_vinyl_artwork").assertIsDisplayed()
        composeRule.onNodeWithTag("player_vinyl_disc", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Vinyle en rotation pour Haru wo Tsugeru").assertIsDisplayed()

        composeRule.onNodeWithTag("player_vinyl_artwork").performClick()
        assertEquals(1, toggleCount)
    }

    @Test
    fun `paused vinyl displays paused state description and preserves horizontal swipe track switching`() {
        var nextClicks = 0
        var prevClicks = 0
        val track = sampleTrack()

        composeRule.setContent {
            MaterialTheme {
                PlayerScreen(
                    playback = PlaybackUiState(
                        currentTrack = track,
                        isPlaying = false,
                        durationMs = track.durationMs
                    ),
                    progressFlow = MutableStateFlow(PlaybackProgressState(positionMs = 5_000L, durationMs = track.durationMs)),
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

        composeRule.onNodeWithContentDescription("Pochette vinyle en pause pour Haru wo Tsugeru").assertIsDisplayed()
        composeRule.onNodeWithTag("player_swipe_area").performTouchInput { swipeLeft() }
        composeRule.onNodeWithTag("player_swipe_area").performTouchInput { swipeRight() }

        assertEquals(1, nextClicks)
        assertEquals(1, prevClicks)
    }
}

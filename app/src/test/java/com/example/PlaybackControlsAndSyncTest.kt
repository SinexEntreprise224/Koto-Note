package com.example

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import kotlin.math.abs
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.TrackEntity
import com.example.domain.model.ConfidenceStatus
import com.example.domain.model.RecognitionMode
import com.example.player.PlaybackProgressState
import com.example.player.PlaybackService
import com.example.player.PlaybackUiState
import com.example.ui.components.MiniPlayerBar
import com.example.ui.screens.LockScreenPlayerContent
import com.example.ui.screens.PlayerScreen
import com.example.widget.WidgetSyncManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PlaybackControlsAndSyncTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleTrack() = TrackEntity(
        id = 42L,
        contentUri = "content://kotonote.test/audio/42",
        filePath = "/storage/emulated/0/Music/LiSA - Gurenge.mp3",
        fileName = "LiSA - Gurenge.mp3",
        folderPath = "/storage/emulated/0/Music",
        sizeBytes = 4_000_000L,
        dateModifiedSec = 1_700_000_000L,
        format = "MP3",
        mimeType = "audio/mpeg",
        bitrateKbps = 320,
        durationMs = 240_000L,
        title = "Gurenge",
        artist = "LiSA",
        recognitionMode = RecognitionMode.ANIME,
        animeTitle = "Demon Slayer",
        confidenceStatus = ConfidenceStatus.CONFIRMED_AUTO
    )

    @Test
    fun `player screen exposes -10 secondes and +10 secondes buttons with shuffle and repeat controls`() {
        var back10Clicks = 0
        var forward10Clicks = 0
        var shuffleClicks = 0
        var repeatClicks = 0
        val track = sampleTrack()
        val progressFlow = MutableStateFlow(PlaybackProgressState(positionMs = 60_000L, durationMs = 240_000L))

        composeRule.setContent {
            MaterialTheme {
                PlayerScreen(
                    playback = PlaybackUiState(
                        currentTrack = track,
                        isPlaying = true,
                        positionMs = 60_000L,
                        durationMs = 240_000L,
                        shuffleEnabled = true,
                        repeatMode = Player.REPEAT_MODE_ONE
                    ),
                    progressFlow = progressFlow,
                    onBack = {},
                    onTogglePlayPause = {},
                    onSeekTo = {},
                    onSeekBack10s = { back10Clicks++ },
                    onSeekForward10s = { forward10Clicks++ },
                    onSkipNext = {},
                    onSkipPrevious = {},
                    onToggleShuffle = { shuffleClicks++ },
                    onCycleRepeat = { repeatClicks++ },
                    onOpenQueue = {},
                    onOpenIdentify = {}
                )
            }
        }

        composeRule.onNodeWithText("- 10 secondes").assertDoesNotExist()
        composeRule.onNodeWithText("+ 10 secondes").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Reculer de 10 secondes").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Avancer de 10 secondes").assertIsDisplayed()

        val prevCenterY = composeRule.onNodeWithTag("player_prev_btn").getUnclippedBoundsInRoot().top.value
        val back10CenterY = composeRule.onNodeWithTag("player_seek_back_10s_btn").getUnclippedBoundsInRoot().top.value
        val forward10CenterY = composeRule.onNodeWithTag("player_seek_forward_10s_btn").getUnclippedBoundsInRoot().top.value
        val nextCenterY = composeRule.onNodeWithTag("player_next_btn").getUnclippedBoundsInRoot().top.value
        assertTrue(abs(prevCenterY - back10CenterY) < 6f)
        assertTrue(abs(nextCenterY - forward10CenterY) < 6f)

        composeRule.onNodeWithTag("player_seek_back_10s_btn").performClick()
        composeRule.onNodeWithTag("player_seek_forward_10s_btn").performClick()
        composeRule.onNodeWithTag("player_shuffle_btn").performClick()
        composeRule.onNodeWithTag("player_repeat_btn").performClick()

        assertEquals(1, back10Clicks)
        assertEquals(1, forward10Clicks)
        assertEquals(1, shuffleClicks)
        assertEquals(1, repeatClicks)
    }

    @Test
    fun `lock screen player displays repeat mode and compact 10s seek icons alongside shuffle`() {
        var back10Clicks = 0
        var forward10Clicks = 0
        var shuffleClicks = 0
        var repeatClicks = 0
        val track = sampleTrack()

        composeRule.setContent {
            MaterialTheme {
                LockScreenPlayerContent(
                    playbackState = PlaybackUiState(
                        currentTrack = track,
                        isPlaying = true,
                        positionMs = 30_000L,
                        durationMs = 240_000L,
                        shuffleEnabled = false,
                        repeatMode = Player.REPEAT_MODE_ALL
                    ),
                    queueTracks = listOf(track),
                    isFavorite = false,
                    onOpenApp = {},
                    onToggleShuffle = { shuffleClicks++ },
                    onCycleRepeat = { repeatClicks++ },
                    onTogglePlayPause = {},
                    onSkipPrevious = {},
                    onSkipNext = {},
                    onSeekBack10s = { back10Clicks++ },
                    onSeekForward10s = { forward10Clicks++ },
                    onToggleFavorite = {},
                    onPlayQueueIndex = {}
                )
            }
        }

        composeRule.onNodeWithText("- 10 secondes").assertDoesNotExist()
        composeRule.onNodeWithText("+ 10 secondes").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Reculer de 10 secondes").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Avancer de 10 secondes").assertIsDisplayed()
        composeRule.onNodeWithTag("lockscreen_seek_slider").assertIsDisplayed()

        val prevTop = composeRule.onNodeWithTag("lockscreen_prev_btn").getUnclippedBoundsInRoot().top.value
        val back10Top = composeRule.onNodeWithTag("lockscreen_seek_back_10s_btn").getUnclippedBoundsInRoot().top.value
        val forward10Top = composeRule.onNodeWithTag("lockscreen_seek_forward_10s_btn").getUnclippedBoundsInRoot().top.value
        val nextTop = composeRule.onNodeWithTag("lockscreen_next_btn").getUnclippedBoundsInRoot().top.value
        assertTrue(abs(prevTop - back10Top) < 6f)
        assertTrue(abs(nextTop - forward10Top) < 6f)

        composeRule.onNodeWithTag("lockscreen_seek_back_10s_btn").performClick()
        composeRule.onNodeWithTag("lockscreen_seek_forward_10s_btn").performClick()
        composeRule.onNodeWithTag("lockscreen_shuffle_btn").performClick()
        composeRule.onNodeWithTag("lockscreen_repeat_btn").performClick()

        assertEquals(1, back10Clicks)
        assertEquals(1, forward10Clicks)
        assertEquals(1, shuffleClicks)
        assertEquals(1, repeatClicks)
    }

    @Test
    fun `mini player bar exposes compact single-row 10s icons, shuffle, and repeat controls`() {
        var back10Clicks = 0
        var forward10Clicks = 0
        var shuffleClicks = 0
        var repeatClicks = 0

        composeRule.setContent {
            MaterialTheme {
                MiniPlayerBar(
                    track = sampleTrack(),
                    isPlaying = true,
                    positionMs = 45_000L,
                    durationMs = 240_000L,
                    onOpenPlayer = {},
                    onTogglePlayPause = {},
                    onSkipNext = {},
                    onOpenQueue = {},
                    onSkipPrevious = {},
                    shuffleEnabled = true,
                    repeatMode = Player.REPEAT_MODE_ONE,
                    onSeekBack10s = { back10Clicks++ },
                    onSeekForward10s = { forward10Clicks++ },
                    onToggleShuffle = { shuffleClicks++ },
                    onCycleRepeat = { repeatClicks++ }
                )
            }
        }

        assertEquals(0, composeRule.onAllNodesWithText("10 secondes").fetchSemanticsNodes().size)
        composeRule.onNodeWithContentDescription("Reculer de 10 secondes").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Avancer de 10 secondes").assertIsDisplayed()

        val prevTop = composeRule.onNodeWithTag("mini_player_prev_btn").getUnclippedBoundsInRoot().top.value
        val back10Top = composeRule.onNodeWithTag("mini_player_seek_back_10s_btn").getUnclippedBoundsInRoot().top.value
        val forward10Top = composeRule.onNodeWithTag("mini_player_seek_forward_10s_btn").getUnclippedBoundsInRoot().top.value
        val nextTop = composeRule.onNodeWithTag("mini_player_next_btn").getUnclippedBoundsInRoot().top.value
        assertTrue(abs(prevTop - back10Top) < 6f)
        assertTrue(abs(nextTop - forward10Top) < 6f)

        composeRule.onNodeWithTag("mini_player_seek_back_10s_btn").performClick()
        composeRule.onNodeWithTag("mini_player_seek_forward_10s_btn").performClick()
        composeRule.onNodeWithTag("mini_player_shuffle_btn").performClick()
        composeRule.onNodeWithTag("mini_player_repeat_btn").performClick()

        assertEquals(1, back10Clicks)
        assertEquals(1, forward10Clicks)
        assertEquals(1, shuffleClicks)
        assertEquals(1, repeatClicks)
    }

    @Test
    fun `widget state syncs shuffle, repeat mode, and position and duration seamlessly`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val track = sampleTrack()

        WidgetSyncManager.syncWidgetState(
            context = context,
            track = track,
            isPlaying = true,
            isFavorite = true,
            shuffleEnabled = true,
            repeatMode = Player.REPEAT_MODE_ONE,
            positionMs = 75_000L,
            durationMs = 240_000L
        )

        val restored = WidgetSyncManager.readState(context)
        assertEquals(track.id, restored.trackId)
        assertEquals("Gurenge", restored.title)
        assertTrue(restored.isPlaying)
        assertTrue(restored.isFavorite)
        assertTrue(restored.shuffleEnabled)
        assertEquals(Player.REPEAT_MODE_ONE, restored.repeatMode)
        assertEquals(75_000L, restored.positionMs)
        assertEquals(240_000L, restored.durationMs)
    }

    @Test
    fun `playback service builds custom notification buttons for shuffle, repeat, and 10s seek`() {
        val controller = Robolectric.buildService(PlaybackService::class.java).create()
        val service = controller.get()
        val dummyPlayer = ExoPlayer.Builder(service).build()
        try {
            dummyPlayer.shuffleModeEnabled = true
            dummyPlayer.repeatMode = Player.REPEAT_MODE_ALL
            val buttonsAll = service.buildNotificationCustomButtons(dummyPlayer)
            assertEquals(4, buttonsAll.size)
            assertEquals(
                listOf(
                    PlaybackService.ACTION_TOGGLE_SHUFFLE,
                    PlaybackService.ACTION_CYCLE_REPEAT,
                    PlaybackService.ACTION_SEEK_BACK_10S,
                    PlaybackService.ACTION_SEEK_FORWARD_10S
                ),
                buttonsAll.map { it.sessionCommand?.customAction }
            )
            assertTrue(buttonsAll[0].displayName.toString().contains("aléatoire", ignoreCase = true))
            assertTrue(buttonsAll[1].displayName.toString().contains("Répéter tout", ignoreCase = true))
            assertTrue(buttonsAll[2].displayName.toString().contains("10 secondes", ignoreCase = true))
            assertTrue(buttonsAll[3].displayName.toString().contains("10 secondes", ignoreCase = true))

            dummyPlayer.repeatMode = Player.REPEAT_MODE_ONE
            val buttonsOne = service.buildNotificationCustomButtons(dummyPlayer)
            assertTrue(buttonsOne[1].displayName.toString().contains("une chanson", ignoreCase = true))

            dummyPlayer.repeatMode = Player.REPEAT_MODE_OFF
            val buttonsOff = service.buildNotificationCustomButtons(dummyPlayer)
            assertTrue(buttonsOff[1].displayName.toString().contains("continue", ignoreCase = true))
        } finally {
            dummyPlayer.release()
            controller.destroy()
        }
    }
}

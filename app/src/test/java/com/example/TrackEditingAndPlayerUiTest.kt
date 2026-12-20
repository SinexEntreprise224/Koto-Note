package com.example

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import com.example.data.local.QueueItemEntity
import com.example.data.local.QueueItemWithTrack
import com.example.data.local.TrackEntity
import com.example.player.PlaybackUiState
import com.example.player.UpNextEntry
import com.example.ui.screens.PlayerScreen
import com.example.ui.screens.QueueScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TrackEditingAndPlayerUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleTrack(id: Long = 1L, title: String = "Gurenge"): TrackEntity = TrackEntity(
        id = id,
        contentUri = "content://media/$id",
        filePath = "/music/$id.mp3",
        fileName = "$title.mp3",
        folderPath = "/music",
        sizeBytes = 4_000_000L,
        dateModifiedSec = 10L,
        format = "MP3",
        mimeType = "audio/mpeg",
        bitrateKbps = 320,
        durationMs = 230_000L,
        title = title,
        artist = "LiSA"
    )

    @Test
    fun `player screen shows only Lecture and Paroles tabs without Video and exposes edit button`() {
        val track = sampleTrack(1L)
        var editClicked = false

        composeRule.setContent {
            MaterialTheme {
                PlayerScreen(
                    playback = PlaybackUiState(currentTrack = track, durationMs = 230_000L),
                    onBack = {},
                    onTogglePlayPause = {},
                    onSeekTo = {},
                    onSkipNext = {},
                    onSkipPrevious = {},
                    onToggleShuffle = {},
                    onCycleRepeat = {},
                    onOpenQueue = {},
                    onOpenIdentify = { editClicked = true }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("player_panel_karaoke").assertIsDisplayed()
        composeRule.onNodeWithTag("player_panel_equalizer").assertIsDisplayed()
        composeRule.onNodeWithTag("player_panel_queue").assertDoesNotExist()
        composeRule.onNodeWithTag("player_panel_details").assertDoesNotExist()
        composeRule.onNodeWithTag("player_tab_1").assertIsDisplayed()
        composeRule.onNodeWithTag("player_tab_2").assertDoesNotExist()
        composeRule.onNodeWithText("Vidéo").assertDoesNotExist()

        composeRule.onNodeWithTag("player_more_btn").performClick()
        composeRule.onNodeWithTag("player_edit_track_btn").performClick()
        assertTrue(editClicked)
    }

    @Test
    fun `queue screen exposes edit track info action in item menu`() {
        val track = sampleTrack(42L, "Silhouette")
        val queueItem = QueueItemWithTrack(
            queueItem = QueueItemEntity(queueId = 7L, trackId = 42L, position = 0),
            track = track
        )
        var editedTrackId: Long? = null

        composeRule.setContent {
            MaterialTheme {
                QueueScreen(
                    queueItems = listOf(queueItem),
                    currentTrackId = 42L,
                    onPlayAtIndex = {},
                    onMoveItem = { _, _ -> },
                    onRemoveItem = {},
                    onClearQueue = {},
                    onEditTrack = { editedTrackId = it.id }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("queue_menu_42").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("queue_edit_42").performClick()
        assertEquals(42L, editedTrackId)
    }

    @Test
    fun `up next lives in the menu and lists what the player will really play`() {
        val current = sampleTrack(1L, "Gurenge")
        val next = listOf(
            UpNextEntry(windowIndex = 3, track = sampleTrack(3L, "Homura")),
            UpNextEntry(windowIndex = 4, track = sampleTrack(4L, "Silhouette"))
        )
        var played: UpNextEntry? = null
        var removed: UpNextEntry? = null
        val upNextState = androidx.compose.runtime.mutableStateOf(next)

        composeRule.setContent {
            MaterialTheme {
                PlayerScreen(
                    playback = PlaybackUiState(currentTrack = current, durationMs = 230_000L),
                    upNext = upNextState.value,
                    onPlayUpNext = { played = it },
                    onRemoveUpNext = { removed = it },
                    onBack = {}, onTogglePlayPause = {}, onSeekTo = {}, onSkipNext = {},
                    onSkipPrevious = {}, onToggleShuffle = {}, onCycleRepeat = {},
                    onOpenQueue = {}, onOpenIdentify = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("player_more_btn").performClick()
        composeRule.onNodeWithTag("player_queue_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("player_up_next_count").assertTextEquals("2 morceaux · 7 min")
        composeRule.onNodeWithText("Homura").assertIsDisplayed()
        composeRule.onNodeWithTag("player_queue_list").performScrollToIndex(2)
        composeRule.onNodeWithTag("player_up_next_row_1").performClick()
        assertEquals(4, played?.windowIndex)
        composeRule.onNodeWithTag("player_up_next_remove_0").performClick()
        assertEquals(3, removed?.windowIndex)

        // La liste change (ex. aléatoire, morceau ajouté ou retiré) : le panneau suit.
        upNextState.value = emptyList()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("player_up_next_empty").assertIsDisplayed()
    }

    @Test
    @Config(sdk = [36], qualifiers = "w800dp-h360dp-land")
    fun `landscape player keeps controls and cover on screen`() {
        val track = sampleTrack(1L)
        composeRule.setContent {
            MaterialTheme {
                PlayerScreen(
                    playback = PlaybackUiState(currentTrack = track, durationMs = 230_000L),
                    onBack = {}, onTogglePlayPause = {}, onSeekTo = {}, onSkipNext = {},
                    onSkipPrevious = {}, onToggleShuffle = {}, onCycleRepeat = {},
                    onOpenQueue = {}, onOpenIdentify = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("player_vinyl_artwork").assertIsDisplayed()
        composeRule.onNodeWithTag("player_play_pause_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("player_seek_slider").assertIsDisplayed()
        composeRule.onNodeWithTag("player_tab_1").assertIsDisplayed()
        composeRule.onNodeWithTag("player_more_btn").assertIsDisplayed()
    }

}

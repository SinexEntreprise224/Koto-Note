package com.example

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.example.data.local.QueueItemEntity
import com.example.data.local.QueueItemWithTrack
import com.example.data.local.TrackEntity
import com.example.domain.model.DuplicateCategory
import com.example.domain.model.DuplicateGroup
import com.example.player.PlaybackUiState
import com.example.ui.screens.DuplicatesScreen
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
        composeRule.onNodeWithTag("player_tab_0").assertIsDisplayed()
        composeRule.onNodeWithTag("player_tab_1").assertIsDisplayed()
        composeRule.onNodeWithTag("player_tab_2").assertDoesNotExist()
        composeRule.onNodeWithText("Vidéo").assertDoesNotExist()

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
    fun `duplicates screen exposes edit track info button per candidate`() {
        val t1 = sampleTrack(51L, "Unravel")
        val t2 = sampleTrack(52L, "Unravel (Copy)")
        val group = DuplicateGroup(
            id = "EXACT:1",
            category = DuplicateCategory.EXACT_DUPLICATE,
            title = "Unravel",
            subtitle = "2 fichiers",
            tracks = listOf(t1, t2)
        )
        var editedTrackId: Long? = null

        composeRule.setContent {
            MaterialTheme {
                DuplicatesScreen(
                    groups = listOf(group),
                    probableArtistDuplicates = emptyList(),
                    isAnalyzing = false,
                    currentPlayingTrackId = null,
                    isPlaying = false,
                    onTogglePlayPreview = {},
                    onAnalyze = {},
                    onDeletePermanently = {},
                    onDismissProbableDuplicate = {},
                    onMergeProbableDuplicate = {},
                    onEditTrack = { editedTrackId = it.id }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("duplicate_edit_51").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(51L, editedTrackId)
        composeRule.onNodeWithTag("duplicate_edit_52").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(52L, editedTrackId)
    }
}

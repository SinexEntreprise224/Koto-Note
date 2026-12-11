package com.example

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.example.data.duplicates.DuplicateAnalyzer
import com.example.data.local.TrackEntity
import com.example.domain.model.ArtistPlaylistGroup
import com.example.domain.model.ProbableEntityDuplicate
import com.example.ui.screens.ProbableArtistDuplicatesDialog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ProbableDuplicatesUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `probable duplicates dialog renders colliding artist pairs without duplicate key crash`() {
        val sampleTrack = TrackEntity(
            id = 101,
            contentUri = "u101",
            filePath = "/m/101.mp3",
            fileName = "101.mp3",
            folderPath = "/m",
            sizeBytes = 1000L,
            dateModifiedSec = 1L,
            format = "MP3",
            mimeType = "audio/mpeg",
            title = "Opening",
            album = "Best Of"
        )
        val artists = listOf(
            ArtistPlaylistGroup(artistName = "A.B", tracks = listOf(sampleTrack)),
            ArtistPlaylistGroup(artistName = "A-B", tracks = listOf(sampleTrack.copy(id = 102, contentUri = "u102"))),
            ArtistPlaylistGroup(artistName = "AB", tracks = listOf(sampleTrack.copy(id = 103, contentUri = "u103")))
        )
        val candidates = DuplicateAnalyzer.findProbableArtistDuplicates(artists, emptySet())
        assertEquals(3, candidates.size)

        var dismissed: ProbableEntityDuplicate? = null
        var closed = false

        composeRule.setContent {
            MaterialTheme {
                ProbableArtistDuplicatesDialog(
                    candidates = candidates + candidates.first(), // also verify UI deduplication guard
                    onDismissAsNotDuplicate = { dismissed = it },
                    onMergePair = {},
                    onClose = { closed = true }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("probable_duplicates_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("dismiss_duplicate_pair_${candidates.first().pairKey}").performClick()
        assertEquals(candidates.first().pairKey, dismissed?.pairKey)
        composeRule.onNodeWithTag("close_probable_duplicates_dialog_btn").performClick()
        assertTrue(closed)
    }
}

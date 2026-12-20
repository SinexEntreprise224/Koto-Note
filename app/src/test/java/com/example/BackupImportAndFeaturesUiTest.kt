package com.example

import android.content.Context
import android.net.Uri
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.backup.KotoNoteBackupExporter
import com.example.data.backup.KotoNoteBackupImporter
import com.example.data.local.AnimeProfileEntity
import com.example.data.local.ArtistProfileEntity
import com.example.data.local.DismissedDuplicatePairEntity
import com.example.data.local.ExcludedTrackEntity
import com.example.data.local.FolderRuleEntity
import com.example.data.local.KotoNoteDatabase
import com.example.data.local.PersonalPlaylistEntity
import com.example.data.local.PlaylistTrackCrossRef
import com.example.data.local.TrackEntity
import com.example.data.preferences.SleepScheduleDataStore
import com.example.domain.model.AnimeThemeType
import com.example.domain.model.ConfidenceStatus
import com.example.domain.model.FolderRuleType
import com.example.domain.model.RecognitionMode
import com.example.domain.model.WorkCategory
import com.example.player.PlaybackUiState
import com.example.ui.components.TrackListRow
import com.example.ui.screens.PlayerScreen
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BackupImportAndFeaturesUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleTrack(id: Long = 10L, title: String = "Idol"): TrackEntity = TrackEntity(
        id = id,
        contentUri = "content://media/audio/$id",
        filePath = "/storage/emulated/0/Music/$title.mp3",
        fileName = "$title.mp3",
        folderPath = "/storage/emulated/0/Music",
        sizeBytes = 5_120_000L,
        dateModifiedSec = 100L,
        format = "MP3",
        mimeType = "audio/mpeg",
        bitrateKbps = 320,
        durationMs = 213_000L,
        partialHash = "hash_$id",
        title = title,
        artist = "YOASOBI",
        singer = "ikura",
        album = "THE BOOK 3",
        recognitionMode = RecognitionMode.ANIME,
        modeValidated = true,
        confidenceScore = 98,
        confidenceStatus = ConfidenceStatus.CONFIRMED_USER,
        animeTitle = "Oshi no Ko",
        animeThemeType = AnimeThemeType.OPENING,
        animeThemeNumber = 1,
        syncedLyricsLrc = "[00:01.00]Muteki no egao de arasu media"
    )

    @Test
    fun `backup exporter and importer perform lossless round trip across db artworks lyrics and settings`() {
        runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val dbSource = Room.inMemoryDatabaseBuilder(context, KotoNoteDatabase::class.java)
                .allowMainThreadQueries()
                .build()
            val dbTarget = Room.inMemoryDatabaseBuilder(context, KotoNoteDatabase::class.java)
                .allowMainThreadQueries()
                .build()

            val artDir = File(context.filesDir, "artwork_cache").apply { mkdirs() }
            val artFile = File(artDir, "test_cover_roundtrip.jpg").apply {
                writeBytes(byteArrayOf(1, 2, 3, 4, 5))
            }

            try {
                val daoSrc = dbSource.dao()
                val sleepStore = SleepScheduleDataStore(context)
                val uiPrefsStore = com.example.data.preferences.AppPreferencesDataStore(context)
                sleepStore.updateSleepSchedule(
                    enabled = true,
                    startHour = 22,
                    startMinute = 15,
                    endHour = 7,
                    endMinute = 0,
                    requireWifi = false,
                    requireCharging = true
                )
                sleepStore.updatePreferences(autoWriteTags = false, defaultMode = RecognitionMode.ANIME)
                sleepStore.updateLockScreenPlayerEnabled(false)

                val trackId = daoSrc.insertTrack(sampleTrack(id = 0L).copy(artworkLocalPath = artFile.absolutePath))
                uiPrefsStore.updateTrackSort(com.example.domain.model.SortOption.RECENT_FIRST)
                uiPrefsStore.saveScrollPosition("library_tracks", 14, 120)
                uiPrefsStore.updatePlaybackState(
                    shuffleEnabled = true,
                    repeatMode = androidx.media3.common.Player.REPEAT_MODE_ALL,
                    playbackSpeed = 1.25f,
                    lastTrackId = trackId,
                    lastPositionMs = 45_000L
                )
                daoSrc.upsertAnimeProfile(
                    AnimeProfileEntity(
                        normalizedKey = "oshi no ko",
                        displayName = "Oshi no Ko",
                        workCategory = WorkCategory.ANIME,
                        isManual = true
                    )
                )
                daoSrc.upsertArtistProfile(
                    ArtistProfileEntity(
                        normalizedKey = "yoasobi",
                        displayName = "YOASOBI",
                        isManual = true
                    )
                )
                daoSrc.upsertCatalogTracks(
                    listOf(
                        com.example.data.local.CatalogTrackEntity(
                            ownerType = com.example.domain.model.CatalogOwnerType.ANIME,
                            ownerKey = "oshi no ko",
                            ownerDisplayName = "Oshi no Ko",
                            title = "Idol",
                            normalizedTitle = "idol",
                            themeType = AnimeThemeType.OPENING,
                            themeNumber = 1,
                            artistCredit = "YOASOBI",
                            matchedTrackId = trackId,
                            matchScore = 100,
                            isManualMatch = true
                        )
                    )
                )
                val favId = daoSrc.insertPersonalPlaylist(PersonalPlaylistEntity(name = "Favoris"))
                daoSrc.upsertPlaylistTrackRef(PlaylistTrackCrossRef(playlistId = favId, trackId = trackId, position = 0))
                daoSrc.insertFolderRule(
                    FolderRuleEntity(
                        pathOrUri = "/storage/emulated/0/AnimeMusic",
                        displayName = "AnimeMusic",
                        ruleType = FolderRuleType.INCLUDE
                    )
                )
                daoSrc.upsertExcludedTrack(
                    ExcludedTrackEntity(contentUri = "content://excluded/99", filePath = "/tmp/99.mp3", title = "Skip")
                )
                daoSrc.upsertDismissedDuplicatePair(
                    DismissedDuplicatePairEntity(
                        pairKey = "ANIME:a||b",
                        entityKind = "ANIME",
                        leftName = "A",
                        rightName = "B"
                    )
                )

                val zipFile = File(context.cacheDir, "kotonote_test_backup.zip")
                zipFile.delete()
                val exporter = KotoNoteBackupExporter(context, dbSource, daoSrc, sleepStore, uiPrefsStore)
                val exportRes = exporter.exportAllToZip(Uri.fromFile(zipFile))
                assertTrue(zipFile.exists() && zipFile.length() > 0L)
                assertTrue(exportRes.entriesCount >= 4)

                // Delete local art and reset settings before restore to prove ZIP restores them
                artFile.delete()
                sleepStore.updateSleepSchedule(false, 23, 30, 6, 30, true, false)
                sleepStore.updatePreferences(true, RecognitionMode.CLASSIC_MUSIC)
                sleepStore.updateLockScreenPlayerEnabled(true)
                uiPrefsStore.restoreFullSnapshot(com.example.data.preferences.PersistedUiState())

                val importer = KotoNoteBackupImporter(context, dbTarget.dao(), sleepStore, uiPrefsStore)
                val importRes = importer.importAllFromZip(Uri.fromFile(zipFile))

                assertEquals(1, importRes.restoredTracks)
                assertEquals(1, importRes.restoredWorkProfiles)
                assertEquals(1, importRes.restoredArtistProfiles)
                assertEquals(1, importRes.restoredPlaylists)
                assertTrue(importRes.restoredSettings)
                assertTrue(artFile.exists())

                val restoredTracks = dbTarget.dao().getAllTracksIncludingHiddenOnce()
                assertEquals(1, restoredTracks.size)
                assertEquals("Idol", restoredTracks.first().title)
                assertEquals("[00:01.00]Muteki no egao de arasu media", restoredTracks.first().syncedLyricsLrc)
                assertEquals(null, restoredTracks.first().plainLyrics)
                assertEquals("", restoredTracks.first().singer)
                assertEquals("", restoredTracks.first().album)
                assertTrue(restoredTracks.first().fileMissing)

                val restoredCatalog = dbTarget.dao().getAllCatalogTracksOnce()
                assertEquals(1, restoredCatalog.size)
                assertEquals(restoredTracks.first().id, restoredCatalog.first().matchedTrackId)
                assertTrue(restoredCatalog.first().isManualMatch)

                val restoredUi = uiPrefsStore.getCurrent()
                assertEquals(com.example.domain.model.SortOption.RECENT_FIRST, restoredUi.trackSortOption)
                assertEquals(14, restoredUi.scrollPositions["library_tracks"]?.index)
                assertEquals(true, restoredUi.playback.shuffleEnabled)

                assertEquals(1, dbTarget.dao().getAnimeProfilesOnce().size)
                assertEquals(1, dbTarget.dao().getArtistProfilesOnce().size)
                assertEquals(1, dbTarget.dao().getPersonalPlaylistsOnce().size)
                assertEquals(1, dbTarget.dao().getAllPlaylistTrackRefsOnce().size)
                assertEquals(1, dbTarget.dao().getFolderRulesOnce().size)
                assertEquals(1, dbTarget.dao().getExcludedTracksOnce().size)
                assertEquals(1, dbTarget.dao().getDismissedDuplicatePairsOnce().size)

                val restoredSettings = sleepStore.getCurrent()
                assertTrue(restoredSettings.enabled)
                assertEquals(22, restoredSettings.startHour)
                assertEquals(RecognitionMode.ANIME, restoredSettings.defaultMode)
                assertEquals(false, restoredSettings.lockScreenPlayerEnabled)

                zipFile.delete()
            } finally {
                artFile.delete()
                dbSource.close()
                dbTarget.close()
            }
        }
    }

    @Test
    fun `player screen exposes favorite toggle, sleep timer dialog and speed selector`() {
        val track = sampleTrack(20L, "Bling-Bang-Bang-Born")
        var favoriteClicks = 0
        var chosenMinutes = 0
        var chosenEndOfTrack = false
        var chosenSpeed = 1.0f

        composeRule.setContent {
            MaterialTheme {
                PlayerScreen(
                    playback = PlaybackUiState(
                        currentTrack = track,
                        durationMs = 168_000L,
                        playbackSpeed = 1.0f
                    ),
                    isFavorite = false,
                    onToggleFavorite = { favoriteClicks++ },
                    onBack = {},
                    onTogglePlayPause = {},
                    onSeekTo = {},
                    onSkipNext = {},
                    onSkipPrevious = {},
                    onToggleShuffle = {},
                    onCycleRepeat = {},
                    onOpenQueue = {},
                    onOpenIdentify = {},
                    onSetPlaybackSpeed = { chosenSpeed = it },
                    onSetSleepTimerMinutes = { chosenMinutes = it },
                    onSetSleepTimerEndOfTrack = { chosenEndOfTrack = true }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("player_favorite_btn").performClick()
        assertEquals(1, favoriteClicks)

        // Sleep timer -> 30 minutes
        composeRule.onNodeWithTag("player_more_btn").performClick()
        composeRule.onNodeWithTag("player_sleep_timer_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("sleep_timer_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("sleep_timer_option_30").performClick()
        assertEquals(30, chosenMinutes)

        // Sleep timer -> End of track
        composeRule.onNodeWithTag("player_more_btn").performClick()
        composeRule.onNodeWithTag("player_sleep_timer_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("sleep_timer_option_end_of_track").performClick()
        assertTrue(chosenEndOfTrack)

        // Speed -> 1.25x
        composeRule.onNodeWithTag("player_more_btn").performClick()
        composeRule.onNodeWithTag("player_speed_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("playback_speed_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("speed_option_125").performClick()
        assertEquals(1.25f, chosenSpeed)
    }

    @Test
    fun `track list row displays favorite indicator and triggers favorite menu action`() {
        val track = sampleTrack(30L, "KICK BACK")
        var toggled = false

        composeRule.setContent {
            MaterialTheme {
                TrackListRow(
                    track = track,
                    isPlayingNow = false,
                    onPlay = {},
                    onAddToQueue = {},
                    onAddToPlaylist = {},
                    onOpenIdentify = {},
                    onRemoveFromLibrary = {},
                    onDeletePermanently = {},
                    isFavorite = true,
                    onToggleFavorite = { toggled = true }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("track_row_30").assertIsDisplayed()
        composeRule.onNodeWithTag("track_fav_indicator_30", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("track_menu_30").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Retirer des favoris").assertIsDisplayed()
        composeRule.onNodeWithTag("track_favorite_30").performClick()
        assertTrue(toggled)
    }
}

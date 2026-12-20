package com.example

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.backup.KotoNoteBackupExporter
import com.example.data.backup.KotoNoteBackupImporter
import com.example.data.local.KotoNoteDatabase
import com.example.data.local.TrackEntity
import com.example.data.lyrics.LrcExporter
import com.example.data.lyrics.LrcParser
import com.example.data.preferences.SleepScheduleDataStore
import com.example.data.remote.AniListResponse
import com.example.domain.model.AnimeThemeType
import com.example.domain.model.ConfidenceStatus
import com.example.domain.model.ListeningStatsSummary
import com.example.domain.model.RankedStatItem
import com.example.domain.model.RecognitionMode
import com.example.domain.model.SleepScheduleConfig
import com.example.domain.model.SmartPlaylistGroup
import com.example.domain.model.SmartPlaylistType
import com.example.player.PlaybackUiState
import com.example.ui.screens.IdentificationScreen
import com.example.ui.screens.PlayerScreen
import com.example.ui.screens.PlaylistsSheetContent
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StatisticsScreen
import com.example.widget.WidgetBitmapDecoder
import com.example.widget.WidgetSyncManager
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SmartStatsAniListLrcWidgetTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleTrack(
        id: Long = 10L,
        title: String = "Gurenge",
        artist: String = "LiSA",
        playCount: Int = 5,
        lastPlayedAt: Long = 1_700_000_000_000L,
        totalListeningMs: Long = 640_000L,
        syncedLyricsLrc: String? = "[00:05.00]Tsuyoku nareru riyuu wo shitta",
        plainLyrics: String? = null
    ): TrackEntity = TrackEntity(
        id = id,
        contentUri = "content://media/audio/$id",
        filePath = "/storage/emulated/0/Music/$title.mp3",
        fileName = "$title.mp3",
        folderPath = "/storage/emulated/0/Music",
        sizeBytes = 4_200_000L,
        dateModifiedSec = 100L + id,
        format = "MP3",
        mimeType = "audio/mpeg",
        bitrateKbps = 320,
        durationMs = 240_000L,
        partialHash = "hash_$id",
        title = title,
        artist = artist,
        singer = artist,
        album = "LEO-NiNE",
        recognitionMode = RecognitionMode.ANIME,
        modeValidated = true,
        confidenceScore = 100,
        confidenceStatus = ConfidenceStatus.CONFIRMED_USER,
        animeTitle = "Demon Slayer",
        animeThemeType = AnimeThemeType.OPENING,
        animeThemeNumber = 1,
        syncedLyricsLrc = syncedLyricsLrc,
        plainLyrics = plainLyrics,
        playCount = playCount,
        lastPlayedAt = lastPlayedAt,
        totalListeningMs = totalListeningMs
    )

    @Test
    fun `aniList GraphQL response parses cleanly with Moshi`() {
        val json = """
            {
              "data": {
                "Page": {
                  "media": [
                    {
                      "id": 101922,
                      "format": "TV",
                      "seasonYear": 2019,
                      "startDate": { "year": 2019 },
                      "title": {
                        "romaji": "Kimetsu no Yaiba",
                        "english": "Demon Slayer: Kimetsu no Yaiba",
                        "native": "鬼滅の刃"
                      },
                      "coverImage": {
                        "extraLarge": "https://s4.anilist.co/file/anilistcdn/media/anime/cover/large/bx101922.jpg",
                        "large": "https://s4.anilist.co/file/anilistcdn/media/anime/cover/medium/bx101922.jpg"
                      }
                    }
                  ]
                }
              }
            }
        """.trimIndent()
        val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
        val parsed = moshi.adapter(AniListResponse::class.java).fromJson(json)
        val first = parsed?.data?.page?.media?.firstOrNull()
        assertNotNull(first)
        assertEquals(101922, first?.id)
        assertEquals(2019, first?.seasonYear)
        assertEquals("Demon Slayer: Kimetsu no Yaiba", first?.title?.english)
        assertTrue(first?.coverImage?.extraLarge?.contains("bx101922") == true)
    }

    @Test
    fun `lrcExporter builds multi-format synced lyrics, rejects plain fallback, and writes destination Uri`() {
        val syncedTrack = sampleTrack()
        assertTrue(LrcExporter.hasExportableLyrics(syncedTrack))
        assertEquals("Gurenge.lrc", LrcExporter.suggestedLrcFileName(syncedTrack))
        val syncedDoc = LrcExporter.buildLrcDocument(syncedTrack)!!
        assertTrue(syncedDoc.contains("[ti:Gurenge]"))
        assertTrue(syncedDoc.contains("[ar:LiSA]"))
        assertTrue(syncedDoc.contains("[00:05.00]Tsuyoku nareru riyuu wo shitta"))

        val srtDoc = LrcExporter.buildDocument(syncedTrack, com.example.domain.model.LyricsFormat.SRT)!!
        assertTrue(srtDoc.contains("00:00:05,000 -->"))
        val vttDoc = LrcExporter.buildDocument(syncedTrack, com.example.domain.model.LyricsFormat.VTT)!!
        assertTrue(vttDoc.startsWith("WEBVTT"))

        val plainTrack = sampleTrack(
            title = "Track:One?",
            syncedLyricsLrc = null,
            plainLyrics = "First line\nSecond line"
        )
        assertEquals("Track_One_.lrc", LrcExporter.suggestedLrcFileName(plainTrack))
        assertEquals(false, LrcExporter.hasExportableLyrics(plainTrack))
        assertEquals(null, LrcExporter.buildLrcDocument(plainTrack))

        runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val outFile = File(context.cacheDir, "exported_test.lrc")
            outFile.delete()
            val res = LrcExporter.exportToUri(context, Uri.fromFile(outFile), syncedTrack)
            assertTrue(res.isSuccess)
            assertTrue(outFile.readText().contains("[00:05.00]Tsuyoku nareru riyuu wo shitta"))
        }
    }

    @Test
    fun `room v6 stats queries and zip backup round trip preserve listening counts and durations`() {
        runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val dbSrc = Room.inMemoryDatabaseBuilder(context, KotoNoteDatabase::class.java)
                .allowMainThreadQueries()
                .build()
            val dbTarget = Room.inMemoryDatabaseBuilder(context, KotoNoteDatabase::class.java)
                .allowMainThreadQueries()
                .build()
            try {
                val daoSrc = dbSrc.dao()
                val sleepStore = SleepScheduleDataStore(context)
                val id = daoSrc.insertTrack(
                    sampleTrack(id = 0L, playCount = 0, lastPlayedAt = 0L, totalListeningMs = 0L)
                )
                daoSrc.recordTrackPlay(id, 1_700_000_123_000L)
                daoSrc.addListeningDuration(id, 45_000L, 1_700_000_168_000L)

                val updated = daoSrc.getTrackById(id)!!
                assertEquals(1, updated.playCount)
                assertEquals(45_000L, updated.totalListeningMs)
                assertEquals(1_700_000_168_000L, updated.lastPlayedAt)

                val zipFile = File(context.cacheDir, "kotonote_v6_stats_backup.zip")
                zipFile.delete()
                KotoNoteBackupExporter(context, dbSrc, daoSrc, sleepStore).exportAllToZip(Uri.fromFile(zipFile))
                KotoNoteBackupImporter(context, dbTarget.dao(), sleepStore).importAllFromZip(Uri.fromFile(zipFile))

                val restored = dbTarget.dao().getAllTracksIncludingHiddenOnce().first()
                assertEquals(1, restored.playCount)
                assertEquals(45_000L, restored.totalListeningMs)
                assertEquals(1_700_000_168_000L, restored.lastPlayedAt)

                daoSrc.resetAllListeningStats()
                val resetTrack = daoSrc.getTrackById(id)!!
                assertEquals(0, resetTrack.playCount)
                assertEquals(0L, resetTrack.totalListeningMs)
                assertEquals(0L, resetTrack.lastPlayedAt)
            } finally {
                dbSrc.close()
                dbTarget.close()
            }
        }
    }

    @Test
    fun `widget bitmap decoder downsamples large images safely to RGB_565 and syncs DataStore`() {
        runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val imgFile = File(context.cacheDir, "widget_huge_cover.png")
            val hugeBitmap = Bitmap.createBitmap(800, 800, Bitmap.Config.ARGB_8888)
            ByteArrayOutputStream().use { bos ->
                hugeBitmap.compress(Bitmap.CompressFormat.PNG, 90, bos)
                imgFile.writeBytes(bos.toByteArray())
            }
            hugeBitmap.recycle()

            val decoded = WidgetBitmapDecoder.decodeBoundedRgb565(imgFile.absolutePath, maxDimensionPx = 192)
            assertNotNull(decoded)
            assertTrue(decoded!!.width <= 192 && decoded.height <= 192)
            assertEquals(Bitmap.Config.RGB_565, decoded.config)
            decoded.recycle()

            val track = sampleTrack().copy(artworkLocalPath = imgFile.absolutePath)
            WidgetSyncManager.syncWidgetState(context, track, isPlaying = true, isFavorite = true)
            val state = WidgetSyncManager.readState(context)
            assertEquals(track.id, state.trackId)
            assertEquals("Gurenge", state.title)
            assertEquals("Demon Slayer", state.workTitle)
            assertTrue(state.isPlaying)
            assertTrue(state.isFavorite)
        }
    }

    @Test
    fun `player and identification screens expose LRC export action buttons`() {
        val track = sampleTrack()
        var exportedTrackId: Long? = null

        composeRule.setContent {
            MaterialTheme {
                PlayerScreen(
                    playback = PlaybackUiState(
                        currentTrack = track,
                        isPlaying = false,
                        durationMs = 240_000L,
                        parsedLrcLines = LrcParser.parse(track.syncedLyricsLrc)
                    ),
                    isFavorite = true,
                    onToggleFavorite = {},
                    onBack = {},
                    onTogglePlayPause = {},
                    onSeekTo = {},
                    onSkipNext = {},
                    onSkipPrevious = {},
                    onToggleShuffle = {},
                    onCycleRepeat = {},
                    onOpenQueue = {},
                    onOpenIdentify = {},
                    onExportLrc = { exportedTrackId = it.id }
                )
            }
        }

        composeRule.onNodeWithTag("player_tab_1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("player_export_lrc_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("export_format_lrc").performClick()
        assertEquals(track.id, exportedTrackId)
    }

    @Test
    fun `identification editor triggers LRC export callback`() {
        val track = sampleTrack(id = 42L)
        var exportedId: Long? = null

        composeRule.setContent {
            MaterialTheme {
                IdentificationScreen(
                    tracks = listOf(track),
                    existingArtistNames = listOf("LiSA"),
                    identifyingIds = emptySet(),
                    autoResearchActive = false,
                    focusedTrackId = 42L,
                    currentPlayingTrackId = null,
                    isPlaying = false,
                    onTogglePlayPreview = {},
                    onReIdentify = { _, _ -> },
                    onReIdentifyField = { _, _ -> },
                    onReIdentifyAllIncomplete = {},
                    onCopyLocalImage = { _, _ -> null },
                    onSaveAndConfirm = { _, _ -> },
                    onExportLrc = { exportedId = it.id }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("identify_export_lrc_btn").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("LRC (.lrc)").performClick()
        assertEquals(42L, exportedId)
    }

    @Test
    fun `playlists screen shows smart playlists and statistics shortcut in personal tab`() {
        val track = sampleTrack(id = 55L)
        val smartGroups = listOf(
            SmartPlaylistGroup(SmartPlaylistType.MOST_PLAYED, listOf(track)),
            SmartPlaylistGroup(SmartPlaylistType.RECENTLY_PLAYED, listOf(track)),
            SmartPlaylistGroup(SmartPlaylistType.RECENTLY_ADDED, listOf(track)),
            SmartPlaylistGroup(SmartPlaylistType.NEVER_PLAYED, emptyList()),
            SmartPlaylistGroup(SmartPlaylistType.INCOMPLETE, emptyList())
        )
        var statsOpened = false

        composeRule.setContent {
            MaterialTheme {
                PlaylistsSheetContent(
                    animeGroups = emptyList(),
                    seriesGroups = emptyList(),
                    filmGroups = emptyList(),
                    artistGroups = emptyList(),
                    personalPlaylists = emptyList(),
                    probableArtistDuplicates = emptyList(),
                    allLibraryTracks = listOf(track),
                    currentPlayingTrackId = null,
                    isPlaying = false,
                    profileResearchActive = false,
                    searchingProfileKeys = emptySet(),
                    observePersonalTracks = { emptyFlow() },
                    onCopyLocalProfileImage = { _, _ -> null },
                    onPlayTracks = { _, _ -> },
                    onTogglePlayPreview = {},
                    onReIdentifyWork = { _, _ -> },
                    onReIdentifyArtist = {},
                    onReIdentifyAllWorks = {},
                    onReIdentifyAllArtists = {},
                    onSaveManualWork = { _, _, _, _, _, _, _, _ -> },
                    onSaveManualArtist = { _, _, _, _, _, _ -> },
                    onDeleteWorkProfiles = {},
                    onDeleteArtistProfiles = {},
                    onAssignTrackToWork = { _, _, _, _, _ -> },
                    onAssignTracksToWork = { _, _, _ -> },
                    onRemoveTrackFromWork = {},
                    onAssignTracksToArtist = { _, _ -> },
                    onRemoveTrackFromArtist = { _, _ -> },
                    onFetchAnimeSongSuggestions = { emptySet() },
                    onDismissProbableDuplicate = {},
                    onMergeProbableDuplicate = {},
                    onSavePersonalPlaylistProfile = { _, _, _, _, _ -> },
                    onAddTracksToPersonalPlaylist = { _, _ -> },
                    onCreatePersonalPlaylist = {},
                    onRenamePersonalPlaylist = { _, _ -> },
                    onDeletePersonalPlaylist = {},
                    onDeletePersonalPlaylists = {},
                    onRemoveFromPersonalPlaylist = { _, _ -> },
                    onReorderPersonalPlaylist = { _, _ -> },
                    smartPlaylists = smartGroups,
                    onOpenStatistics = { statsOpened = true }
                )
            }
        }

        composeRule.onNodeWithTag("playlists_tab_4").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("open_statistics_btn").assertIsDisplayed().performClick()
        assertTrue(statsOpened)

        composeRule.onNodeWithTag("smart_playlist_card_most_played").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("smart_track_row_55").assertIsDisplayed()
        composeRule.onNodeWithTag("smart_detail_back_btn").performClick()
        composeRule.waitForIdle()
    }

    @Test
    fun `statistics screen and settings screen widget-stats controls work cleanly`() {
        val track = sampleTrack(id = 77L, playCount = 9, totalListeningMs = 180_000L)
        val summary = ListeningStatsSummary(
            totalPlays = 9,
            totalListeningMs = 180_000L,
            playedTracksCount = 1,
            totalTracksCount = 3,
            topTracks = listOf(track),
            topWorks = listOf(
                RankedStatItem("Demon Slayer", "Animé • 1 titre", 9, 180_000L, tracks = listOf(track))
            ),
            topArtists = listOf(
                RankedStatItem("LiSA", "1 titre", 9, 180_000L, tracks = listOf(track))
            )
        )
        var resetCalled = false

        composeRule.setContent {
            MaterialTheme {
                StatisticsScreen(
                    stats = summary,
                    onPlayTracks = { _, _ -> },
                    onResetStats = { resetCalled = true }
                )
            }
        }

        composeRule.onNodeWithTag("stats_summary_card").assertIsDisplayed()
        // Le bloc « Ton récap » occupe de la hauteur : on fait défiler jusqu'au classement.
        composeRule.onNodeWithTag("stats_recap").assertIsDisplayed()
        composeRule.onNodeWithTag("stats_list").performScrollToNode(hasTestTag("stats_top_track_77"))
        composeRule.onNodeWithTag("stats_top_track_77").assertIsDisplayed()
        composeRule.onNodeWithTag("stats_tab_1").performClick()
        composeRule.onNodeWithTag("stats_top_work_0").assertIsDisplayed()
        composeRule.onNodeWithTag("stats_tab_2").performClick()
        composeRule.onNodeWithTag("stats_top_artist_0").assertIsDisplayed()
        composeRule.onNodeWithTag("stats_list").performScrollToNode(hasTestTag("stats_reset_btn"))
        composeRule.onNodeWithTag("stats_reset_btn").performClick()
        composeRule.onNodeWithTag("confirm_reset_stats_btn").performClick()
        assertTrue(resetCalled)
    }

    @Test
    fun `settings screen shows stats and reset actions`() {
        var openedStats = false
        var resetStats = false

        composeRule.setContent {
            MaterialTheme {
                SettingsScreen(
                    sleepConfig = SleepScheduleConfig(),
                    onSaveSleepSchedule = { _, _, _, _, _, _, _ -> },
                    onUpdatePreferences = { _, _ -> },
                    onToggleLockScreenPlayer = {},
                    onPreviewLockScreenPlayer = {},
                    onOpenStatistics = { openedStats = true },
                    onResetListeningStats = { resetStats = true }
                )
            }
        }

        composeRule.onNodeWithTag("settings_lazy_column")
            .performScrollToNode(hasTestTag("settings_open_stats_btn"))
        composeRule.onNodeWithTag("settings_open_stats_btn").performClick()
        assertTrue(openedStats)
        composeRule.onNodeWithTag("settings_lazy_column")
            .performScrollToNode(hasTestTag("settings_reset_stats_btn"))
        composeRule.onNodeWithTag("settings_reset_stats_btn").performClick()
        composeRule.onNodeWithTag("confirm_settings_reset_stats_btn").performClick()
        assertTrue(resetStats)
    }
}

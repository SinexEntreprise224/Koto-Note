package com.example.data.backup

import android.content.Context
import android.net.Uri
import com.example.data.local.KotoNoteDao
import com.example.data.local.KotoNoteDatabase
import com.example.data.lyrics.SyncedLyricsCodec
import com.example.data.preferences.AppPreferencesDataStore
import com.example.data.preferences.PersistedUiState
import com.example.data.preferences.SleepScheduleDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class BackupExportResult(
    val entriesCount: Int,
    val totalBytes: Long,
    val summary: String
)

class KotoNoteBackupExporter(
    private val context: Context,
    private val database: KotoNoteDatabase,
    private val dao: KotoNoteDao,
    private val sleepDataStore: SleepScheduleDataStore,
    private val appPreferencesDataStore: AppPreferencesDataStore? = null
) {

    suspend fun exportAllToZip(destinationUri: Uri): BackupExportResult = withContext(Dispatchers.IO) {
        // Flush SQLite WAL so kotonote_local.db contains all latest transactions
        runCatching {
            database.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(FULL)").use { cursor ->
                while (cursor.moveToNext()) {
                    // consume result row
                }
            }
        }

        val tracks = dao.getAllTracksIncludingHiddenOnce()
        val workProfiles = dao.getAnimeProfilesOnce()
        val artistProfiles = dao.getArtistProfilesOnce()
        val personalPlaylists = dao.getPersonalPlaylistsOnce()
        val playlistRefs = dao.getAllPlaylistTrackRefsOnce()
        val queueItems = dao.getQueueOnce()
        val folderRules = dao.getFolderRulesOnce()
        val analysisLogs = dao.getAllAnalysisLogsOnce()
        val excludedTracks = dao.getExcludedTracksOnce()
        val dismissedPairs = dao.getDismissedDuplicatePairsOnce()
        val catalogTracks = dao.getAllCatalogTracksOnce()
        val settings = sleepDataStore.getCurrent()
        val uiState = appPreferencesDataStore?.getCurrent()

        val rootJson = JSONObject().apply {
            put("app", "KotoNote")
            put("exportedAtIso", SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZ", Locale.US).format(Date()))
            put("databaseVersion", 9)
            put(
                "tracks",
                JSONArray().apply {
                    tracks.forEach { t ->
                        put(
                            JSONObject().apply {
                                put("id", t.id)
                                put("mediaStoreId", t.mediaStoreId)
                                put("contentUri", t.contentUri)
                                put("filePath", t.filePath)
                                put("fileName", t.fileName)
                                put("folderPath", t.folderPath)
                                put("sizeBytes", t.sizeBytes)
                                put("dateModifiedSec", t.dateModifiedSec)
                                put("format", t.format)
                                put("mimeType", t.mimeType)
                                put("bitrateKbps", t.bitrateKbps)
                                put("sampleRateHz", t.sampleRateHz)
                                put("durationMs", t.durationMs)
                                put("partialHash", t.partialHash)
                                put("fullHash", t.fullHash)
                                put("isHiddenFromLibrary", t.isHiddenFromLibrary)
                                put("fileMissing", t.fileMissing)
                                put("recognitionMode", t.recognitionMode.name)
                                put("confidenceScore", t.confidenceScore)
                                put("confidenceStatus", t.confidenceStatus.name)
                                put("title", t.title)
                                put("artist", t.artist)
                                put("genre", t.genre)
                                put("modeValidated", t.modeValidated)
                                put("researchAttempts", t.researchAttempts)
                                put("animeTitle", t.animeTitle)
                                put("animeThemeType", t.animeThemeType?.name)
                                put("animeThemeNumber", t.animeThemeNumber)
                                put("ostWorkTitle", t.ostWorkTitle)
                                put("ostWorkType", t.ostWorkType)
                                put("versionTag", t.versionTag)
                                put("featuredArtists", t.featuredArtists)
                                put("composer", t.composer)
                                put("albumArtist", t.albumArtist)
                                put("grouping", t.grouping)
                                put("trackNumberTag", t.trackNumberTag)
                                put("discNumberTag", t.discNumberTag)
                                put("metadataSource", t.metadataSource)
                                put("filenameSource", t.filenameSource)
                                put("manualOverrideFields", t.manualOverrideFields)
                                put("rejectedSourcesJson", t.rejectedSourcesJson)
                                put("resolvedFieldSourcesJson", t.resolvedFieldSourcesJson)
                                put("artworkLocalPath", t.artworkLocalPath)
                                put("artworkRemoteUrl", t.artworkRemoteUrl)
                                put("hasSyncedLyrics", SyncedLyricsCodec.hasValidSyncedTimecodes(t.syncedLyricsLrc))
                                put("lyricsSource", t.lyricsSource)
                                put("videoStreamUrl", t.videoStreamUrl)
                                put("videoTitle", t.videoTitle)
                                put("metadataWriteStatus", t.metadataWriteStatus.name)
                                put("lastAnalyzedAt", t.lastAnalyzedAt)
                                put("addedAt", t.addedAt)
                                put("playCount", t.playCount)
                                put("lastPlayedAt", t.lastPlayedAt)
                                put("totalListeningMs", t.totalListeningMs)
                            }
                        )
                    }
                }
            )
            put(
                "workProfiles",
                JSONArray().apply {
                    workProfiles.forEach { p ->
                        put(
                            JSONObject().apply {
                                put("id", p.id)
                                put("normalizedKey", p.normalizedKey)
                                put("displayName", p.displayName)
                                put("workCategory", p.workCategory.name)
                                put("imageRemoteUrl", p.imageRemoteUrl)
                                put("imageLocalPath", p.imageLocalPath)
                                put("mediaType", p.mediaType)
                                put("isManual", p.isManual)
                                put("researchAttempts", p.researchAttempts)
                                put("lastResearchedAt", p.lastResearchedAt)
                            }
                        )
                    }
                }
            )
            put(
                "artistProfiles",
                JSONArray().apply {
                    artistProfiles.forEach { a ->
                        put(
                            JSONObject().apply {
                                put("id", a.id)
                                put("normalizedKey", a.normalizedKey)
                                put("displayName", a.displayName)
                                put("imageRemoteUrl", a.imageRemoteUrl)
                                put("imageLocalPath", a.imageLocalPath)
                                put("isManual", a.isManual)
                                put("researchAttempts", a.researchAttempts)
                                put("lastResearchedAt", a.lastResearchedAt)
                            }
                        )
                    }
                }
            )
            put(
                "personalPlaylists",
                JSONArray().apply {
                    personalPlaylists.forEach { pl ->
                        put(
                            JSONObject().apply {
                                put("id", pl.id)
                                put("name", pl.name)
                                put("imageRemoteUrl", pl.imageRemoteUrl)
                                put("imageLocalPath", pl.imageLocalPath)
                                put("createdAt", pl.createdAt)
                            }
                        )
                    }
                }
            )
            put(
                "playlistTrackRefs",
                JSONArray().apply {
                    playlistRefs.forEach { ref ->
                        put(
                            JSONObject().apply {
                                put("playlistId", ref.playlistId)
                                put("trackId", ref.trackId)
                                put("position", ref.position)
                            }
                        )
                    }
                }
            )
            put(
                "queueItems",
                JSONArray().apply {
                    queueItems.forEach { q ->
                        put(
                            JSONObject().apply {
                                put("queueId", q.queueItem.queueId)
                                put("trackId", q.queueItem.trackId)
                                put("position", q.queueItem.position)
                            }
                        )
                    }
                }
            )
            put(
                "folderRules",
                JSONArray().apply {
                    folderRules.forEach { r ->
                        put(
                            JSONObject().apply {
                                put("id", r.id)
                                put("pathOrUri", r.pathOrUri)
                                put("displayName", r.displayName)
                                put("ruleType", r.ruleType.name)
                                put("isSystemDefault", r.isSystemDefault)
                                put("isSafTree", r.isSafTree)
                                put("createdAt", r.createdAt)
                            }
                        )
                    }
                }
            )
            put(
                "analysisLogs",
                JSONArray().apply {
                    analysisLogs.forEach { l ->
                        put(
                            JSONObject().apply {
                                put("id", l.id)
                                put("timestamp", l.timestamp)
                                put("triggerType", l.triggerType)
                                put("scannedCount", l.scannedCount)
                                put("newlyAddedCount", l.newlyAddedCount)
                                put("updatedCount", l.updatedCount)
                                put("identifiedCount", l.identifiedCount)
                                put("summary", l.summary)
                            }
                        )
                    }
                }
            )
            put(
                "excludedTracks",
                JSONArray().apply {
                    excludedTracks.forEach { ex ->
                        put(
                            JSONObject().apply {
                                put("contentUri", ex.contentUri)
                                put("filePath", ex.filePath)
                                put("title", ex.title)
                                put("excludedAt", ex.excludedAt)
                            }
                        )
                    }
                }
            )
            put(
                "dismissedDuplicatePairs",
                JSONArray().apply {
                    dismissedPairs.forEach { dp ->
                        put(
                            JSONObject().apply {
                                put("pairKey", dp.pairKey)
                                put("entityKind", dp.entityKind)
                                put("leftName", dp.leftName)
                                put("rightName", dp.rightName)
                                put("dismissedAt", dp.dismissedAt)
                            }
                        )
                    }
                }
            )
            put(
                "catalogTracks",
                JSONArray().apply {
                    catalogTracks.forEach { ct ->
                        put(
                            JSONObject().apply {
                                put("id", ct.id)
                                put("ownerType", ct.ownerType.name)
                                put("ownerKey", ct.ownerKey)
                                put("ownerDisplayName", ct.ownerDisplayName)
                                put("title", ct.title)
                                put("normalizedTitle", ct.normalizedTitle)
                                put("themeType", ct.themeType?.name)
                                put("themeNumber", ct.themeNumber)
                                put("episodeNote", ct.episodeNote)
                                put("artistCredit", ct.artistCredit)
                                put("durationMs", ct.durationMs)
                                put("matchedTrackId", ct.matchedTrackId)
                                put("matchScore", ct.matchScore)
                                put("isManualMatch", ct.isManualMatch)
                                put("updatedAt", ct.updatedAt)
                            }
                        )
                    }
                }
            )
        }

        val settingsJson = JSONObject().apply {
            put("sleepEnabled", settings.enabled)
            put("startHour", settings.startHour)
            put("startMinute", settings.startMinute)
            put("endHour", settings.endHour)
            put("endMinute", settings.endMinute)
            put("requireWifi", settings.requireWifi)
            put("requireCharging", settings.requireCharging)
            put("autoWriteTags", settings.autoWriteTags)
            put("lockScreenPlayerEnabled", settings.lockScreenPlayerEnabled)
            put("defaultMode", settings.defaultMode.name)
            put("lastRunTimestamp", settings.lastRunTimestamp)
            put("lastRunSummary", settings.lastRunSummary)
        }

        var entriesCount = 0
        var totalRawBytes = 0L
        val addedPaths = mutableSetOf<String>()

        val outStream = context.contentResolver.openOutputStream(destinationUri)
            ?: throw IllegalStateException("Impossible d'ouvrir le fichier ZIP de destination")

        outStream.use { rawOut ->
            ZipOutputStream(rawOut.buffered()).use { zos ->
                fun writeBytesEntry(entryName: String, bytes: ByteArray) {
                    if (!addedPaths.add(entryName)) return
                    zos.putNextEntry(ZipEntry(entryName))
                    zos.write(bytes)
                    zos.closeEntry()
                    entriesCount++
                    totalRawBytes += bytes.size
                }

                fun writeFileEntry(entryName: String, file: File) {
                    if (!file.exists() || !file.isFile || !addedPaths.add(entryName)) return
                    zos.putNextEntry(ZipEntry(entryName))
                    FileInputStream(file).use { input ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            zos.write(buffer, 0, read)
                            totalRawBytes += read
                        }
                    }
                    zos.closeEntry()
                    entriesCount++
                }

                // 1. SQLite database files
                val dbFile = context.getDatabasePath("kotonote_local.db")
                writeFileEntry("database/kotonote_local.db", dbFile)
                writeFileEntry("database/kotonote_local.db-wal", File("${dbFile.absolutePath}-wal"))
                writeFileEntry("database/kotonote_local.db-shm", File("${dbFile.absolutePath}-shm"))

                // 2. Full structured JSON dump
                writeBytesEntry("data/kotonote_full_export.json", rootJson.toString(2).toByteArray(Charsets.UTF_8))

                // 3. DataStore preferences (binary + readable JSON)
                val prefsFile = File(context.filesDir, "datastore/kotonote_settings.preferences_pb")
                writeFileEntry("preferences/kotonote_settings.preferences_pb", prefsFile)
                writeBytesEntry("preferences/settings.json", settingsJson.toString(2).toByteArray(Charsets.UTF_8))

                val uiPrefsFile = File(context.filesDir, "datastore/kotonote_ui_state.preferences_pb")
                writeFileEntry("preferences/kotonote_ui_state.preferences_pb", uiPrefsFile)
                if (uiState != null) {
                    val uiStateJson = Json { encodeDefaults = true; prettyPrint = true }
                        .encodeToString<PersistedUiState>(uiState)
                    writeBytesEntry("preferences/ui_state.json", uiStateJson.toByteArray(Charsets.UTF_8))
                }

                // 4. All artworks (cached track art, cached profile art, uploaded local profile art)
                listOf("artwork_cache", "profile_art").forEach { dirName ->
                    val dir = File(context.filesDir, dirName)
                    if (dir.exists() && dir.isDirectory) {
                        dir.walkTopDown()
                            .filter { it.isFile }
                            .forEach { file ->
                                val rel = file.relativeTo(context.filesDir).invariantSeparatorsPath
                                writeFileEntry("artworks/$rel", file)
                            }
                    }
                }

                // 5. All synced lyrics files (strictly timestamped)
                tracks.forEach { t ->
                    val safeTitle = t.title.replace(Regex("[^a-zA-Z0-9._ -]"), "_").take(64).ifBlank { "track" }
                    val synced = t.syncedLyricsLrc
                    if (!synced.isNullOrBlank() && SyncedLyricsCodec.hasValidSyncedTimecodes(synced)) {
                        writeBytesEntry(
                            "lyrics/${t.id}_${safeTitle}.lrc",
                            synced.toByteArray(Charsets.UTF_8)
                        )
                    }
                }

                // 6. Manifest summary
                val manifestText = buildString {
                    appendLine("KotoNote Export Complet")
                    appendLine("Date : ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.FRANCE).format(Date())}")
                    appendLine("Morceaux : ${tracks.size}")
                    appendLine("Oeuvres (Animes / Series / Films) : ${workProfiles.size}")
                    appendLine("Artistes : ${artistProfiles.size}")
                    appendLine("Titres de catalogues : ${catalogTracks.size}")
                    appendLine("Playlists personnelles : ${personalPlaylists.size}")
                    appendLine("Regles de dossiers : ${folderRules.size}")
                    appendLine("Journaux d'analyse : ${analysisLogs.size}")
                }
                writeBytesEntry("manifest.txt", manifestText.toByteArray(Charsets.UTF_8))
            }
        }

        BackupExportResult(
            entriesCount = entriesCount,
            totalBytes = totalRawBytes,
            summary = "Export terminé : $entriesCount fichier(s) sauvegardés dans le ZIP."
        )
    }
}

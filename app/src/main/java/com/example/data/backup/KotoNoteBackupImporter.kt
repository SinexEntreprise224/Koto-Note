package com.example.data.backup

import android.content.Context
import android.net.Uri
import com.example.data.local.AnimeProfileEntity
import com.example.data.local.ArtistProfileEntity
import com.example.data.local.CatalogTrackEntity
import com.example.data.local.DismissedDuplicatePairEntity
import com.example.data.local.ExcludedTrackEntity
import com.example.data.local.FolderRuleEntity
import com.example.data.local.KotoNoteDao
import com.example.data.local.PersonalPlaylistEntity
import com.example.data.local.PlaylistTrackCrossRef
import com.example.data.local.TrackEntity
import com.example.data.lyrics.SyncedLyricsCodec
import com.example.data.preferences.AppPreferencesDataStore
import com.example.data.preferences.PersistedUiState
import com.example.data.preferences.SleepScheduleDataStore
import com.example.data.recognition.AnimeArtistExclusionTracker
import com.example.domain.model.AnimeThemeType
import com.example.domain.model.CatalogOwnerType
import com.example.domain.model.ConfidenceStatus
import com.example.domain.model.FolderRuleType
import com.example.domain.model.MetadataWriteStatus
import com.example.domain.model.NameSimilarity
import com.example.domain.model.RecognitionMode
import com.example.domain.model.WorkCategory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipInputStream

data class BackupImportResult(
    val restoredTracks: Int,
    val restoredWorkProfiles: Int,
    val restoredArtistProfiles: Int,
    val restoredPlaylists: Int,
    val restoredArtworks: Int,
    val restoredSettings: Boolean,
    val summary: String
)

class KotoNoteBackupImporter(
    private val context: Context,
    private val dao: KotoNoteDao,
    private val sleepDataStore: SleepScheduleDataStore,
    private val appPreferencesDataStore: AppPreferencesDataStore? = null
) {

    suspend fun importAllFromZip(sourceUri: Uri): BackupImportResult = withContext(Dispatchers.IO) {
        val inStream = context.contentResolver.openInputStream(sourceUri)
            ?: throw IllegalStateException("Impossible d'ouvrir l'archive ZIP sélectionnée")

        var fullExportJsonText: String? = null
        var settingsJsonText: String? = null
        var uiStateJsonText: String? = null
        var restoredArtworks = 0
        val syncedLyricsByOldId = mutableMapOf<Long, String>()

        val filesRootCanonical = context.filesDir.canonicalFile

        inStream.use { rawIn ->
            ZipInputStream(rawIn.buffered()).use { zis ->
                val buffer = ByteArray(16 * 1024)
                while (true) {
                    val entry = zis.nextEntry ?: break
                    try {
                        if (entry.isDirectory) continue
                        val name = entry.name.replace('\\', '/').trimStart('/')

                        when {
                            name == "data/kotonote_full_export.json" -> {
                                fullExportJsonText = readEntryUtf8(zis, buffer, maxBytes = 25 * 1024 * 1024)
                            }
                            name == "preferences/settings.json" -> {
                                settingsJsonText = readEntryUtf8(zis, buffer, maxBytes = 1 * 1024 * 1024)
                            }
                            name == "preferences/ui_state.json" -> {
                                uiStateJsonText = readEntryUtf8(zis, buffer, maxBytes = 2 * 1024 * 1024)
                            }
                            name.startsWith("artworks/") -> {
                                val rel = name.removePrefix("artworks/").trimStart('/')
                                if (rel.isNotBlank() && !rel.contains("..")) {
                                    val destFile = File(filesRootCanonical, rel)
                                    val destCanonical = destFile.canonicalFile
                                    if (destCanonical.path.startsWith(filesRootCanonical.path + File.separator)) {
                                        destCanonical.parentFile?.mkdirs()
                                        destCanonical.outputStream().use { out ->
                                            while (true) {
                                                val read = zis.read(buffer)
                                                if (read <= 0) break
                                                out.write(buffer, 0, read)
                                            }
                                        }
                                        restoredArtworks++
                                    }
                                }
                            }
                            name.startsWith("lyrics/") -> {
                                val fileOnly = name.removePrefix("lyrics/")
                                val oldId = fileOnly.substringBefore('_').toLongOrNull()
                                if (oldId != null) {
                                    val text = readEntryUtf8(zis, buffer, maxBytes = 512 * 1024)
                                    if (text.isNotBlank()) {
                                        // Strict timecode enforcement: reject plain-text lyrics without timestamps
                                        SyncedLyricsCodec.importAndNormalizeToLrc(text).getOrNull()?.let { normalizedLrc ->
                                            syncedLyricsByOldId[oldId] = normalizedLrc
                                        }
                                    }
                                }
                            }
                        }
                    } finally {
                        zis.closeEntry()
                    }
                }
            }
        }

        if (fullExportJsonText.isNullOrBlank() && settingsJsonText.isNullOrBlank() && uiStateJsonText.isNullOrBlank()) {
            throw IllegalArgumentException("Cette archive ne contient aucune sauvegarde Anime Music valide")
        }

        var restoredTracks = 0
        var restoredWorkProfiles = 0
        var restoredArtistProfiles = 0
        var restoredPlaylists = 0
        var restoredSettings = false

        settingsJsonText?.let { raw ->
            runCatching {
                val s = JSONObject(raw)
                sleepDataStore.updateSleepSchedule(
                    enabled = s.optBoolean("sleepEnabled", false),
                    startHour = s.optInt("startHour", 23),
                    startMinute = s.optInt("startMinute", 30),
                    endHour = s.optInt("endHour", 6),
                    endMinute = s.optInt("endMinute", 30),
                    requireWifi = s.optBoolean("requireWifi", true),
                    requireCharging = s.optBoolean("requireCharging", false)
                )
                val defaultMode = s.optString("defaultMode").let { m ->
                    runCatching { RecognitionMode.valueOf(m) }.getOrNull()
                } ?: RecognitionMode.CLASSIC_MUSIC
                sleepDataStore.updatePreferences(
                    autoWriteTags = s.optBoolean("autoWriteTags", true),
                    defaultMode = defaultMode
                )
                sleepDataStore.updateLockScreenPlayerEnabled(
                    s.optBoolean("lockScreenPlayerEnabled", true)
                )
                restoredSettings = true
            }
        }

        val oldToNewTrackId = mutableMapOf<Long, Long>()

        fullExportJsonText?.let { raw ->
            val root = JSONObject(raw)

            // 1. Restore / reconcile tracks with existing local files
            val existingTracks = dao.getAllTracksIncludingHiddenOnce()
            val byUri = existingTracks.associateBy { it.contentUri }.toMutableMap()
            val byPath = existingTracks.filter { it.filePath.isNotBlank() }.associateBy { it.filePath }
            val byHash = existingTracks.filter { it.partialHash.isNotBlank() }.associateBy { it.partialHash }
            val byNameSize = existingTracks
                .filter { it.fileName.isNotBlank() && it.sizeBytes > 0L }
                .associateBy { "${it.fileName.lowercase()}|${it.sizeBytes}" }

            val tracksToUpdate = mutableListOf<TrackEntity>()
            val tracksArray = root.optJSONArray("tracks") ?: JSONArray()

            for (i in 0 until tracksArray.length()) {
                val obj = tracksArray.optJSONObject(i) ?: continue
                val oldId = obj.optLong("id", -1L)
                val uri = obj.optString("contentUri")
                val filePath = obj.optString("filePath")
                val fileName = obj.optString("fileName")
                val sizeBytes = obj.optLong("sizeBytes", 0L)
                val partialHash = obj.optString("partialHash")

                val match = byUri[uri]
                    ?: filePath.takeIf { it.isNotBlank() }?.let { byPath[it] }
                    ?: partialHash.takeIf { it.isNotBlank() }?.let { byHash[it] }
                    ?: if (fileName.isNotBlank() && sizeBytes > 0L) {
                        byNameSize["${fileName.lowercase()}|$sizeBytes"]
                    } else null

                val restoredArtLocal = remapArtworkPath(optNullableString(obj, "artworkLocalPath"))
                val existingSynced = match?.syncedLyricsLrc?.takeIf { SyncedLyricsCodec.hasValidSyncedTimecodes(it) }
                val restoredSynced = syncedLyricsByOldId[oldId] ?: existingSynced
                val restoredMode = optNullableString(obj, "recognitionMode")
                    ?.let { m -> runCatching { RecognitionMode.valueOf(m) }.getOrNull() }
                    ?: RecognitionMode.CLASSIC_MUSIC
                val restoredConfStatus = optNullableString(obj, "confidenceStatus")
                    ?.let { s -> runCatching { ConfidenceStatus.valueOf(s) }.getOrNull() }
                    ?: ConfidenceStatus.UNIDENTIFIED
                val restoredThemeType = optNullableString(obj, "animeThemeType")
                    ?.let { t -> runCatching { AnimeThemeType.valueOf(t) }.getOrNull() }
                val restoredWriteStatus = optNullableString(obj, "metadataWriteStatus")
                    ?.let { w -> runCatching { MetadataWriteStatus.valueOf(w) }.getOrNull() }
                    ?: MetadataWriteStatus.NOT_WRITTEN

                if (match != null) {
                    val updated = match.copy(
                        isHiddenFromLibrary = obj.optBoolean("isHiddenFromLibrary", match.isHiddenFromLibrary),
                        recognitionMode = restoredMode,
                        confidenceScore = obj.optInt("confidenceScore", match.confidenceScore),
                        confidenceStatus = restoredConfStatus,
                        title = obj.optString("title").ifBlank { match.title },
                        artist = obj.optString("artist", match.artist),
                        singer = "",
                        album = "",
                        year = null,
                        genre = obj.optString("genre", match.genre),
                        modeValidated = obj.optBoolean("modeValidated", match.modeValidated),
                        researchAttempts = obj.optInt("researchAttempts", match.researchAttempts),
                        animeTitle = optNullableString(obj, "animeTitle"),
                        animeSeasonOrArc = null,
                        animeThemeType = restoredThemeType,
                        animeThemeNumber = if (obj.has("animeThemeNumber") && !obj.isNull("animeThemeNumber")) {
                            obj.optInt("animeThemeNumber")
                        } else null,
                        ostWorkTitle = optNullableString(obj, "ostWorkTitle"),
                        ostWorkType = optNullableString(obj, "ostWorkType"),
                        versionTag = optNullableString(obj, "versionTag") ?: match.versionTag,
                        featuredArtists = optNullableString(obj, "featuredArtists") ?: match.featuredArtists,
                        composer = optNullableString(obj, "composer") ?: match.composer,
                        albumArtist = optNullableString(obj, "albumArtist") ?: match.albumArtist,
                        grouping = optNullableString(obj, "grouping") ?: match.grouping,
                        trackNumberTag = if (obj.has("trackNumberTag") && !obj.isNull("trackNumberTag")) obj.optInt("trackNumberTag") else match.trackNumberTag,
                        discNumberTag = if (obj.has("discNumberTag") && !obj.isNull("discNumberTag")) obj.optInt("discNumberTag") else match.discNumberTag,
                        metadataSource = optNullableString(obj, "metadataSource") ?: match.metadataSource,
                        filenameSource = optNullableString(obj, "filenameSource") ?: match.filenameSource,
                        manualOverrideFields = optNullableString(obj, "manualOverrideFields") ?: match.manualOverrideFields,
                        rejectedSourcesJson = optNullableString(obj, "rejectedSourcesJson") ?: match.rejectedSourcesJson,
                        resolvedFieldSourcesJson = optNullableString(obj, "resolvedFieldSourcesJson") ?: match.resolvedFieldSourcesJson,
                        artworkLocalPath = restoredArtLocal ?: match.artworkLocalPath,
                        artworkRemoteUrl = optNullableString(obj, "artworkRemoteUrl") ?: match.artworkRemoteUrl,
                        syncedLyricsLrc = restoredSynced,
                        plainLyrics = null,
                        lyricsSource = optNullableString(obj, "lyricsSource") ?: match.lyricsSource,
                        metadataWriteStatus = restoredWriteStatus,
                        lastAnalyzedAt = obj.optLong("lastAnalyzedAt", match.lastAnalyzedAt),
                        playCount = maxOf(match.playCount, obj.optInt("playCount", 0)),
                        lastPlayedAt = maxOf(match.lastPlayedAt, obj.optLong("lastPlayedAt", 0L)),
                        totalListeningMs = maxOf(match.totalListeningMs, obj.optLong("totalListeningMs", 0L))
                    )
                    tracksToUpdate.add(updated)
                    if (oldId > 0L) oldToNewTrackId[oldId] = match.id
                    restoredTracks++
                } else if (uri.isNotBlank()) {
                    // Preserve metadata record cleanly as fileMissing = true so a future scan reconnects via partialHash
                    val insertedTrack = TrackEntity(
                        mediaStoreId = if (obj.has("mediaStoreId") && !obj.isNull("mediaStoreId")) {
                            obj.optLong("mediaStoreId")
                        } else null,
                        contentUri = uri,
                        filePath = filePath,
                        fileName = fileName.ifBlank { "audio.mp3" },
                        folderPath = obj.optString("folderPath"),
                        sizeBytes = sizeBytes,
                        dateModifiedSec = obj.optLong("dateModifiedSec", 0L),
                        format = obj.optString("format", "MP3"),
                        mimeType = obj.optString("mimeType", "audio/*"),
                        bitrateKbps = obj.optInt("bitrateKbps", 0),
                        sampleRateHz = obj.optInt("sampleRateHz", 0),
                        durationMs = obj.optLong("durationMs", 0L),
                        partialHash = partialHash,
                        fullHash = obj.optString("fullHash"),
                        isHiddenFromLibrary = obj.optBoolean("isHiddenFromLibrary", false),
                        fileMissing = true,
                        recognitionMode = restoredMode,
                        confidenceScore = obj.optInt("confidenceScore", 0),
                        confidenceStatus = restoredConfStatus,
                        title = obj.optString("title").ifBlank { fileName.substringBeforeLast('.').ifBlank { "Titre" } },
                        artist = obj.optString("artist"),
                        singer = "",
                        album = "",
                        year = null,
                        genre = obj.optString("genre"),
                        modeValidated = obj.optBoolean("modeValidated", false),
                        researchAttempts = obj.optInt("researchAttempts", 0),
                        animeTitle = optNullableString(obj, "animeTitle"),
                        animeSeasonOrArc = null,
                        animeThemeType = restoredThemeType,
                        animeThemeNumber = if (obj.has("animeThemeNumber") && !obj.isNull("animeThemeNumber")) {
                            obj.optInt("animeThemeNumber")
                        } else null,
                        ostWorkTitle = optNullableString(obj, "ostWorkTitle"),
                        ostWorkType = optNullableString(obj, "ostWorkType"),
                        versionTag = optNullableString(obj, "versionTag"),
                        featuredArtists = optNullableString(obj, "featuredArtists").orEmpty(),
                        composer = optNullableString(obj, "composer").orEmpty(),
                        albumArtist = optNullableString(obj, "albumArtist").orEmpty(),
                        grouping = optNullableString(obj, "grouping").orEmpty(),
                        trackNumberTag = if (obj.has("trackNumberTag") && !obj.isNull("trackNumberTag")) obj.optInt("trackNumberTag") else null,
                        discNumberTag = if (obj.has("discNumberTag") && !obj.isNull("discNumberTag")) obj.optInt("discNumberTag") else null,
                        metadataSource = optNullableString(obj, "metadataSource").orEmpty(),
                        filenameSource = optNullableString(obj, "filenameSource").orEmpty(),
                        manualOverrideFields = optNullableString(obj, "manualOverrideFields").orEmpty(),
                        rejectedSourcesJson = optNullableString(obj, "rejectedSourcesJson").orEmpty(),
                        resolvedFieldSourcesJson = optNullableString(obj, "resolvedFieldSourcesJson").orEmpty(),
                        artworkLocalPath = restoredArtLocal,
                        artworkRemoteUrl = optNullableString(obj, "artworkRemoteUrl"),
                        syncedLyricsLrc = restoredSynced,
                        plainLyrics = null,
                        lyricsSource = optNullableString(obj, "lyricsSource"),
                        metadataWriteStatus = restoredWriteStatus,
                        lastAnalyzedAt = obj.optLong("lastAnalyzedAt", 0L),
                        addedAt = obj.optLong("addedAt", System.currentTimeMillis()),
                        playCount = obj.optInt("playCount", 0),
                        lastPlayedAt = obj.optLong("lastPlayedAt", 0L),
                        totalListeningMs = obj.optLong("totalListeningMs", 0L)
                    )
                    val newId = dao.insertTrack(insertedTrack)
                    byUri[uri] = insertedTrack.copy(id = newId)
                    if (oldId > 0L) oldToNewTrackId[oldId] = newId
                    restoredTracks++
                }
            }
            if (tracksToUpdate.isNotEmpty()) {
                tracksToUpdate.chunked(200).forEach { batch -> dao.updateTracks(batch) }
            }

            // 2. Restore Work profiles (Animes / Séries / Films)
            val existingWorks = dao.getAnimeProfilesOnce().associateBy { it.normalizedKey }
            val workArr = root.optJSONArray("workProfiles") ?: JSONArray()
            for (i in 0 until workArr.length()) {
                val obj = workArr.optJSONObject(i) ?: continue
                val key = obj.optString("normalizedKey").trim().lowercase()
                val displayName = obj.optString("displayName").trim()
                if (key.isBlank() || displayName.isBlank()) continue
                val existing = existingWorks[key]
                val category = optNullableString(obj, "workCategory")
                    ?.let { c -> runCatching { WorkCategory.valueOf(c) }.getOrNull() }
                    ?: WorkCategory.ANIME
                dao.upsertAnimeProfile(
                    AnimeProfileEntity(
                        id = existing?.id ?: 0L,
                        normalizedKey = key,
                        displayName = displayName,
                        workCategory = category,
                        description = "",
                        imageRemoteUrl = optNullableString(obj, "imageRemoteUrl") ?: existing?.imageRemoteUrl,
                        imageLocalPath = remapArtworkPath(optNullableString(obj, "imageLocalPath")) ?: existing?.imageLocalPath,
                        year = null,
                        mediaType = optNullableString(obj, "mediaType") ?: existing?.mediaType,
                        isManual = obj.optBoolean("isManual", true),
                        researchAttempts = obj.optInt("researchAttempts", existing?.researchAttempts ?: 0),
                        lastResearchedAt = obj.optLong("lastResearchedAt", existing?.lastResearchedAt ?: 0L)
                    )
                )
                restoredWorkProfiles++
            }

            // 3. Restore Artist profiles (blocking any entry that matches a registered anime/work)
            val exclusionCorpus = AnimeArtistExclusionTracker.buildCorpus(
                workProfiles = dao.getAnimeProfilesOnce(),
                tracks = dao.getAllActiveTracksOnce()
            )
            dao.getAllActiveTracksOnce().forEach { track ->
                val cleaned = AnimeArtistExclusionTracker.sanitizeTrackIfArtistIsWork(track, exclusionCorpus)
                if (cleaned != null && cleaned != track) {
                    dao.updateTrack(cleaned)
                }
            }
            val existingArtists = dao.getArtistProfilesOnce().associateBy { it.normalizedKey }
            existingArtists.values.forEach { artist ->
                if (AnimeArtistExclusionTracker.isBlockedAnimeAsArtist(artist.displayName, exclusionCorpus) ||
                    AnimeArtistExclusionTracker.isBlockedAnimeAsArtist(artist.normalizedKey, exclusionCorpus)
                ) {
                    dao.deleteArtistProfile(artist.id)
                }
            }
            val artistArr = root.optJSONArray("artistProfiles") ?: JSONArray()
            for (i in 0 until artistArr.length()) {
                val obj = artistArr.optJSONObject(i) ?: continue
                val key = obj.optString("normalizedKey").trim().lowercase()
                val displayName = obj.optString("displayName").trim()
                if (key.isBlank() || displayName.isBlank()) continue
                if (AnimeArtistExclusionTracker.isBlockedAnimeAsArtist(displayName, exclusionCorpus) ||
                    AnimeArtistExclusionTracker.isBlockedAnimeAsArtist(key, exclusionCorpus)
                ) {
                    continue
                }
                val existing = existingArtists[key]
                dao.upsertArtistProfile(
                    ArtistProfileEntity(
                        id = existing?.id ?: 0L,
                        normalizedKey = key,
                        displayName = displayName,
                        description = "",
                        imageRemoteUrl = optNullableString(obj, "imageRemoteUrl") ?: existing?.imageRemoteUrl,
                        imageLocalPath = remapArtworkPath(optNullableString(obj, "imageLocalPath")) ?: existing?.imageLocalPath,
                        isManual = obj.optBoolean("isManual", true),
                        researchAttempts = obj.optInt("researchAttempts", existing?.researchAttempts ?: 0),
                        lastResearchedAt = obj.optLong("lastResearchedAt", existing?.lastResearchedAt ?: 0L)
                    )
                )
                restoredArtistProfiles++
            }

            // 4. Restore Personal Playlists + track links
            val existingPlaylists = dao.getPersonalPlaylistsOnce()
                .associateBy { it.name.trim().lowercase() }
                .toMutableMap()
            val oldToNewPlaylistId = mutableMapOf<Long, Long>()
            val plArr = root.optJSONArray("personalPlaylists") ?: JSONArray()
            for (i in 0 until plArr.length()) {
                val obj = plArr.optJSONObject(i) ?: continue
                val oldPlId = obj.optLong("id", -1L)
                val name = obj.optString("name").trim()
                if (name.isBlank()) continue
                val key = name.lowercase()
                val existing = existingPlaylists[key]
                val remappedLocal = remapArtworkPath(optNullableString(obj, "imageLocalPath"))
                val remoteUrl = optNullableString(obj, "imageRemoteUrl")
                val targetId = if (existing != null) {
                    dao.updatePersonalPlaylist(
                        existing.copy(
                            imageRemoteUrl = remoteUrl ?: existing.imageRemoteUrl,
                            imageLocalPath = remappedLocal ?: existing.imageLocalPath
                        )
                    )
                    existing.id
                } else {
                    val entity = PersonalPlaylistEntity(
                        name = name,
                        imageRemoteUrl = remoteUrl,
                        imageLocalPath = remappedLocal,
                        createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                    )
                    val newId = dao.insertPersonalPlaylist(entity)
                    existingPlaylists[key] = entity.copy(id = newId)
                    newId
                }
                if (oldPlId > 0L) oldToNewPlaylistId[oldPlId] = targetId
                restoredPlaylists++
            }

            val refsArr = root.optJSONArray("playlistTrackRefs") ?: JSONArray()
            for (i in 0 until refsArr.length()) {
                val obj = refsArr.optJSONObject(i) ?: continue
                val mappedPlId = oldToNewPlaylistId[obj.optLong("playlistId", -1L)] ?: continue
                val mappedTrackId = oldToNewTrackId[obj.optLong("trackId", -1L)] ?: continue
                val pos = obj.optInt("position", 0)
                dao.upsertPlaylistTrackRef(
                    PlaylistTrackCrossRef(
                        playlistId = mappedPlId,
                        trackId = mappedTrackId,
                        position = pos
                    )
                )
            }

            // 5. Restore Folder Rules (avoid duplicating existing path/ruleType)
            val existingRules = dao.getFolderRulesOnce()
                .map { "${it.pathOrUri}|${it.ruleType.name}" }
                .toHashSet()
            val rulesArr = root.optJSONArray("folderRules") ?: JSONArray()
            for (i in 0 until rulesArr.length()) {
                val obj = rulesArr.optJSONObject(i) ?: continue
                val pathOrUri = obj.optString("pathOrUri").trim()
                val ruleType = optNullableString(obj, "ruleType")
                    ?.let { r -> runCatching { FolderRuleType.valueOf(r) }.getOrNull() }
                    ?: continue
                if (pathOrUri.isBlank() || !existingRules.add("$pathOrUri|${ruleType.name}")) continue
                dao.insertFolderRule(
                    FolderRuleEntity(
                        pathOrUri = pathOrUri,
                        displayName = obj.optString("displayName").ifBlank { pathOrUri },
                        ruleType = ruleType,
                        isSystemDefault = obj.optBoolean("isSystemDefault", false),
                        isSafTree = obj.optBoolean("isSafTree", false),
                        createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                    )
                )
            }

            // 6. Restore Excluded Tracks
            val excludedArr = root.optJSONArray("excludedTracks") ?: JSONArray()
            for (i in 0 until excludedArr.length()) {
                val obj = excludedArr.optJSONObject(i) ?: continue
                val uri = obj.optString("contentUri").trim()
                if (uri.isBlank()) continue
                dao.upsertExcludedTrack(
                    ExcludedTrackEntity(
                        contentUri = uri,
                        filePath = obj.optString("filePath"),
                        title = obj.optString("title"),
                        excludedAt = obj.optLong("excludedAt", System.currentTimeMillis())
                    )
                )
            }

            // 7. Restore Dismissed Duplicate Pairs
            val dismissedArr = root.optJSONArray("dismissedDuplicatePairs") ?: JSONArray()
            for (i in 0 until dismissedArr.length()) {
                val obj = dismissedArr.optJSONObject(i) ?: continue
                val pairKey = obj.optString("pairKey").trim()
                val leftName = obj.optString("leftName").trim()
                val rightName = obj.optString("rightName").trim()
                if (pairKey.isBlank() || leftName.isBlank() || rightName.isBlank()) continue
                dao.upsertDismissedDuplicatePair(
                    DismissedDuplicatePairEntity(
                        pairKey = pairKey,
                        entityKind = obj.optString("entityKind", "ARTIST"),
                        leftName = leftName,
                        rightName = rightName,
                        dismissedAt = obj.optLong("dismissedAt", System.currentTimeMillis())
                    )
                )
            }

            // 8. Restore Catalog Tracks (Artists, Animes OP/ED/OST, Films & Series OST)
            val catalogArr = root.optJSONArray("catalogTracks") ?: JSONArray()
            if (catalogArr.length() > 0) {
                val existingCatalogByKey = dao.getAllCatalogTracksOnce().associateBy { ct ->
                    "${ct.ownerType.name}|${ct.ownerKey}|${ct.normalizedTitle}|${ct.themeType?.name ?: ""}|${ct.themeNumber ?: -1}"
                }
                val validTrackIds = dao.getAllTracksIncludingHiddenOnce().map { it.id }.toSet()
                val toUpsert = mutableListOf<CatalogTrackEntity>()
                for (i in 0 until catalogArr.length()) {
                    val obj = catalogArr.optJSONObject(i) ?: continue
                    val ownerType = optNullableString(obj, "ownerType")
                        ?.let { runCatching { CatalogOwnerType.valueOf(it) }.getOrNull() }
                        ?: continue
                    val ownerKey = obj.optString("ownerKey").trim().lowercase()
                    val ownerDisplayName = obj.optString("ownerDisplayName").trim()
                    val title = obj.optString("title").trim()
                    if (ownerKey.isBlank() || ownerDisplayName.isBlank() || title.isBlank()) continue
                    if (ownerType == CatalogOwnerType.ARTIST &&
                        (AnimeArtistExclusionTracker.isBlockedAnimeAsArtist(ownerDisplayName, exclusionCorpus) ||
                            AnimeArtistExclusionTracker.isBlockedAnimeAsArtist(ownerKey, exclusionCorpus))
                    ) {
                        continue
                    }
                    val normTitle = obj.optString("normalizedTitle").trim().ifBlank { NameSimilarity.normalize(title) }
                    val themeType = optNullableString(obj, "themeType")
                        ?.let { runCatching { AnimeThemeType.valueOf(it) }.getOrNull() }
                    val themeNumber = if (obj.has("themeNumber") && !obj.isNull("themeNumber")) {
                        obj.optInt("themeNumber")
                    } else null

                    // Enforce Film & Series OST-only constraint
                    val effectiveThemeType = if (ownerType == CatalogOwnerType.FILM || ownerType == CatalogOwnerType.SERIES) {
                        AnimeThemeType.OST
                    } else themeType
                    val effectiveThemeNumber = if (ownerType == CatalogOwnerType.FILM || ownerType == CatalogOwnerType.SERIES) {
                        null
                    } else themeNumber

                    val oldMatchedId = if (obj.has("matchedTrackId") && !obj.isNull("matchedTrackId")) {
                        obj.optLong("matchedTrackId").takeIf { it > 0L }
                    } else null
                    val mappedMatchedId = oldMatchedId?.let { oldId ->
                        oldToNewTrackId[oldId] ?: oldId.takeIf { it in validTrackIds }
                    }
                    val isManualMatch = mappedMatchedId != null && obj.optBoolean("isManualMatch", false)
                    val matchScore = if (mappedMatchedId != null) obj.optInt("matchScore", 0) else 0

                    val compositeKey = "${ownerType.name}|$ownerKey|$normTitle|${effectiveThemeType?.name ?: ""}|${effectiveThemeNumber ?: -1}"
                    val existing = existingCatalogByKey[compositeKey]
                    toUpsert += CatalogTrackEntity(
                        id = existing?.id ?: 0L,
                        ownerType = ownerType,
                        ownerKey = ownerKey,
                        ownerDisplayName = ownerDisplayName,
                        title = title,
                        normalizedTitle = normTitle,
                        themeType = effectiveThemeType,
                        themeNumber = effectiveThemeNumber,
                        episodeNote = optNullableString(obj, "episodeNote"),
                        artistCredit = obj.optString("artistCredit"),
                        durationMs = obj.optLong("durationMs", 0L),
                        matchedTrackId = mappedMatchedId ?: existing?.matchedTrackId,
                        matchScore = if (mappedMatchedId != null) matchScore else (existing?.matchScore ?: 0),
                        isManualMatch = if (mappedMatchedId != null) isManualMatch else (existing?.isManualMatch ?: false),
                        updatedAt = obj.optLong("updatedAt", System.currentTimeMillis())
                    )
                }
                if (toUpsert.isNotEmpty()) {
                    toUpsert.chunked(200).forEach { batch -> dao.upsertCatalogTracks(batch) }
                }
            }
        }

        // Restore persisted UI state & scroll positions (after track ID remapping)
        if (!uiStateJsonText.isNullOrBlank() && appPreferencesDataStore != null) {
            runCatching {
                val parsed = Json { ignoreUnknownKeys = true }.decodeFromString<PersistedUiState>(uiStateJsonText!!)
                val remappedLastTrack = parsed.playback.lastTrackId?.let { oldId ->
                    oldToNewTrackId[oldId] ?: oldId
                }
                appPreferencesDataStore.restoreFullSnapshot(
                    parsed.copy(playback = parsed.playback.copy(lastTrackId = remappedLastTrack))
                )
                restoredSettings = true
            }
        }

        val summary = "Restauration terminée : $restoredTracks morceau(x), $restoredWorkProfiles œuvre(s), $restoredArtistProfiles artiste(s), $restoredPlaylists playlist(s) et $restoredArtworks pochette(s)."
        BackupImportResult(
            restoredTracks = restoredTracks,
            restoredWorkProfiles = restoredWorkProfiles,
            restoredArtistProfiles = restoredArtistProfiles,
            restoredPlaylists = restoredPlaylists,
            restoredArtworks = restoredArtworks,
            restoredSettings = restoredSettings,
            summary = summary
        )
    }

    private fun readEntryUtf8(zis: ZipInputStream, buffer: ByteArray, maxBytes: Int): String {
        val baos = ByteArrayOutputStream()
        var total = 0
        while (true) {
            val read = zis.read(buffer)
            if (read <= 0) break
            if (total + read > maxBytes) {
                throw IllegalStateException("Fichier interne trop volumineux dans l'archive ZIP")
            }
            baos.write(buffer, 0, read)
            total += read
        }
        return baos.toString(Charsets.UTF_8.name())
    }

    private fun optNullableString(obj: JSONObject, key: String): String? {
        if (!obj.has(key) || obj.isNull(key)) return null
        return obj.optString(key).takeIf { it.isNotBlank() && it != "null" }
    }

    private fun remapArtworkPath(rawPath: String?): String? {
        val raw = rawPath?.replace('\\', '/')?.takeIf { it.isNotBlank() && it != "null" } ?: return null
        val idxCache = raw.indexOf("artwork_cache/")
        val idxProf = raw.indexOf("profile_art/")
        val rel = when {
            idxCache >= 0 -> raw.substring(idxCache)
            idxProf >= 0 -> raw.substring(idxProf)
            else -> null
        }
        if (rel != null) {
            val local = File(context.filesDir, rel)
            if (local.exists() && local.isFile) return local.absolutePath
        }
        return File(raw).takeIf { it.exists() && it.isFile }?.absolutePath
    }
}

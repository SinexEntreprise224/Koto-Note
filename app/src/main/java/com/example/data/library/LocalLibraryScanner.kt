package com.example.data.library

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.documentfile.provider.DocumentFile
import com.example.data.local.FolderRuleEntity
import com.example.data.local.KotoNoteDao
import com.example.data.local.TrackEntity
import com.example.data.metadata.AudioMetadataEngine
import com.example.domain.model.ConfidenceStatus
import com.example.domain.model.FolderRuleType
import com.example.domain.model.RecognitionMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.security.MessageDigest

data class ScanSummary(
    val scannedCount: Int,
    val newlyAddedCount: Int,
    val updatedCount: Int,
    val movedCount: Int,
    val missingCount: Int,
    val discoveredTracks: List<TrackEntity>
)

class LocalLibraryScanner(
    private val context: Context,
    private val dao: KotoNoteDao,
    private val metadataEngine: AudioMetadataEngine
) {

    suspend fun ensureDefaultFolderRules() = withContext(Dispatchers.IO) {
        val existing = dao.getFolderRulesOnce()
        if (existing.none { it.isSystemDefault }) {
            FolderExclusionPolicy.defaultRules.forEach { def ->
                dao.insertFolderRule(
                    FolderRuleEntity(
                        pathOrUri = def.pattern,
                        displayName = def.displayName,
                        ruleType = def.ruleType,
                        isSystemDefault = true
                    )
                )
            }
        }
    }

    suspend fun scanIncremental(): ScanSummary = withContext(Dispatchers.IO) {
        ensureDefaultFolderRules()
        val rules = dao.getFolderRulesOnce()
        val existingTracks = dao.getAllTracksIncludingHiddenOnce()
        val excludedTracks = dao.getExcludedTracksOnce()
        val excludedUris = excludedTracks.map { it.contentUri }.toHashSet()
        val excludedPaths = excludedTracks.map { it.filePath }.filter { it.isNotBlank() }.toHashSet()
        val excludedHashes = excludedTracks.map { it.partialHash }.filter { it.isNotBlank() }.toHashSet()
        val byUri = existingTracks.associateBy { it.contentUri }
        val seenUris = mutableSetOf<String>()

        var scanned = 0
        var added = 0
        var updated = 0
        var moved = 0
        val tracksToInspect = mutableListOf<TrackEntity>()
        val tracksToInsert = mutableListOf<TrackEntity>()
        val tracksToUpdate = mutableListOf<TrackEntity>()

        // 1. Query MediaStore audio files (without copying any audio files)
        val projection = mutableListOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.DATE_MODIFIED,
            MediaStore.Audio.Media.MIME_TYPE,
            MediaStore.Audio.Media.DURATION
        ).apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Audio.Media.RELATIVE_PATH)
            }
            @Suppress("DEPRECATION")
            add(MediaStore.Audio.Media.DATA)
        }.toTypedArray()

        runCatching {
            context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                "${MediaStore.Audio.Media.DATE_MODIFIED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
                val modCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_MODIFIED)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.MIME_TYPE)
                val durCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                @Suppress("DEPRECATION")
                val dataCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)
                val relCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH)
                } else -1

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val fileName = cursor.getString(nameCol) ?: continue
                    val sizeBytes = cursor.getLong(sizeCol)
                    val dateModified = cursor.getLong(modCol)
                    val mimeType = cursor.getString(mimeCol) ?: "audio/*"
                    val durationMs = cursor.getLong(durCol)
                    val rawPath = if (dataCol >= 0) cursor.getString(dataCol) else null
                    val relPath = if (relCol >= 0) cursor.getString(relCol) else null
                    val filePath = rawPath ?: "${relPath.orEmpty()}$fileName"
                    val folderPath = File(filePath).parent ?: relPath ?: "/"

                    if (sizeBytes <= 0L) continue
                    if (!FolderExclusionPolicy.isPathIncluded(folderPath, fileName, durationMs, rules)) {
                        continue
                    }

                    val contentUri = ContentUris.withAppendedId(
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                        id
                    ).toString()
                    if (contentUri in excludedUris || filePath in excludedPaths) {
                        continue
                    }
                    val existing = byUri[contentUri]
                    if (existing?.isHiddenFromLibrary == true) {
                        continue
                    }
                    seenUris.add(contentUri)
                    scanned++

                    if (existing != null &&
                        existing.sizeBytes == sizeBytes &&
                        existing.dateModifiedSec == dateModified &&
                        existing.filePath == filePath
                    ) {
                        // Incremental skip: unchanged file!
                        if (existing.fileMissing) {
                            tracksToUpdate.add(existing.copy(fileMissing = false))
                        }
                        continue
                    }

                    val format = inferFormat(fileName, mimeType)
                    val partialHash = computePartialHash(Uri.parse(contentUri), sizeBytes)
                    if (partialHash.isNotEmpty() && partialHash in excludedHashes) {
                        continue
                    }
                    val extracted = metadataEngine.extractMetadata(
                        contentUri = Uri.parse(contentUri),
                        filePath = filePath,
                        fileName = fileName,
                        format = format
                    )

                    // Check if file was moved (same partial hash, different URI)
                    val movedMatch = if (existing == null && partialHash.isNotEmpty()) {
                        dao.findByPartialHash(partialHash)?.takeIf { it.contentUri !in seenUris }
                    } else null

                    if (movedMatch != null) {
                        val refreshed = movedMatch.copy(
                            mediaStoreId = id,
                            contentUri = contentUri,
                            filePath = filePath,
                            fileName = fileName,
                            folderPath = folderPath,
                            dateModifiedSec = dateModified,
                            fileMissing = false
                        )
                        tracksToUpdate.add(refreshed)
                        moved++
                    } else if (existing != null) {
                        val refreshed = existing.copy(
                            filePath = filePath,
                            fileName = fileName,
                            folderPath = folderPath,
                            sizeBytes = sizeBytes,
                            dateModifiedSec = dateModified,
                            format = format,
                            mimeType = mimeType,
                            bitrateKbps = extracted.bitrateKbps,
                            sampleRateHz = extracted.sampleRateHz,
                            durationMs = if (extracted.durationMs > 0) extracted.durationMs else durationMs,
                            partialHash = partialHash,
                            audioSignature = extracted.audioSignature,
                            fileMissing = false,
                            syncedLyricsLrc = existing.syncedLyricsLrc ?: extracted.sidecarLrc,
                            artworkLocalPath = existing.artworkLocalPath ?: extracted.artworkLocalPath,
                            composer = existing.composer.ifBlank { extracted.composer.orEmpty() },
                            albumArtist = existing.albumArtist.ifBlank { extracted.albumArtist.orEmpty() },
                            grouping = existing.grouping.ifBlank { extracted.grouping.orEmpty() },
                            trackNumberTag = existing.trackNumberTag ?: extracted.trackNumberTag,
                            discNumberTag = existing.discNumberTag ?: extracted.discNumberTag,
                            metadataSource = extracted.metadataSource?.takeIf { it.isNotBlank() } ?: existing.metadataSource,
                            filenameSource = extracted.filenameSource?.takeIf { it.isNotBlank() } ?: fileName
                        )
                        tracksToUpdate.add(refreshed)
                        tracksToInspect.add(refreshed)
                        updated++
                    } else {
                        val inferredMode = inferInitialModeFromPath(filePath, fileName)
                        val newTrack = TrackEntity(
                            mediaStoreId = id,
                            contentUri = contentUri,
                            filePath = filePath,
                            fileName = fileName,
                            folderPath = folderPath,
                            sizeBytes = sizeBytes,
                            dateModifiedSec = dateModified,
                            format = format,
                            mimeType = mimeType,
                            bitrateKbps = extracted.bitrateKbps,
                            sampleRateHz = extracted.sampleRateHz,
                            durationMs = if (extracted.durationMs > 0) extracted.durationMs else durationMs,
                            partialHash = partialHash,
                            audioSignature = extracted.audioSignature,
                            recognitionMode = inferredMode,
                            confidenceScore = if (!extracted.artist.isNullOrBlank() && !extracted.title.isNullOrBlank()) 55 else 20,
                            confidenceStatus = if (!extracted.artist.isNullOrBlank() && !extracted.title.isNullOrBlank()) {
                                ConfidenceStatus.NEEDS_REVIEW
                            } else ConfidenceStatus.UNIDENTIFIED,
                            identificationExplanation = "",
                            title = extracted.title ?: fileName.substringBeforeLast('.'),
                            artist = extracted.artist.orEmpty(),
                            singer = extracted.singer.orEmpty(),
                            album = extracted.album.orEmpty(),
                            year = extracted.year,
                            genre = extracted.genre.orEmpty(),
                            modeValidated = extracted.modeValidated,
                            artworkLocalPath = extracted.artworkLocalPath,
                            syncedLyricsLrc = extracted.sidecarLrc,
                            composer = extracted.composer.orEmpty(),
                            albumArtist = extracted.albumArtist.orEmpty(),
                            grouping = extracted.grouping.orEmpty(),
                            trackNumberTag = extracted.trackNumberTag,
                            discNumberTag = extracted.discNumberTag,
                            metadataSource = extracted.metadataSource.orEmpty(),
                            filenameSource = extracted.filenameSource ?: fileName
                        )
                        tracksToInsert.add(newTrack)
                        added++
                    }
                }
            }
        }

        // 2. Also scan user-selected SAF tree folders (if any)
        rules.filter { it.isSafTree && it.ruleType == FolderRuleType.INCLUDE }.forEach { safRule ->
            runCatching {
                val treeUri = Uri.parse(safRule.pathOrUri)
                val docTree = DocumentFile.fromTreeUri(context, treeUri) ?: return@forEach
                scanDocumentTree(
                    docTree,
                    safRule.displayName,
                    byUri,
                    seenUris,
                    excludedUris,
                    excludedHashes
                ).forEach { track ->
                    tracksToInsert.add(track)
                    added++
                    scanned++
                }
            }
        }

        if (tracksToUpdate.isNotEmpty()) {
            tracksToUpdate.chunked(200).forEach { chunk ->
                dao.updateTracks(chunk)
            }
        }
        if (tracksToInsert.isNotEmpty()) {
            tracksToInsert.chunked(200).forEach { chunk ->
                val ids = dao.insertTracks(chunk)
                chunk.forEachIndexed { idx, track ->
                    tracksToInspect.add(track.copy(id = ids.getOrElse(idx) { track.id }))
                }
            }
        }

        // 3. Mark missing files that disappeared from storage
        val missingIds = existingTracks
            .filter { !it.fileMissing && it.contentUri !in seenUris && it.contentUri.startsWith("content://media") }
            .map { it.id }
        if (missingIds.isNotEmpty()) {
            missingIds.chunked(500).forEach { chunk ->
                dao.markTracksMissing(chunk)
            }
        }

        ScanSummary(
            scannedCount = scanned,
            newlyAddedCount = added,
            updatedCount = updated,
            movedCount = moved,
            missingCount = missingIds.size,
            discoveredTracks = tracksToInspect
        )
    }

    private suspend fun scanDocumentTree(
        root: DocumentFile,
        folderLabel: String,
        byUri: Map<String, TrackEntity>,
        seenUris: MutableSet<String>,
        excludedUris: Set<String>,
        excludedHashes: Set<String>
    ): List<TrackEntity> {
        val discovered = mutableListOf<TrackEntity>()
        val audioExts = SUPPORTED_AUDIO_EXTENSIONS
        val stack = ArrayDeque<DocumentFile>()
        stack.add(root)
        while (stack.isNotEmpty()) {
            val current = stack.removeFirst()
            for (child in current.listFiles()) {
                if (child.isDirectory) {
                    stack.add(child)
                } else if (child.isFile) {
                    val name = child.name ?: continue
                    val ext = name.substringAfterLast('.', "").lowercase()
                    if (ext !in audioExts) continue
                    val uriStr = child.uri.toString()
                    if (uriStr in excludedUris || byUri[uriStr]?.isHiddenFromLibrary == true) continue
                    seenUris.add(uriStr)
                    if (byUri.containsKey(uriStr)) continue
                    val size = child.length()
                    val format = ext.uppercase()
                    val hash = computePartialHash(child.uri, size)
                    if (hash.isNotEmpty() && hash in excludedHashes) continue
                    val extracted = metadataEngine.extractMetadata(child.uri, uriStr, name, format)
                    discovered.add(
                        TrackEntity(
                            contentUri = uriStr,
                            filePath = uriStr,
                            fileName = name,
                            folderPath = folderLabel,
                            sizeBytes = size,
                            dateModifiedSec = child.lastModified() / 1000L,
                            format = format,
                            mimeType = child.type ?: "audio/*",
                            bitrateKbps = extracted.bitrateKbps,
                            sampleRateHz = extracted.sampleRateHz,
                            durationMs = extracted.durationMs,
                            partialHash = hash,
                            audioSignature = extracted.audioSignature,
                            recognitionMode = inferInitialModeFromPath(folderLabel, name),
                            confidenceScore = if (!extracted.artist.isNullOrBlank()) 55 else 25,
                            confidenceStatus = if (!extracted.artist.isNullOrBlank()) ConfidenceStatus.NEEDS_REVIEW else ConfidenceStatus.UNIDENTIFIED,
                            title = extracted.title ?: name.substringBeforeLast('.'),
                            artist = extracted.artist.orEmpty(),
                            singer = extracted.singer.orEmpty(),
                            album = extracted.album.orEmpty(),
                            year = extracted.year,
                            modeValidated = extracted.modeValidated,
                            artworkLocalPath = extracted.artworkLocalPath,
                            syncedLyricsLrc = extracted.sidecarLrc,
                            composer = extracted.composer.orEmpty(),
                            albumArtist = extracted.albumArtist.orEmpty(),
                            grouping = extracted.grouping.orEmpty(),
                            trackNumberTag = extracted.trackNumberTag,
                            discNumberTag = extracted.discNumberTag,
                            metadataSource = extracted.metadataSource.orEmpty(),
                            filenameSource = extracted.filenameSource ?: name
                        )
                    )
                }
            }
        }
        return discovered
    }

    fun computePartialHash(uri: Uri, sizeBytes: Long): String {
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                computePartialHashFromStream(stream, sizeBytes)
            } ?: ""
        }.getOrDefault("")
    }

    private fun computePartialHashFromStream(stream: InputStream, sizeBytes: Long): String {
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(sizeBytes.toString().toByteArray())
        val chunk = ByteArray(32 * 1024)
        val firstRead = stream.read(chunk)
        if (firstRead > 0) digest.update(chunk, 0, firstRead)
        if (sizeBytes > 64 * 1024) {
            val toSkip = sizeBytes - 64 * 1024
            var skipped = 0L
            while (skipped < toSkip) {
                val s = stream.skip(toSkip - skipped)
                if (s <= 0) break
                skipped += s
            }
            val tailRead = stream.read(chunk)
            if (tailRead > 0) digest.update(chunk, 0, tailRead)
        }
        return digest.digest().take(12).joinToString("") { "%02x".format(it) }
    }

    private fun inferFormat(fileName: String, mimeType: String): String {
        val ext = fileName.substringAfterLast('.', "").uppercase()
        if (ext.isNotBlank() && ext.length <= 5) return ext
        return when {
            mimeType.contains("matroska", true) -> "MKA"
            mimeType.contains("amr", true) -> "AMR"
            mimeType.contains("aiff", true) -> "AIFF"
            mimeType.contains("ac3", true) -> "AC3"
            mimeType.contains("aac", true) -> "AAC"
            mimeType.contains("3gpp", true) -> "3GP"
            mimeType.contains("flac", true) -> "FLAC"
            mimeType.contains("mp4", true) || mimeType.contains("m4a", true) -> "M4A"
            mimeType.contains("ogg", true) -> "OGG"
            mimeType.contains("opus", true) -> "OPUS"
            mimeType.contains("wav", true) -> "WAV"
            else -> "MP3"
        }
    }

    private fun inferInitialModeFromPath(path: String, fileName: String): RecognitionMode {
        val combined = "$path $fileName".lowercase()
        return when {
            Regex("\\b(op\\s*\\d*|ed\\s*\\d*|opening|ending|animes?|animethemes)\\b").containsMatchIn(combined) ->
                RecognitionMode.ANIME
            Regex("\\b(ost|soundtrack|score|bande originale|bgm)\\b").containsMatchIn(combined) ->
                RecognitionMode.OST
            else -> RecognitionMode.CLASSIC_MUSIC
        }
    }
}

/**
 * Extensions audio lues par le lecteur (ExoPlayer / MediaCodec) et donc acceptées au scan d'un dossier.
 * Les formats propriétaires chiffrés (.kgm/.kgg/.ncm/.qmc) ne sont volontairement pas listés :
 * ils ne sont pas lisibles sans conversion préalable.
 */
val SUPPORTED_AUDIO_EXTENSIONS: Set<String> = setOf(
    "mp3", "flac", "m4a", "m4b", "aac", "ogg", "oga", "opus", "wav", "alac",
    "mka", "amr", "awb", "3ga", "mp2", "aif", "aiff", "aifc", "ac3", "eac3", "wave", "weba"
)

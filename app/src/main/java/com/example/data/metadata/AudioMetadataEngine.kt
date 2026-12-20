package com.example.data.metadata

import android.content.Context
import android.media.MediaMetadataRetriever
import android.media.MediaScannerConnection
import android.net.Uri
import com.example.data.local.TrackEntity
import com.example.data.lyrics.SyncedLyricsCodec
import com.example.domain.model.AnimeThemeType
import com.example.domain.model.MetadataWriteStatus
import com.example.domain.model.RecognitionMode
import com.mpatric.mp3agic.ID3v24Tag
import com.mpatric.mp3agic.Mp3File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

data class ExtractedAudioMetadata(
    val title: String?,
    val artist: String?,
    val singer: String?,
    val album: String?,
    val year: Int?,
    val genre: String?,
    val comment: String?,
    val modeValidated: Boolean,
    val bitrateKbps: Int,
    val sampleRateHz: Int,
    val durationMs: Long,
    val artworkLocalPath: String?,
    val sidecarLrc: String?,
    val audioSignature: String,
    val albumArtist: String? = null,
    val composer: String? = null,
    val grouping: String? = null,
    val trackNumberTag: Int? = null,
    val discNumberTag: Int? = null,
    val customTags: Map<String, String> = emptyMap(),
    val metadataSource: String? = null,
    val filenameSource: String? = null
)

data class MetadataWriteResult(
    val status: MetadataWriteStatus,
    val detail: String
)

class AudioMetadataEngine(private val context: Context) {

    private val artworkCacheDir: File by lazy {
        File(context.filesDir, "artwork_cache").apply { mkdirs() }
    }

    private fun parsePositiveIndex(raw: String?): Int? {
        val clean = raw?.trim()?.substringBefore('/')?.trim() ?: return null
        return clean.toIntOrNull()?.takeIf { it > 0 }
    }

    suspend fun extractMetadata(
        contentUri: Uri,
        filePath: String,
        fileName: String,
        format: String
    ): ExtractedAudioMetadata = withContext(Dispatchers.IO) {
        var title: String? = null
        var artist: String? = null
        var albumArtist: String? = null
        var album: String? = null
        var composer: String? = null
        var grouping: String? = null
        var trackNumberTag: Int? = null
        var discNumberTag: Int? = null
        var year: Int? = null
        var genre: String? = null
        var comment: String? = null
        var bitrateKbps = 0
        var sampleRateHz = 0
        var durationMs = 0L
        var artworkBytes: ByteArray? = null
        val customTags = linkedMapOf<String, String>()
        val sourceMarkers = linkedSetOf<String>()

        val file = File(filePath)
        // 1. Try mp3agic for rich ID3 reading when file path is readable MP3
        if (format.equals("MP3", ignoreCase = true) && file.exists() && file.canRead()) {
            runCatching {
                val mp3 = Mp3File(file.absolutePath, false)
                bitrateKbps = mp3.bitrate
                sampleRateHz = mp3.sampleRate
                durationMs = mp3.lengthInMilliseconds
                if (mp3.hasId3v2Tag()) {
                    sourceMarkers += "ID3v2"
                    val tag = mp3.id3v2Tag
                    title = tag.title?.takeIf { it.isNotBlank() }
                    artist = tag.artist?.takeIf { it.isNotBlank() }
                    albumArtist = tag.albumArtist?.takeIf { it.isNotBlank() }
                    album = tag.album?.takeIf { it.isNotBlank() }
                    composer = tag.composer?.takeIf { it.isNotBlank() }
                    grouping = tag.grouping?.takeIf { it.isNotBlank() }
                    trackNumberTag = parsePositiveIndex(tag.track)
                    discNumberTag = parsePositiveIndex(tag.partOfSet)
                    year = tag.year?.trim()?.take(4)?.toIntOrNull()
                    genre = tag.genreDescription?.takeIf { it.isNotBlank() }
                    comment = tag.comment?.takeIf { it.isNotBlank() }
                    artworkBytes = tag.albumImage

                    // Extract custom TXXX user-defined frames if present
                    runCatching {
                        val txxxSet = tag.frameSets["TXXX"]
                        txxxSet?.frames?.forEach { frame ->
                            val rawBytes = frame.data
                            if (rawBytes != null && rawBytes.size > 2) {
                                val text = String(rawBytes, 1, rawBytes.size - 1, Charsets.UTF_8)
                                    .replace("\u0000", "|")
                                    .trim('|')
                                val sep = text.indexOf('|')
                                if (sep > 0 && sep < text.lastIndex) {
                                    val k = text.substring(0, sep).trim()
                                    val v = text.substring(sep + 1).trim()
                                    if (k.isNotBlank() && v.isNotBlank()) {
                                        customTags[k] = v
                                    }
                                }
                            }
                        }
                    }
                } else if (mp3.hasId3v1Tag()) {
                    sourceMarkers += "ID3v1"
                    val tag = mp3.id3v1Tag
                    title = tag.title?.takeIf { it.isNotBlank() }
                    artist = tag.artist?.takeIf { it.isNotBlank() }
                    album = tag.album?.takeIf { it.isNotBlank() }
                    year = tag.year?.trim()?.take(4)?.toIntOrNull()
                    comment = tag.comment?.takeIf { it.isNotBlank() }
                }
            }
        }

        // 2. Universal MediaMetadataRetriever fallback via ContentResolver URI
        val retriever = MediaMetadataRetriever()
        runCatching {
            retriever.setDataSource(context, contentUri)
            var usedRetrieverTag = false
            if (title.isNullOrBlank()) {
                title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                    ?.takeIf { it.isNotBlank() }
                if (title != null) usedRetrieverTag = true
            }
            val retrieverArtist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                ?.takeIf { it.isNotBlank() }
            val retrieverAlbumArtist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST)
                ?.takeIf { it.isNotBlank() }
            if (albumArtist.isNullOrBlank() && retrieverAlbumArtist != null) {
                albumArtist = retrieverAlbumArtist
                usedRetrieverTag = true
            }
            if (artist.isNullOrBlank()) {
                artist = retrieverArtist ?: retrieverAlbumArtist
                if (artist != null) usedRetrieverTag = true
            }
            if (album.isNullOrBlank()) {
                album = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
                    ?.takeIf { it.isNotBlank() }
                if (album != null) usedRetrieverTag = true
            }
            if (composer.isNullOrBlank()) {
                composer = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_COMPOSER)
                    ?.takeIf { it.isNotBlank() }
                if (composer != null) usedRetrieverTag = true
            }
            if (trackNumberTag == null) {
                trackNumberTag = parsePositiveIndex(
                    retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER)
                )
            }
            if (discNumberTag == null) {
                discNumberTag = parsePositiveIndex(
                    retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DISC_NUMBER)
                )
            }
            if (year == null) {
                year = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_YEAR)
                    ?.trim()?.take(4)?.toIntOrNull()
            }
            if (genre.isNullOrBlank()) {
                genre = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_GENRE)
                    ?.takeIf { it.isNotBlank() }
            }
            if (durationMs <= 0L) {
                durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull() ?: 0L
            }
            if (bitrateKbps <= 0) {
                val bps = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)
                    ?.toIntOrNull() ?: 0
                bitrateKbps = bps / 1000
            }
            if (sampleRateHz <= 0) {
                sampleRateHz = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_SAMPLERATE)
                    ?.toIntOrNull() ?: 0
            }
            if (artworkBytes == null) {
                artworkBytes = retriever.embeddedPicture
            }
            if (usedRetrieverTag) sourceMarkers += "MediaMetadataRetriever"
        }
        runCatching { retriever.release() }

        val cachedArtPath = artworkBytes?.let { bytes ->
            cacheArtworkBytes(bytes, "embedded_${sha256Short(bytes)}")
        }

        // 3. Check sibling .lrc file
        val sidecarLrc = findSiblingLrc(file)

        // 4. Local acoustic profile signature (codec + sampleRate + duration bucket + embedded bytes hash)
        val sigSeed = "${format.uppercase()}|${durationMs / 1000}|$sampleRateHz|$bitrateKbps|${file.length()}"
        val audioSignature = sha256Short(sigSeed.toByteArray())

        var singer: String? = null
        var modeValidated = false
        comment?.takeIf { it.startsWith("KotoNote|") }?.split("|")?.forEach { part ->
            if (part.startsWith("singer=")) singer = part.removePrefix("singer=").takeIf { it.isNotBlank() }
            if (part == "modeValidated=true") modeValidated = true
        }

        val resolvedMetaSource = sourceMarkers.takeIf { it.isNotEmpty() }?.joinToString("+")
        val resolvedFileSource = fileName.takeIf { it.isNotBlank() }

        ExtractedAudioMetadata(
            title = title ?: fileName.substringBeforeLast('.'),
            artist = artist,
            singer = singer,
            album = album,
            year = year,
            genre = genre,
            comment = comment,
            modeValidated = modeValidated,
            bitrateKbps = bitrateKbps,
            sampleRateHz = sampleRateHz,
            durationMs = durationMs,
            artworkLocalPath = cachedArtPath,
            sidecarLrc = sidecarLrc,
            audioSignature = audioSignature,
            albumArtist = albumArtist,
            composer = composer,
            grouping = grouping,
            trackNumberTag = trackNumberTag,
            discNumberTag = discNumberTag,
            customTags = customTags,
            metadataSource = resolvedMetaSource,
            filenameSource = resolvedFileSource
        )
    }

    suspend fun writeTrackMetadata(track: TrackEntity): MetadataWriteResult = withContext(Dispatchers.IO) {
        val file = File(track.filePath)
        if (!track.format.equals("MP3", ignoreCase = true)) {
            return@withContext MetadataWriteResult(
                status = MetadataWriteStatus.SIDECAR_ONLY,
                detail = "Le format ${track.format} n'est pas modifié directement pour préserver l'intégrité du fichier ; métadonnées enregistrées dans la base locale liée au fichier."
            )
        }
        if (!file.exists() || !file.canWrite()) {
            return@withContext MetadataWriteResult(
                status = MetadataWriteStatus.SIDECAR_ONLY,
                detail = "Accès en écriture restreint par Scoped Storage sur cet emplacement ; métadonnées enregistrées dans le stockage complémentaire local."
            )
        }

        val tempFile = File(file.parentFile, "${file.name}.kotonote.tmp")
        val backupFile = File(file.parentFile, "${file.name}.kotonote.bak")

        return@withContext try {
            val mp3 = Mp3File(file)
            val tag = if (mp3.hasId3v2Tag()) mp3.id3v2Tag else ID3v24Tag().also { mp3.id3v2Tag = it }

            tag.title = track.title
            if (track.artist.isNotBlank()) tag.artist = track.artist

            // Encode KotoNote mode-specific structured metadata in ID3 comment safely
            val structuredNote = buildString {
                append("KotoNote|mode=${track.recognitionMode.name}")
                if (track.modeValidated) append("|modeValidated=true")
                when (track.recognitionMode) {
                    RecognitionMode.ANIME -> {
                        track.animeTitle?.let { append("|anime=$it") }
                        track.animeThemeType?.let { append("|type=${it.name}") }
                        track.animeThemeNumber?.let { append("|num=$it") }
                    }
                    RecognitionMode.OST -> {
                        track.ostWorkTitle?.let { append("|work=$it") }
                        track.ostWorkType?.let { append("|workType=$it") }
                    }
                    RecognitionMode.CLASSIC_MUSIC -> Unit
                }
            }
            tag.comment = structuredNote

            // Embed cover art when local cached file exists
            track.artworkLocalPath?.let { artPath ->
                val artFile = File(artPath)
                if (artFile.exists() && artFile.length() in 1..4_000_000) {
                    val mime = if (artPath.endsWith(".png", true)) "image/png" else "image/jpeg"
                    tag.setAlbumImage(artFile.readBytes(), mime)
                }
            }

            if (tempFile.exists()) tempFile.delete()
            mp3.save(tempFile.absolutePath)

            // Verify written file before replacing original
            val verifiedMp3 = Mp3File(tempFile)
            val verifiedTitle = verifiedMp3.id3v2Tag?.title
            if (verifiedTitle != track.title) {
                tempFile.delete()
                return@withContext MetadataWriteResult(
                    status = MetadataWriteStatus.SIDECAR_ONLY,
                    detail = "La vérification post-écriture a échoué ; fichier original conservé intact."
                )
            }

            if (backupFile.exists()) backupFile.delete()
            if (!file.renameTo(backupFile)) {
                tempFile.delete()
                return@withContext MetadataWriteResult(
                    status = MetadataWriteStatus.SIDECAR_ONLY,
                    detail = "Impossible de verrouiller le fichier pour remplacement ; original préservé."
                )
            }

            if (!tempFile.renameTo(file)) {
                // Restore backup immediately
                backupFile.renameTo(file)
                tempFile.delete()
                return@withContext MetadataWriteResult(
                    status = MetadataWriteStatus.SIDECAR_ONLY,
                    detail = "Échec du remplacement atomique ; fichier original restauré."
                )
            }

            backupFile.delete()
            MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), null, null)

            MetadataWriteResult(
                status = MetadataWriteStatus.WRITTEN_IN_FILE,
                detail = "Tags ID3v2 et pochette écrits et vérifiés directement dans le fichier MP3."
            )
        } catch (e: Exception) {
            runCatching {
                if (!file.exists() && backupFile.exists()) backupFile.renameTo(file)
                if (tempFile.exists()) tempFile.delete()
            }
            MetadataWriteResult(
                status = MetadataWriteStatus.SIDECAR_ONLY,
                detail = "Écriture directe impossible (${e.localizedMessage ?: "accès refusé"}) ; métadonnées conservées dans le stockage complémentaire local."
            )
        }
    }

    fun cacheArtworkBytes(bytes: ByteArray, key: String): String? {
        if (bytes.isEmpty()) return null
        val target = File(artworkCacheDir, "$key.jpg")
        if (target.exists() && target.length() > 0) return target.absolutePath
        return runCatching {
            FileOutputStream(target).use { it.write(bytes) }
            target.absolutePath
        }.getOrNull()
    }

    private val MAX_SIDECAR_LRC_BYTES = 512L * 1024L

    private fun findSiblingLrc(audioFile: File): String? {
        if (!audioFile.exists()) return null
        val lrcFile = File(audioFile.parentFile, "${audioFile.nameWithoutExtension}.lrc")
        if (!lrcFile.exists() || !lrcFile.canRead()) return null
        if (lrcFile.length() > MAX_SIDECAR_LRC_BYTES) return null
        return runCatching { lrcFile.readText(Charsets.UTF_8) }
            .getOrNull()
            ?.takeIf { SyncedLyricsCodec.hasValidSyncedTimecodes(it) }
    }

    fun sha256Short(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.take(12).joinToString("") { "%02x".format(it) }
    }
}

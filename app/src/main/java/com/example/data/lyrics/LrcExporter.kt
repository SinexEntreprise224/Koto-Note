package com.example.data.lyrics

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import com.example.data.local.TrackEntity
import com.example.domain.model.LyricsFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object LrcExporter {

    fun hasExportableLyrics(track: TrackEntity): Boolean =
        !track.syncedLyricsLrc.isNullOrBlank() &&
            SyncedLyricsCodec.hasValidSyncedTimecodes(track.syncedLyricsLrc)

    fun suggestedFileName(track: TrackEntity, format: LyricsFormat = LyricsFormat.LRC): String {
        val rawBase = track.fileName.substringBeforeLast('.').ifBlank { track.title }.trim()
        val safe = rawBase
            .replace(Regex("[\\\\/:*?\"<>|]"), "_")
            .replace(Regex("\\s+"), " ")
            .trim()
            .ifBlank { "paroles_${track.id}" }
        return "$safe.${format.extension}"
    }

    fun suggestedLrcFileName(track: TrackEntity): String = suggestedFileName(track, LyricsFormat.LRC)

    fun buildDocument(track: TrackEntity, format: LyricsFormat = LyricsFormat.LRC): String? {
        val synced = track.syncedLyricsLrc?.trim() ?: return null
        val lines = SyncedLyricsCodec.parse(synced)
        if (lines.isEmpty()) return null
        return SyncedLyricsCodec.export(lines, track, format)
    }

    fun buildLrcDocument(track: TrackEntity): String? = buildDocument(track, LyricsFormat.LRC)

    suspend fun exportToUri(
        context: Context,
        destinationUri: Uri,
        track: TrackEntity,
        format: LyricsFormat = LyricsFormat.LRC
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val content = buildDocument(track, format)
                ?: error("Aucune parole synchronisée à exporter pour ce morceau")
            context.contentResolver.openOutputStream(destinationUri, "wt")?.use { out ->
                out.write(content.toByteArray(Charsets.UTF_8))
            } ?: error("Impossible d'ouvrir la destination sélectionnée")
            suggestedFileName(track, format)
        }
    }

    suspend fun importFromUri(context: Context, sourceUri: Uri): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val bytes = context.contentResolver.openInputStream(sourceUri)?.use { input ->
                    val maxBytes = 1024 * 1024 // 1 MB limit for text lyrics files
                    val read = input.readBytes()
                    if (read.size > maxBytes) {
                        error("Le fichier de paroles sélectionné est trop volumineux.")
                    }
                    read
                } ?: error("Impossible de lire le fichier sélectionné.")
                val text = bytes.toString(Charsets.UTF_8)
                SyncedLyricsCodec.importAndNormalizeToLrc(text).getOrThrow()
            }
        }

    /**
     * Attempts direct sidecar export next to an audio track inside a user-authorized SAF tree
     * without requesting extra storage permissions.
     */
    suspend fun tryExportSidecarInSafTree(
        context: Context,
        track: TrackEntity,
        safTreeUris: List<String>
    ): String? = withContext(Dispatchers.IO) {
        val content = buildLrcDocument(track) ?: return@withContext null
        val lrcName = suggestedLrcFileName(track)
        val audioFileName = track.fileName

        for (treeUriStr in safTreeUris) {
            val treeUri = runCatching { Uri.parse(treeUriStr) }.getOrNull() ?: continue
            val rootDir = DocumentFile.fromTreeUri(context, treeUri) ?: continue
            val targetParent = findAudioParentDir(rootDir, audioFileName, track.contentUri) ?: continue
            val existing = targetParent.findFile(lrcName)
            val lrcDoc = existing ?: targetParent.createFile("application/octet-stream", lrcName) ?: continue
            val ok = runCatching {
                context.contentResolver.openOutputStream(lrcDoc.uri, "wt")?.use { out ->
                    out.write(content.toByteArray(Charsets.UTF_8))
                }
                true
            }.getOrDefault(false)
            if (ok) return@withContext lrcName
        }
        null
    }

    private fun findAudioParentDir(
        dir: DocumentFile,
        audioFileName: String,
        trackContentUri: String,
        depth: Int = 0
    ): DocumentFile? {
        if (depth > 4 || !dir.isDirectory) return null
        val children = runCatching { dir.listFiles() }.getOrNull() ?: return null
        if (children.any { it.isFile && (it.uri.toString() == trackContentUri || it.name.equals(audioFileName, ignoreCase = true)) }) {
            return dir
        }
        for (child in children) {
            if (child.isDirectory) {
                val found = findAudioParentDir(child, audioFileName, trackContentUri, depth + 1)
                if (found != null) return found
            }
        }
        return null
    }
}

package com.example.data.library

import android.app.PendingIntent
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.documentfile.provider.DocumentFile
import com.example.data.local.ExcludedTrackEntity
import com.example.data.local.KotoNoteDao
import com.example.data.local.TrackEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

sealed class FileDeleteOutcome {
    data object Deleted : FileDeleteOutcome()
    data class NeedsSystemConsent(val pendingIntent: PendingIntent) : FileDeleteOutcome()
    data class Failed(val reason: String) : FileDeleteOutcome()
}

class AudioFileStorageManager(
    private val context: Context,
    private val dao: KotoNoteDao
) {
    /**
     * Removes a track from KotoNote's library ONLY and records it in excluded_tracks
     * so future library scans never re-include it. Never touches the original audio file.
     */
    suspend fun removeFromLibraryOnly(trackId: Long) = withContext(Dispatchers.IO) {
        val track = dao.getTrackById(trackId)
        if (track != null) {
            dao.upsertExcludedTrack(
                ExcludedTrackEntity(
                    contentUri = track.contentUri,
                    filePath = track.filePath,
                    partialHash = track.partialHash,
                    title = track.title,
                    artist = track.artist,
                    excludedAt = System.currentTimeMillis()
                )
            )
        }
        dao.hideTrackFromLibrary(trackId)
    }

    suspend fun restoreExcludedTrack(excluded: ExcludedTrackEntity) = withContext(Dispatchers.IO) {
        dao.deleteExcludedTrackById(excluded.id)
        dao.getTrackByUri(excluded.contentUri)?.let { existing ->
            dao.restoreTrackToLibrary(existing.id)
        }
    }

    /**
     * Permanently deletes the original audio file from device storage (no recycle bin).
     * Must only be called after explicit user confirmation.
     */
    suspend fun deletePermanentlyFromStorage(tracks: List<TrackEntity>): FileDeleteOutcome =
        withContext(Dispatchers.IO) {
            if (tracks.isEmpty()) return@withContext FileDeleteOutcome.Deleted

            val mediaUris = tracks
                .mapNotNull { runCatching { Uri.parse(it.contentUri) }.getOrNull() }
                .filter { it.scheme == "content" && it.authority == MediaStore.AUTHORITY }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && mediaUris.isNotEmpty()) {
                // Attempt direct delete first; on Android 11+ MediaStore.createDeleteRequest grants atomic system deletion
                val pending = MediaStore.createDeleteRequest(context.contentResolver, mediaUris)
                return@withContext FileDeleteOutcome.NeedsSystemConsent(pending)
            }

            var deletedAll = true
            var lastError = ""
            for (track in tracks) {
                val uri = Uri.parse(track.contentUri)
                val ok = when {
                    track.filePath.startsWith("/") && File(track.filePath).exists() -> {
                        File(track.filePath).delete() ||
                            context.contentResolver.delete(uri, null, null) > 0
                    }
                    uri.scheme == "content" -> {
                        DocumentFile.fromSingleUri(context, uri)?.delete() == true ||
                            runCatching { context.contentResolver.delete(uri, null, null) > 0 }
                                .getOrDefault(false)
                    }
                    else -> false
                }
                if (ok) {
                    dao.deleteTrackRecord(track.id)
                } else {
                    deletedAll = false
                    lastError = "Impossible de supprimer ${track.fileName}"
                }
            }

            if (deletedAll) FileDeleteOutcome.Deleted
            else FileDeleteOutcome.Failed(lastError.ifBlank { "Suppression refusée par le système" })
        }

    suspend fun finalizeDeletedRecords(tracks: List<TrackEntity>) = withContext(Dispatchers.IO) {
        tracks.forEach { dao.deleteTrackRecord(it.id) }
    }
}

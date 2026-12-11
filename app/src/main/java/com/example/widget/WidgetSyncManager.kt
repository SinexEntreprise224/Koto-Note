package com.example.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.glance.appwidget.updateAll
import com.example.KotoNoteApp
import com.example.data.local.TrackEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File

private val Context.widgetPlayerDataStore: DataStore<Preferences> by preferencesDataStore(name = "widget_player_state")

data class WidgetPlayerState(
    val trackId: Long = 0L,
    val title: String = "",
    val artist: String = "",
    val workTitle: String = "",
    val isPlaying: Boolean = false,
    val isFavorite: Boolean = false,
    val artworkLocalPath: String? = null,
    val updatedAtMs: Long = 0L
)

object WidgetBitmapDecoder {
    fun decodeBoundedRgb565(localPath: String?, maxDimensionPx: Int = 192): Bitmap? {
        if (localPath.isNullOrBlank()) return null
        val file = File(localPath)
        if (!file.exists() || !file.isFile) return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sampleSize = 1
            while ((bounds.outWidth / sampleSize) > maxDimensionPx * 2 ||
                (bounds.outHeight / sampleSize) > maxDimensionPx * 2
            ) {
                sampleSize *= 2
            }

            val opts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            val decoded = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return null
            if (decoded.width <= maxDimensionPx && decoded.height <= maxDimensionPx) {
                decoded
            } else {
                val scale = minOf(
                    maxDimensionPx.toFloat() / decoded.width.toFloat(),
                    maxDimensionPx.toFloat() / decoded.height.toFloat()
                )
                val targetW = (decoded.width * scale).toInt().coerceAtLeast(1)
                val targetH = (decoded.height * scale).toInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(decoded, targetW, targetH, true).also {
                    if (it !== decoded) decoded.recycle()
                }
            }
        }.getOrNull()
    }
}

object WidgetSyncManager {

    private val KEY_TRACK_ID = longPreferencesKey("widget_track_id")
    private val KEY_TITLE = stringPreferencesKey("widget_title")
    private val KEY_ARTIST = stringPreferencesKey("widget_artist")
    private val KEY_WORK_TITLE = stringPreferencesKey("widget_work_title")
    private val KEY_IS_PLAYING = booleanPreferencesKey("widget_is_playing")
    private val KEY_IS_FAVORITE = booleanPreferencesKey("widget_is_favorite")
    private val KEY_ARTWORK_PATH = stringPreferencesKey("widget_artwork_path")
    private val KEY_UPDATED_AT = longPreferencesKey("widget_updated_at")

    suspend fun readState(context: Context): WidgetPlayerState {
        val prefs = context.widgetPlayerDataStore.data.first()
        return WidgetPlayerState(
            trackId = prefs[KEY_TRACK_ID] ?: 0L,
            title = prefs[KEY_TITLE] ?: "",
            artist = prefs[KEY_ARTIST] ?: "",
            workTitle = prefs[KEY_WORK_TITLE] ?: "",
            isPlaying = prefs[KEY_IS_PLAYING] ?: false,
            isFavorite = prefs[KEY_IS_FAVORITE] ?: false,
            artworkLocalPath = prefs[KEY_ARTWORK_PATH]?.takeIf { it.isNotBlank() },
            updatedAtMs = prefs[KEY_UPDATED_AT] ?: 0L
        )
    }

    suspend fun syncWidgetState(
        context: Context,
        track: TrackEntity?,
        isPlaying: Boolean,
        isFavorite: Boolean
    ) {
        withContext(Dispatchers.IO) {
            val workTitle = track?.animeTitle?.takeIf { it.isNotBlank() }
                ?: track?.ostWorkTitle?.takeIf { it.isNotBlank() }
                ?: ""
            context.widgetPlayerDataStore.edit { prefs ->
                prefs[KEY_TRACK_ID] = track?.id ?: 0L
                prefs[KEY_TITLE] = track?.title ?: ""
                prefs[KEY_ARTIST] = track?.artist ?: ""
                prefs[KEY_WORK_TITLE] = workTitle
                prefs[KEY_IS_PLAYING] = isPlaying
                prefs[KEY_IS_FAVORITE] = isFavorite
                prefs[KEY_ARTWORK_PATH] = track?.artworkLocalPath ?: ""
                prefs[KEY_UPDATED_AT] = System.currentTimeMillis()
            }
            runCatching {
                KotoNotePlayerWidget().updateAll(context)
            }
        }
    }

    suspend fun syncFromApp(context: Context) {
        val app = context.applicationContext as? KotoNoteApp ?: return
        val snapshot = app.playerController.uiState.value
        val activeTrack = snapshot.currentTrack
        val favIds = runCatching { app.repository.observeFavoriteTrackIds().first() }.getOrDefault(emptySet())
        if (activeTrack != null) {
            syncWidgetState(
                context = context,
                track = activeTrack,
                isPlaying = snapshot.isPlaying,
                isFavorite = activeTrack.id in favIds
            )
        } else {
            val previous = readState(context)
            val fallbackTrack = if (previous.trackId > 0L) {
                runCatching {
                    app.database.dao().getAllActiveTracksOnce().firstOrNull { it.id == previous.trackId }
                }.getOrNull()
            } else {
                null
            }
            if (fallbackTrack != null) {
                syncWidgetState(
                    context = context,
                    track = fallbackTrack,
                    isPlaying = false,
                    isFavorite = fallbackTrack.id in favIds
                )
            } else {
                runCatching { KotoNotePlayerWidget().updateAll(context) }
            }
        }
    }
}

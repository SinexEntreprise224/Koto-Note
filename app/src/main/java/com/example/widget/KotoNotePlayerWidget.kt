package com.example.widget

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import androidx.media3.common.Player
import com.example.KotoNoteApp
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

class KotoNotePlayerWidget : GlanceAppWidget() {

    companion object {
        val COMPACT_SIZE = DpSize(240.dp, 64.dp)
        val EXPANDED_SIZE = DpSize(260.dp, 128.dp)

        const val EXTRA_OPEN_PLAYER = "com.example.kotonote.EXTRA_OPEN_PLAYER"
        const val EXTRA_WIDGET_ACTION = "com.example.kotonote.EXTRA_WIDGET_ACTION"
        const val ACTION_PLAY_PAUSE = "play_pause"
        const val ACTION_NEXT = "next"
        const val ACTION_PREV = "prev"
        const val ACTION_SHUFFLE = "shuffle"
        const val ACTION_REPEAT = "repeat"
        const val ACTION_SEEK_BACK_10 = "seek_back_10"
        const val ACTION_SEEK_FORWARD_10 = "seek_forward_10"
    }

    override val sizeMode: SizeMode = SizeMode.Responsive(setOf(COMPACT_SIZE, EXPANDED_SIZE))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val state = WidgetSyncManager.readState(context)
        val coverBitmap = withContext(Dispatchers.IO) {
            WidgetBitmapDecoder.decodeBoundedRgb565(state.artworkLocalPath, maxDimensionPx = 192)
        }

        provideContent {
            GlanceTheme {
                KotoNoteWidgetContent(
                    context = context,
                    state = state,
                    coverBitmap = coverBitmap
                )
            }
        }
    }
}

@Composable
private fun KotoNoteWidgetContent(
    context: Context,
    state: WidgetPlayerState,
    coverBitmap: Bitmap?
) {
    val size = LocalSize.current
    val isExpanded = size.height >= 104.dp

    val openPlayerIntent = Intent(context, MainActivity::class.java).apply {
        putExtra(KotoNotePlayerWidget.EXTRA_OPEN_PLAYER, true)
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or
            Intent.FLAG_ACTIVITY_SINGLE_TOP or
            Intent.FLAG_ACTIVITY_CLEAR_TOP
    }

    val titleText = state.title.ifBlank { "Anime Music" }
    val subtitleText = buildString {
        val artist = state.artist.ifBlank { "Bibliothèque locale" }
        append(artist)
        if (state.workTitle.isNotBlank()) {
            append(" • ")
            append(state.workTitle)
        }
    }
    val progressFraction = if (state.durationMs > 0L) {
        (state.positionMs.toFloat() / state.durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    val shuffleIconRes = if (state.shuffleEnabled) {
        R.drawable.ic_widget_shuffle_on
    } else {
        R.drawable.ic_widget_shuffle_off
    }
    val shuffleDesc = if (state.shuffleEnabled) {
        "Lecture aléatoire activée"
    } else {
        "Lecture dans l'ordre"
    }

    val (repeatIconRes, repeatDesc) = when (state.repeatMode) {
        Player.REPEAT_MODE_ONE -> R.drawable.ic_widget_repeat_one to "Répéter une chanson"
        Player.REPEAT_MODE_ALL -> R.drawable.ic_widget_repeat_all to "Répéter tout"
        else -> R.drawable.ic_widget_repeat_off to "Lecture continue"
    }

    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(ImageProvider(R.drawable.widget_bg_fallback))
            .cornerRadius(R.dimen.widget_bg_radius)
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        if (isExpanded) {
            Column(
                modifier = GlanceModifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .clickable(actionStartActivity(openPlayerIntent)),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    WidgetCover(coverBitmap = coverBitmap, sizeDp = 46)
                    Spacer(GlanceModifier.width(10.dp))
                    Column(modifier = GlanceModifier.defaultWeight()) {
                        Text(
                            text = titleText,
                            maxLines = 1,
                            style = TextStyle(
                                color = ColorProvider(Color(0xFFECEDEF)),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        )
                        Spacer(GlanceModifier.height(2.dp))
                        Text(
                            text = subtitleText,
                            maxLines = 1,
                            style = TextStyle(
                                color = ColorProvider(Color(0xFF8B8F98)),
                                fontSize = 11.sp
                            )
                        )
                    }
                    WidgetIconButton(
                        iconRes = if (state.isFavorite) R.drawable.ic_widget_fav_filled else R.drawable.ic_widget_fav_border,
                        contentDescription = if (state.isFavorite) "Retirer des favoris" else "Ajouter aux favoris",
                        onClick = actionRunCallback<WidgetFavoriteAction>()
                    )
                }

                Spacer(GlanceModifier.height(6.dp))

                // Visible playback progress bar with timestamps
                LinearProgressIndicator(
                    progress = progressFraction,
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .height(3.dp),
                    color = ColorProvider(Color(0xFF1AD05C)),
                    backgroundColor = ColorProvider(Color(0xFF25262B))
                )
                if (state.durationMs > 0L) {
                    Spacer(GlanceModifier.height(2.dp))
                    Row(modifier = GlanceModifier.fillMaxWidth()) {
                        Text(
                            text = formatWidgetMs(state.positionMs),
                            style = TextStyle(
                                color = ColorProvider(Color(0xFF8B8F98)),
                                fontSize = 9.sp
                            )
                        )
                        Spacer(GlanceModifier.defaultWeight())
                        Text(
                            text = formatWidgetMs(state.durationMs),
                            style = TextStyle(
                                color = ColorProvider(Color(0xFF8B8F98)),
                                fontSize = 9.sp
                            )
                        )
                    }
                }

                Spacer(GlanceModifier.height(4.dp))

                // Single-line transport row with Shuffle, Prev, -10s, Play/Pause, +10s, Next, Repeat
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    WidgetIconButton(
                        iconRes = shuffleIconRes,
                        contentDescription = shuffleDesc,
                        buttonSizeDp = 32,
                        iconSizeDp = 18,
                        onClick = actionRunCallback<WidgetShuffleAction>()
                    )
                    Spacer(GlanceModifier.defaultWeight())
                    WidgetIconButton(
                        iconRes = R.drawable.ic_widget_prev,
                        contentDescription = "Précédent",
                        buttonSizeDp = 32,
                        iconSizeDp = 19,
                        onClick = actionRunCallback<WidgetPrevAction>()
                    )
                    Spacer(GlanceModifier.defaultWeight())
                    WidgetIconButton(
                        iconRes = R.drawable.ic_widget_replay_10,
                        contentDescription = "Reculer de 10 secondes",
                        buttonSizeDp = 32,
                        iconSizeDp = 19,
                        onClick = actionRunCallback<WidgetSeekBack10Action>()
                    )
                    Spacer(GlanceModifier.defaultWeight())
                    Box(
                        modifier = GlanceModifier
                            .size(38.dp)
                            .cornerRadius(19.dp)
                            .background(ColorProvider(Color(0xFF1AD05C)))
                            .clickable(actionRunCallback<WidgetPlayPauseAction>()),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            provider = ImageProvider(
                                if (state.isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play
                            ),
                            contentDescription = if (state.isPlaying) "Pause" else "Lecture",
                            modifier = GlanceModifier.size(20.dp)
                        )
                    }
                    Spacer(GlanceModifier.defaultWeight())
                    WidgetIconButton(
                        iconRes = R.drawable.ic_widget_forward_10,
                        contentDescription = "Avancer de 10 secondes",
                        buttonSizeDp = 32,
                        iconSizeDp = 19,
                        onClick = actionRunCallback<WidgetSeekForward10Action>()
                    )
                    Spacer(GlanceModifier.defaultWeight())
                    WidgetIconButton(
                        iconRes = R.drawable.ic_widget_next,
                        contentDescription = "Suivant",
                        buttonSizeDp = 32,
                        iconSizeDp = 19,
                        onClick = actionRunCallback<WidgetNextAction>()
                    )
                    Spacer(GlanceModifier.defaultWeight())
                    WidgetIconButton(
                        iconRes = repeatIconRes,
                        contentDescription = repeatDesc,
                        buttonSizeDp = 32,
                        iconSizeDp = 18,
                        onClick = actionRunCallback<WidgetRepeatAction>()
                    )
                }
            }
        } else {
            Column(
                modifier = GlanceModifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = GlanceModifier
                            .defaultWeight()
                            .clickable(actionStartActivity(openPlayerIntent)),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        WidgetCover(coverBitmap = coverBitmap, sizeDp = 30)
                        Spacer(GlanceModifier.width(8.dp))
                        Column(modifier = GlanceModifier.defaultWeight()) {
                            Text(
                                text = titleText,
                                maxLines = 1,
                                style = TextStyle(
                                    color = ColorProvider(Color(0xFFECEDEF)),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                            Text(
                                text = state.artist.ifBlank { "Bibliothèque locale" },
                                maxLines = 1,
                                style = TextStyle(
                                    color = ColorProvider(Color(0xFF8B8F98)),
                                    fontSize = 10.sp
                                )
                            )
                        }
                    }
                    WidgetIconButton(
                        iconRes = shuffleIconRes,
                        contentDescription = shuffleDesc,
                        buttonSizeDp = 32,
                        iconSizeDp = 17,
                        onClick = actionRunCallback<WidgetShuffleAction>()
                    )
                    WidgetIconButton(
                        iconRes = repeatIconRes,
                        contentDescription = repeatDesc,
                        buttonSizeDp = 32,
                        iconSizeDp = 17,
                        onClick = actionRunCallback<WidgetRepeatAction>()
                    )
                    WidgetIconButton(
                        iconRes = if (state.isFavorite) R.drawable.ic_widget_fav_filled else R.drawable.ic_widget_fav_border,
                        contentDescription = if (state.isFavorite) "Retirer des favoris" else "Ajouter aux favoris",
                        buttonSizeDp = 32,
                        iconSizeDp = 17,
                        onClick = actionRunCallback<WidgetFavoriteAction>()
                    )
                }

                Spacer(GlanceModifier.height(4.dp))

                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    WidgetIconButton(
                        iconRes = R.drawable.ic_widget_prev,
                        contentDescription = "Précédent",
                        buttonSizeDp = 32,
                        iconSizeDp = 18,
                        onClick = actionRunCallback<WidgetPrevAction>()
                    )
                    Spacer(GlanceModifier.defaultWeight())
                    WidgetIconButton(
                        iconRes = R.drawable.ic_widget_replay_10,
                        contentDescription = "Reculer de 10 secondes",
                        buttonSizeDp = 32,
                        iconSizeDp = 18,
                        onClick = actionRunCallback<WidgetSeekBack10Action>()
                    )
                    Spacer(GlanceModifier.defaultWeight())
                    Box(
                        modifier = GlanceModifier
                            .size(34.dp)
                            .cornerRadius(17.dp)
                            .background(ColorProvider(Color(0xFF1AD05C)))
                            .clickable(actionRunCallback<WidgetPlayPauseAction>()),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            provider = ImageProvider(
                                if (state.isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play
                            ),
                            contentDescription = if (state.isPlaying) "Pause" else "Lecture",
                            modifier = GlanceModifier.size(18.dp)
                        )
                    }
                    Spacer(GlanceModifier.defaultWeight())
                    WidgetIconButton(
                        iconRes = R.drawable.ic_widget_forward_10,
                        contentDescription = "Avancer de 10 secondes",
                        buttonSizeDp = 32,
                        iconSizeDp = 18,
                        onClick = actionRunCallback<WidgetSeekForward10Action>()
                    )
                    Spacer(GlanceModifier.defaultWeight())
                    WidgetIconButton(
                        iconRes = R.drawable.ic_widget_next,
                        contentDescription = "Suivant",
                        buttonSizeDp = 32,
                        iconSizeDp = 18,
                        onClick = actionRunCallback<WidgetNextAction>()
                    )
                }

                Spacer(GlanceModifier.height(3.dp))

                LinearProgressIndicator(
                    progress = progressFraction,
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .height(2.dp),
                    color = ColorProvider(Color(0xFF1AD05C)),
                    backgroundColor = ColorProvider(Color(0xFF25262B))
                )
            }
        }
    }
}

@Composable
private fun WidgetCover(coverBitmap: Bitmap?, sizeDp: Int) {
    Box(
        modifier = GlanceModifier
            .size(sizeDp.dp)
            .cornerRadius(10.dp)
            .background(ColorProvider(Color(0xFF141518))),
        contentAlignment = Alignment.Center
    ) {
        if (coverBitmap != null) {
            Image(
                provider = ImageProvider(coverBitmap),
                contentDescription = "Pochette",
                contentScale = ContentScale.Crop,
                modifier = GlanceModifier
                    .fillMaxSize()
                    .cornerRadius(10.dp)
            )
        } else {
            Image(
                provider = ImageProvider(R.drawable.ic_widget_music_note),
                contentDescription = "Pochette par défaut",
                modifier = GlanceModifier.size((sizeDp / 2).dp)
            )
        }
    }
}

@Composable
private fun WidgetIconButton(
    iconRes: Int,
    contentDescription: String,
    onClick: androidx.glance.action.Action,
    buttonSizeDp: Int = 36,
    iconSizeDp: Int = 20
) {
    Box(
        modifier = GlanceModifier
            .size(buttonSizeDp.dp)
            .cornerRadius((buttonSizeDp / 2).dp)
            .clickable(onClick),
        contentAlignment = Alignment.Center
    ) {
        Image(
            provider = ImageProvider(iconRes),
            contentDescription = contentDescription,
            modifier = GlanceModifier.size(iconSizeDp.dp)
        )
    }
}

private fun formatWidgetMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return "%02d:%02d".format(min, sec)
}

private fun launchPlayerFromWidget(context: Context, action: String) {
    val intent = Intent(context, MainActivity::class.java).apply {
        putExtra(KotoNotePlayerWidget.EXTRA_OPEN_PLAYER, true)
        putExtra(KotoNotePlayerWidget.EXTRA_WIDGET_ACTION, action)
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or
            Intent.FLAG_ACTIVITY_SINGLE_TOP or
            Intent.FLAG_ACTIVITY_CLEAR_TOP
    }
    context.startActivity(intent)
}

private suspend fun ensureActivePlaybackSession(app: KotoNoteApp): Boolean {
    app.playerController.ensureConnected()
    val hasTrack = withContext(Dispatchers.Main) {
        app.playerController.uiState.value.currentTrack != null
    }
    if (hasTrack) return true

    val prefs = runCatching { app.appPreferencesDataStore.getCurrent().playback }.getOrNull()
    val queue = runCatching { app.repository.queueFlow.first().map { it.track } }.getOrDefault(emptyList())
    val pool = queue.ifEmpty {
        runCatching { app.repository.activeTracksFlow.first() }.getOrDefault(emptyList())
    }
    if (pool.isEmpty()) return false

    val savedState = runCatching { WidgetSyncManager.readState(app) }.getOrNull()
    val targetId = prefs?.lastTrackId ?: savedState?.trackId
    val startIndex = targetId?.let { id -> pool.indexOfFirst { it.id == id } }?.takeIf { it >= 0 } ?: 0

    withContext(Dispatchers.Main) {
        if (prefs != null) {
            app.playerController.restorePersistedPlaybackState(
                tracks = pool,
                shuffleEnabled = prefs.shuffleEnabled,
                repeatMode = prefs.repeatMode,
                playbackSpeed = prefs.playbackSpeed,
                lastTrackId = pool[startIndex].id,
                lastPositionMs = prefs.lastPositionMs
            )
        } else {
            app.playerController.playTracks(pool, startIndex)
        }
    }
    return withContext(Dispatchers.Main) {
        app.playerController.uiState.value.currentTrack != null
    }
}

class WidgetPlayPauseAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val app = context.applicationContext as? KotoNoteApp ?: return
        if (ensureActivePlaybackSession(app)) {
            withContext(Dispatchers.Main) {
                app.playerController.togglePlayPause()
            }
            WidgetSyncManager.syncFromApp(context)
        } else {
            launchPlayerFromWidget(context, KotoNotePlayerWidget.ACTION_PLAY_PAUSE)
        }
    }
}

class WidgetNextAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val app = context.applicationContext as? KotoNoteApp ?: return
        if (ensureActivePlaybackSession(app)) {
            withContext(Dispatchers.Main) {
                app.playerController.skipNext()
            }
            WidgetSyncManager.syncFromApp(context)
        } else {
            launchPlayerFromWidget(context, KotoNotePlayerWidget.ACTION_NEXT)
        }
    }
}

class WidgetPrevAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val app = context.applicationContext as? KotoNoteApp ?: return
        if (ensureActivePlaybackSession(app)) {
            withContext(Dispatchers.Main) {
                app.playerController.skipPrevious()
            }
            WidgetSyncManager.syncFromApp(context)
        } else {
            launchPlayerFromWidget(context, KotoNotePlayerWidget.ACTION_PREV)
        }
    }
}

class WidgetSeekBack10Action : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val app = context.applicationContext as? KotoNoteApp ?: return
        if (ensureActivePlaybackSession(app)) {
            withContext(Dispatchers.Main) {
                app.playerController.seekBack10s()
            }
            WidgetSyncManager.syncFromApp(context)
        } else {
            launchPlayerFromWidget(context, KotoNotePlayerWidget.ACTION_SEEK_BACK_10)
        }
    }
}

class WidgetSeekForward10Action : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val app = context.applicationContext as? KotoNoteApp ?: return
        if (ensureActivePlaybackSession(app)) {
            withContext(Dispatchers.Main) {
                app.playerController.seekForward10s()
            }
            WidgetSyncManager.syncFromApp(context)
        } else {
            launchPlayerFromWidget(context, KotoNotePlayerWidget.ACTION_SEEK_FORWARD_10)
        }
    }
}

class WidgetShuffleAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val app = context.applicationContext as? KotoNoteApp ?: return
        app.playerController.ensureConnected()
        val prefs = runCatching { app.appPreferencesDataStore.getCurrent().playback }.getOrNull()
        withContext(Dispatchers.Main) {
            if (prefs != null) {
                app.playerController.syncModesIfUninitialized(
                    shuffleEnabled = prefs.shuffleEnabled,
                    repeatMode = prefs.repeatMode,
                    playbackSpeed = prefs.playbackSpeed
                )
            }
            app.playerController.toggleShuffle()
        }
        WidgetSyncManager.syncFromApp(context)
    }
}

class WidgetRepeatAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val app = context.applicationContext as? KotoNoteApp ?: return
        app.playerController.ensureConnected()
        val prefs = runCatching { app.appPreferencesDataStore.getCurrent().playback }.getOrNull()
        withContext(Dispatchers.Main) {
            if (prefs != null) {
                app.playerController.syncModesIfUninitialized(
                    shuffleEnabled = prefs.shuffleEnabled,
                    repeatMode = prefs.repeatMode,
                    playbackSpeed = prefs.playbackSpeed
                )
            }
            app.playerController.cycleRepeatMode()
        }
        WidgetSyncManager.syncFromApp(context)
    }
}

class WidgetFavoriteAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val app = context.applicationContext as? KotoNoteApp ?: return
        val activeTrackId = withContext(Dispatchers.Main) {
            app.playerController.uiState.value.currentTrack?.id
        } ?: WidgetSyncManager.readState(context).trackId
        if (activeTrackId > 0L) {
            app.repository.toggleFavoriteTrack(activeTrackId)
            WidgetSyncManager.syncFromApp(context)
        }
    }
}

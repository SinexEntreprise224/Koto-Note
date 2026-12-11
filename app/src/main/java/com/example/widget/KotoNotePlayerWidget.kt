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
import com.example.KotoNoteApp
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.Dispatchers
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
    val isExpanded = size.height >= 110.dp

    val openPlayerIntent = Intent(context, MainActivity::class.java).apply {
        putExtra(KotoNotePlayerWidget.EXTRA_OPEN_PLAYER, true)
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or
            Intent.FLAG_ACTIVITY_SINGLE_TOP or
            Intent.FLAG_ACTIVITY_CLEAR_TOP
    }

    val titleText = state.title.ifBlank { "KotoNote" }
    val subtitleText = buildString {
        val artist = state.artist.ifBlank { "Bibliothèque locale" }
        append(artist)
        if (state.workTitle.isNotBlank()) {
            append(" • ")
            append(state.workTitle)
        }
    }

    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(ImageProvider(R.drawable.widget_bg_fallback))
            .cornerRadius(R.dimen.widget_bg_radius)
            .padding(horizontal = 12.dp, vertical = 10.dp)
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
                    WidgetCover(coverBitmap = coverBitmap, sizeDp = 52)
                    Spacer(GlanceModifier.width(12.dp))
                    Column(modifier = GlanceModifier.defaultWeight()) {
                        Text(
                            text = titleText,
                            maxLines = 1,
                            style = TextStyle(
                                color = ColorProvider(Color(0xFFF2F4F8)),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                        )
                        Spacer(GlanceModifier.height(2.dp))
                        Text(
                            text = subtitleText,
                            maxLines = 1,
                            style = TextStyle(
                                color = ColorProvider(Color(0xFFA0A8B8)),
                                fontSize = 12.sp
                            )
                        )
                    }
                    WidgetIconButton(
                        iconRes = if (state.isFavorite) R.drawable.ic_widget_fav_filled else R.drawable.ic_widget_fav_border,
                        contentDescription = if (state.isFavorite) "Retirer des favoris" else "Ajouter aux favoris",
                        onClick = actionRunCallback<WidgetFavoriteAction>()
                    )
                }

                Spacer(GlanceModifier.height(8.dp))

                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    WidgetIconButton(
                        iconRes = R.drawable.ic_widget_prev,
                        contentDescription = "Précédent",
                        onClick = actionRunCallback<WidgetPrevAction>()
                    )
                    Spacer(GlanceModifier.width(16.dp))
                    Box(
                        modifier = GlanceModifier
                            .size(44.dp)
                            .cornerRadius(22.dp)
                            .background(ColorProvider(Color(0xFF0A84FF)))
                            .clickable(actionRunCallback<WidgetPlayPauseAction>()),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            provider = ImageProvider(
                                if (state.isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play
                            ),
                            contentDescription = if (state.isPlaying) "Pause" else "Lecture",
                            modifier = GlanceModifier.size(24.dp)
                        )
                    }
                    Spacer(GlanceModifier.width(16.dp))
                    WidgetIconButton(
                        iconRes = R.drawable.ic_widget_next,
                        contentDescription = "Suivant",
                        onClick = actionRunCallback<WidgetNextAction>()
                    )
                }
            }
        } else {
            Row(
                modifier = GlanceModifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = GlanceModifier
                        .defaultWeight()
                        .clickable(actionStartActivity(openPlayerIntent)),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    WidgetCover(coverBitmap = coverBitmap, sizeDp = 44)
                    Spacer(GlanceModifier.width(10.dp))
                    Column(modifier = GlanceModifier.defaultWeight()) {
                        Text(
                            text = titleText,
                            maxLines = 1,
                            style = TextStyle(
                                color = ColorProvider(Color(0xFFF2F4F8)),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        )
                        Text(
                            text = subtitleText,
                            maxLines = 1,
                            style = TextStyle(
                                color = ColorProvider(Color(0xFFA0A8B8)),
                                fontSize = 11.sp
                            )
                        )
                    }
                }
                WidgetIconButton(
                    iconRes = R.drawable.ic_widget_prev,
                    contentDescription = "Précédent",
                    onClick = actionRunCallback<WidgetPrevAction>()
                )
                Box(
                    modifier = GlanceModifier
                        .size(40.dp)
                        .cornerRadius(20.dp)
                        .background(ColorProvider(Color(0xFF0A84FF)))
                        .clickable(actionRunCallback<WidgetPlayPauseAction>()),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        provider = ImageProvider(
                            if (state.isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play
                        ),
                        contentDescription = if (state.isPlaying) "Pause" else "Lecture",
                        modifier = GlanceModifier.size(22.dp)
                    )
                }
                WidgetIconButton(
                    iconRes = R.drawable.ic_widget_next,
                    contentDescription = "Suivant",
                    onClick = actionRunCallback<WidgetNextAction>()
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
            .cornerRadius(12.dp)
            .background(ColorProvider(Color(0xFF1E222A))),
        contentAlignment = Alignment.Center
    ) {
        if (coverBitmap != null) {
            Image(
                provider = ImageProvider(coverBitmap),
                contentDescription = "Pochette",
                contentScale = ContentScale.Crop,
                modifier = GlanceModifier
                    .fillMaxSize()
                    .cornerRadius(12.dp)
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
    onClick: androidx.glance.action.Action
) {
    Box(
        modifier = GlanceModifier
            .size(40.dp)
            .cornerRadius(20.dp)
            .clickable(onClick),
        contentAlignment = Alignment.Center
    ) {
        Image(
            provider = ImageProvider(iconRes),
            contentDescription = contentDescription,
            modifier = GlanceModifier.size(22.dp)
        )
    }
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

class WidgetPlayPauseAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val app = context.applicationContext as? KotoNoteApp ?: return
        val active = withContext(Dispatchers.Main) {
            app.playerController.uiState.value.currentTrack != null
        }
        if (active) {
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
        val active = withContext(Dispatchers.Main) {
            app.playerController.uiState.value.currentTrack != null
        }
        if (active) {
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
        val active = withContext(Dispatchers.Main) {
            app.playerController.uiState.value.currentTrack != null
        }
        if (active) {
            withContext(Dispatchers.Main) {
                app.playerController.skipPrevious()
            }
            WidgetSyncManager.syncFromApp(context)
        } else {
            launchPlayerFromWidget(context, KotoNotePlayerWidget.ACTION_PREV)
        }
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

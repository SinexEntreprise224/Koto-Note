package com.example.ui.screens

import com.example.ui.components.liquidGlass
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import android.app.KeyguardManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Scale
import com.example.KotoNoteApp
import com.example.MainActivity
import com.example.data.local.TrackEntity
import com.example.player.PlaybackProgressState
import com.example.player.PlaybackUiState
import com.example.ui.components.TrackCoverArt
import com.example.ui.components.formatDurationMs
import com.example.ui.theme.KotoNoteTheme
import com.example.ui.theme.VinylAmber
import com.example.widget.WidgetSyncManager
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.File

class LockScreenPlayerActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)
        }
        super.onCreate(savedInstanceState)

        val app = application as KotoNoteApp
        app.playerController.connect()

        setContent {
            KotoNoteTheme(mode = com.example.ui.theme.KotoThemeMode.GREY) {
                val playbackState by app.playerController.uiState.collectAsStateWithLifecycle()
                val queueItems by app.repository.queueFlow.collectAsStateWithLifecycle(initialValue = emptyList())
                val favoriteIds by app.repository.observeFavoriteTrackIds().collectAsStateWithLifecycle(initialValue = emptySet())
                val scope = rememberCoroutineScope()

                val track = playbackState.currentTrack
                val isFavorite = track != null && track.id in favoriteIds

                LockScreenPlayerContent(
                    playbackState = playbackState,
                    progressFlow = app.playerController.progressState,
                    queueTracks = queueItems.map { it.track },
                    isFavorite = isFavorite,
                    onOpenApp = {
                        val keyguard = getSystemService(KeyguardManager::class.java)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && keyguard != null) {
                            keyguard.requestDismissKeyguard(
                                this,
                                object : KeyguardManager.KeyguardDismissCallback() {
                                    override fun onDismissSucceeded() {
                                        openMainApp()
                                    }
                                }
                            )
                        } else {
                            openMainApp()
                        }
                    },
                    onToggleShuffle = { app.playerController.toggleShuffle() },
                    onCycleRepeat = { app.playerController.cycleRepeatMode() },
                    onTogglePlayPause = { app.playerController.togglePlayPause() },
                    onSkipPrevious = { app.playerController.skipPrevious() },
                    onSkipNext = { app.playerController.skipNext() },
                    onSeekBack10s = { app.playerController.seekBack10s() },
                    onSeekForward10s = { app.playerController.seekForward10s() },
                    onSeekTo = { app.playerController.seekTo(it) },
                    onToggleFavorite = {
                        track?.let { t ->
                            scope.launch {
                                app.repository.toggleFavoriteTrack(t.id)
                                runCatching { WidgetSyncManager.syncFromApp(app) }
                            }
                        }
                    },
                    onPlayQueueIndex = { index ->
                        val tracks = queueItems.map { it.track }
                        if (tracks.isNotEmpty()) {
                            app.playerController.playTracks(tracks, index)
                        }
                    }
                )
            }
        }
    }

    private fun openMainApp() {
        startActivity(
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
        )
        finish()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LockScreenPlayerContent(
    playbackState: PlaybackUiState,
    queueTracks: List<TrackEntity>,
    isFavorite: Boolean,
    onOpenApp: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit = {},
    onTogglePlayPause: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSkipNext: () -> Unit,
    onSeekBack10s: () -> Unit = {},
    onSeekForward10s: () -> Unit = {},
    onSeekTo: (Long) -> Unit = {},
    onToggleFavorite: () -> Unit,
    onPlayQueueIndex: (Int) -> Unit,
    progressFlow: StateFlow<PlaybackProgressState>? = null
) {
    val track = playbackState.currentTrack
    var showQueueSheet by remember { mutableStateOf(false) }
    var showLyricsSheet by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val targetPx = with(LocalDensity.current) { 320.dp.roundToPx() }
    val localPath = track?.artworkLocalPath?.takeIf { it.isNotBlank() }
    val remoteUrl = track?.artworkRemoteUrl?.takeIf { it.isNotBlank() }
    val artData: Any? = remember(localPath, remoteUrl) {
        localPath?.let { File(it) } ?: remoteUrl
    }
    var imageFailed by remember(artData) { mutableStateOf(false) }
    val artRequest = remember(artData, targetPx, context) {
        artData?.let { data ->
            ImageRequest.Builder(context)
                .data(data)
                .size(targetPx)
                .scale(Scale.FILL)
                .crossfade(false)
                .build()
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(Color(0xFF07080B))) {
        // Fond d'ambiance comme la page de lecture : pochette floutée (Android 12+) sous un dégradé sombre
        if (artRequest != null && !imageFailed && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            AsyncImage(
                model = artRequest,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { scaleX = 1.3f; scaleY = 1.3f }
                    .blur(80.dp)
                    .alpha(0.5f)
            )
        }
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    listOf(
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                        Color(0xFF07080B).copy(alpha = 0.55f),
                        Color(0xFF07080B).copy(alpha = 0.92f)
                    )
                )
            )
        )
    Box(modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 520.dp)
                .align(Alignment.Center)
                .padding(horizontal = 24.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top "KotoNote" pill matching Samsung Music screenshot
            Surface(
                color = Color.Transparent,
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier
                    .liquidGlass(RoundedCornerShape(999.dp))
                    .clickable(onClick = onOpenApp)
                    .testTag("lockscreen_app_pill")
            ) {
                Text(
                    text = "Anime Music",
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp)
                )
            }

            // Center large rounded artwork + title + artist
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (track != null) {
                    com.example.ui.components.VinylTurntableArtwork(
                        track = track,
                        isPlaying = playbackState.isPlaying,
                        playbackSpeed = playbackState.playbackSpeed,
                        size = 290.dp
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.76f)
                            .widthIn(max = 260.dp)
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(28.dp))
                            .background(Color(0xFF26272C)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (artRequest != null && !imageFailed) {
                            AsyncImage(
                                model = artRequest,
                                contentDescription = track?.title ?: "Pochette",
                                contentScale = ContentScale.Crop,
                                onError = { imageFailed = true },
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.MusicNote,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(112.dp)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(22.dp))

                Text(
                    text = track?.title ?: "Aucun morceau en lecture",
                    color = Color.White,
                    fontSize = 27.sp,
                    lineHeight = 32.sp,
                    fontFamily = com.example.ui.theme.SoraFontFamily,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.4).sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(Modifier.height(6.dp))

                Text(
                    text = track?.let { t ->
                        t.artist.ifBlank { t.animeTitle ?: t.ostWorkTitle ?: "Inconnu" }
                    } ?: "Anime Music",
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.9f),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Playback controls & bottom bar
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Compact seek progress bar & timestamps
                val progressSnapshot = if (progressFlow != null) {
                    progressFlow.collectAsStateWithLifecycle().value
                } else {
                    PlaybackProgressState(
                        positionMs = playbackState.positionMs,
                        durationMs = playbackState.durationMs
                    )
                }
                val posMs = progressSnapshot.positionMs
                val rawDurMs = progressSnapshot.durationMs.takeIf { it > 0L } ?: playbackState.durationMs
                val maxDurMs = rawDurMs.coerceAtLeast(1L)
                Column(modifier = Modifier.fillMaxWidth()) {
                    val sliderColors = SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = MaterialTheme.colorScheme.primary,
                        inactiveTrackColor = Color.White.copy(alpha = 0.18f)
                    )
                    val sliderInteraction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                    Slider(
                        value = posMs.coerceIn(0L, maxDurMs).toFloat(),
                        onValueChange = { onSeekTo(it.toLong()) },
                        valueRange = 0f..maxDurMs.toFloat(),
                        interactionSource = sliderInteraction,
                        colors = sliderColors,
                        // Piste fine et arrondie, pastille ronde discrète : plus d'indicateur de fin ni de grosse barre verticale.
                        track = { state ->
                            SliderDefaults.Track(
                                sliderState = state,
                                colors = sliderColors,
                                modifier = Modifier.height(5.dp),
                                thumbTrackGapSize = 0.dp,
                                trackInsideCornerSize = 2.5.dp,
                                drawStopIndicator = null
                            )
                        },
                        thumb = {
                            Box(
                                Modifier
                                    .size(14.dp)
                                    .shadow(4.dp, CircleShape)
                                    .background(Color.White, CircleShape)
                            )
                        },
                        modifier = Modifier.testTag("lockscreen_seek_slider")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = formatDurationMs(posMs),
                            fontSize = 11.sp,
                            color = Color.White.copy(alpha = 0.72f)
                        )
                        Text(
                            text = formatDurationMs(rawDurMs),
                            fontSize = 11.sp,
                            color = Color.White.copy(alpha = 0.72f)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LockTransportButton(
                        icon = Icons.Rounded.SkipPrevious,
                        description = "Précédent",
                        onClick = onSkipPrevious,
                        diameter = 56.dp,
                        modifier = Modifier.testTag("lockscreen_prev_btn")
                    )
                    LockTransportButton(
                        icon = if (playbackState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        description = if (playbackState.isPlaying) "Pause" else "Lire",
                        onClick = onTogglePlayPause,
                        diameter = 76.dp,
                        filled = true,
                        modifier = Modifier.testTag("lockscreen_play_pause_btn")
                    )
                    LockTransportButton(
                        icon = Icons.Rounded.SkipNext,
                        description = "Suivant",
                        onClick = onSkipNext,
                        diameter = 56.dp,
                        modifier = Modifier.testTag("lockscreen_next_btn")
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onToggleShuffle,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("lockscreen_shuffle_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shuffle,
                            contentDescription = if (playbackState.shuffleEnabled) "Lecture aléatoire activée" else "Lecture dans l'ordre",
                            tint = if (playbackState.shuffleEnabled) VinylAmber else Color.White.copy(alpha = 0.78f),
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    val repeatDesc = when (playbackState.repeatMode) {
                        Player.REPEAT_MODE_ONE -> "Répéter une chanson"
                        Player.REPEAT_MODE_ALL -> "Répéter tout"
                        else -> "Lecture continue"
                    }
                    IconButton(
                        onClick = onCycleRepeat,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("lockscreen_repeat_btn")
                    ) {
                        Icon(
                            imageVector = if (playbackState.repeatMode == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                            contentDescription = repeatDesc,
                            tint = if (playbackState.repeatMode != Player.REPEAT_MODE_OFF) VinylAmber else Color.White.copy(alpha = 0.78f),
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    IconButton(
                        onClick = { showQueueSheet = true },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("lockscreen_queue_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                            contentDescription = "File d'attente",
                            tint = Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    IconButton(
                        onClick = onToggleFavorite,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("lockscreen_favorite_btn")
                    ) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = if (isFavorite) "Retirer des favoris" else "Ajouter aux favoris",
                            tint = if (isFavorite) Color(0xFFFF4D6D) else Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    IconButton(
                        onClick = { showLyricsSheet = true },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("lockscreen_lyrics_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Translate,
                            contentDescription = "Paroles",
                            tint = if (playbackState.parsedLrcLines.isNotEmpty()) {
                                Color.White
                            } else {
                                Color.White.copy(alpha = 0.45f)
                            },
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }
    }
    }

    if (showQueueSheet) {
        ModalBottomSheet(
            onDismissRequest = { showQueueSheet = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "File d'attente (${queueTracks.size})",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                if (queueTracks.isEmpty()) {
                    Text(
                        text = "Aucun morceau dans la file d'attente.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 18.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(340.dp)
                    ) {
                        itemsIndexed(queueTracks, key = { idx, item -> "${idx}_${item.id}" }) { index, qTrack ->
                            val isCurrent = qTrack.id == track?.id
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (isCurrent) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                        else Color.Transparent
                                    )
                                    .clickable {
                                        onPlayQueueIndex(index)
                                        showQueueSheet = false
                                    }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                TrackCoverArt(track = qTrack, size = 44.dp, cornerRadius = 10.dp)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = qTrack.title,
                                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isCurrent) VinylAmber else Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = qTrack.artist.ifBlank { qTrack.animeTitle ?: qTrack.ostWorkTitle ?: "Inconnu" },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = formatDurationMs(qTrack.durationMs),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }

    if (showLyricsSheet) {
        val listState = rememberLazyListState()
        val lrcLines = playbackState.parsedLrcLines
        val activeIdx = if (progressFlow != null) {
            progressFlow.collectAsStateWithLifecycle().value.activeLyricIndex
        } else {
            playbackState.activeLyricIndex
        }

        LaunchedEffect(activeIdx) {
            if (activeIdx >= 0 && activeIdx < lrcLines.size) {
                runCatching { listState.animateScrollToItem((activeIdx - 2).coerceAtLeast(0)) }
            }
        }

        ModalBottomSheet(
            onDismissRequest = { showLyricsSheet = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Paroles — ${track?.title ?: ""}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (lrcLines.isNotEmpty()) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(360.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        itemsIndexed(lrcLines) { idx, line ->
                            val isCurrent = idx == activeIdx
                            Text(
                                text = line.text,
                                fontSize = if (isCurrent) 19.sp else 16.sp,
                                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                                color = if (isCurrent) VinylAmber else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    Text(
                        text = "Aucune parole synchronisée disponible pour ce morceau.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 28.dp)
                    )
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}


/** Bouton de transport rond : verre translucide (précédent/suivant) ou plein accent (lecture), léger effet d'appui. */
@Composable
private fun LockTransportButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    onClick: () -> Unit,
    diameter: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier,
    filled: Boolean = false
) {
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by androidx.compose.animation.core.animateFloatAsState(
        if (pressed) 0.92f else 1f, androidx.compose.animation.core.tween(90), label = "lockBtnScale"
    )
    val accent = MaterialTheme.colorScheme.primary
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(diameter)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(CircleShape)
            .then(if (filled) Modifier.background(accent) else Modifier.liquidGlass(CircleShape))
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = if (filled) MaterialTheme.colorScheme.onPrimary else Color.White,
            modifier = Modifier.size(if (filled) 42.dp else 28.dp)
        )
    }
}

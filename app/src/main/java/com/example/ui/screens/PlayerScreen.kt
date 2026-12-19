package com.example.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Button
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import com.example.data.local.TrackEntity
import com.example.data.local.computeCompleteness
import com.example.data.lyrics.SyncedLyricsCodec
import com.example.domain.model.LrcLine
import com.example.domain.model.LyricsAppearanceConfig
import com.example.domain.model.LyricsFormat
import com.example.domain.model.RecognitionMode
import com.example.domain.model.WorkCategory
import com.example.player.PlaybackProgressState
import com.example.player.PlaybackUiState
import com.example.ui.components.LyricsAppearanceEditor
import com.example.ui.components.ModeBadge
import com.example.ui.components.SmoothKaraokeLyricLine
import com.example.ui.components.VinylTurntableArtwork
import com.example.ui.components.formatDurationMs
import com.example.ui.theme.ConfidenceMint
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.OstCoral
import com.example.ui.theme.VinylAmber
import com.example.ui.theme.WarningGold
import kotlinx.coroutines.flow.StateFlow

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerScreen(
    playback: PlaybackUiState,
    progressFlow: StateFlow<PlaybackProgressState>? = null,
    isFavorite: Boolean = false,
    selectedTab: Int? = null,
    onSelectTab: (Int) -> Unit = {},
    lyricsAppearance: LyricsAppearanceConfig = LyricsAppearanceConfig(),
    onUpdateLyricsAppearance: (LyricsAppearanceConfig) -> Unit = {},
    onToggleFavorite: () -> Unit = {},
    onBack: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSeekBack10s: () -> Unit = {},
    onSeekForward10s: () -> Unit = {},
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenIdentify: () -> Unit,
    onSetPlaybackSpeed: (Float) -> Unit = {},
    onSetSleepTimerMinutes: (Int) -> Unit = {},
    onSetSleepTimerEndOfTrack: () -> Unit = {},
    onCancelSleepTimer: () -> Unit = {},
    onExportLrc: (TrackEntity) -> Unit = {},
    onExportLyrics: (TrackEntity, LyricsFormat) -> Unit = { t, _ -> onExportLrc(t) },
    onImportSyncedLyrics: (TrackEntity) -> Unit = {},
    onEditLyricLine: (TrackEntity, Int, String, Long) -> Unit = { _, _, _, _ -> },
    onDeleteLyricLine: (TrackEntity, Int) -> Unit = { _, _ -> },
    onOpenArtist: (String) -> Unit = {},
    onOpenWork: (String, WorkCategory?) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val track = playback.currentTrack
    var localTab by remember { mutableIntStateOf(selectedTab ?: 0) }
    LaunchedEffect(selectedTab) {
        if (selectedTab != null && selectedTab != localTab) {
            localTab = selectedTab
        }
    }
    val effectiveTab = selectedTab ?: localTab

    var showSleepTimerDialog by remember { mutableStateOf(false) }
    var showSpeedDialog by remember { mutableStateOf(false) }
    var showLyricsStyleSheet by remember { mutableStateOf(false) }
    var showExportFormatMenu by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 8.dp, vertical = 8.dp)
    ) {
        // Top Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("player_back_btn")) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Retour")
            }
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.Center
            ) {
                SingleChoiceSegmentedButtonRow {
                    val tabs = listOf("Lecture", "Paroles")
                    tabs.forEachIndexed { index, label ->
                        SegmentedButton(
                            selected = effectiveTab == index,
                            onClick = {
                                localTab = index
                                onSelectTab(index)
                            },
                            shape = SegmentedButtonDefaults.itemShape(index = index, count = tabs.size),
                            modifier = Modifier.testTag("player_tab_$index")
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (track != null) {
                    IconButton(
                        onClick = onOpenIdentify,
                        modifier = Modifier.testTag("player_edit_track_btn")
                    ) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Modifier les infos")
                    }
                }
                IconButton(onClick = onOpenQueue, modifier = Modifier.testTag("player_queue_btn")) {
                    Icon(Icons.AutoMirrored.Rounded.QueueMusic, contentDescription = "File d'attente")
                }
            }
        }

        if (track == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Sélectionnez un morceau dans la bibliothèque pour lancer la lecture hors ligne.")
            }
            return
        }

        Spacer(Modifier.height(10.dp))

        when (effectiveTab) {
            0 -> {
                val swipeThresholdPx = with(LocalDensity.current) { 78.dp.toPx() }
                var dragOffsetX by remember(track.id) { mutableFloatStateOf(0f) }
                val animatedOffsetX by animateFloatAsState(
                    targetValue = dragOffsetX,
                    animationSpec = spring(stiffness = 500f, dampingRatio = 0.78f),
                    label = "cover_swipe_offset"
                )
                val previewAlpha = (abs(animatedOffsetX) / swipeThresholdPx).coerceIn(0f, 1f)

                // Main Cover + Track Details (swipe left = next, swipe right = previous)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .pointerInput(track.id) {
                            detectHorizontalDragGestures(
                                onDragEnd = {
                                    when {
                                        dragOffsetX <= -swipeThresholdPx -> onSkipNext()
                                        dragOffsetX >= swipeThresholdPx -> onSkipPrevious()
                                    }
                                    dragOffsetX = 0f
                                },
                                onDragCancel = { dragOffsetX = 0f },
                                onHorizontalDrag = { _, dragAmount ->
                                    dragOffsetX = (dragOffsetX + dragAmount).coerceIn(-swipeThresholdPx * 1.4f, swipeThresholdPx * 1.4f)
                                }
                            )
                        }
                        .testTag("player_swipe_area"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (previewAlpha > 0.12f) {
                            Icon(
                                imageVector = if (animatedOffsetX < 0f) Icons.Rounded.SkipNext else Icons.Rounded.SkipPrevious,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary.copy(alpha = previewAlpha * 0.9f),
                                modifier = Modifier
                                    .align(if (animatedOffsetX < 0f) Alignment.CenterEnd else Alignment.CenterStart)
                                    .padding(horizontal = 8.dp)
                                    .size(34.dp)
                                    .alpha(previewAlpha)
                            )
                        }
                        VinylTurntableArtwork(
                            track = track,
                            isPlaying = playback.isPlaying,
                            playbackSpeed = playback.playbackSpeed,
                            swipeOffsetX = animatedOffsetX,
                            swipeThresholdPx = swipeThresholdPx,
                            size = 264.dp,
                            onClick = onTogglePlayPause,
                            modifier = Modifier.offset { IntOffset(animatedOffsetX.roundToInt(), 0) }
                        )
                    }
                    Spacer(Modifier.height(18.dp))
                    val completeness = remember(track) { track.computeCompleteness() }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ModeBadge(track.recognitionMode)
                        if (track.recognitionMode == RecognitionMode.ANIME && track.animeThemeType != null) {
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = "${track.animeThemeType.labelFr}${track.animeThemeNumber?.let { " $it" } ?: ""}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = buildString {
                                    append(track.format)
                                    if (track.bitrateKbps > 0) append(" • ${track.bitrateKbps} kbps")
                                },
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                        val compColor = if (completeness.isComplete) ConfidenceMint else WarningGold
                        Surface(
                            color = compColor.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable(onClick = onOpenIdentify)
                                .testTag("player_completeness_pill")
                        ) {
                            Text(
                                text = "${completeness.percent}% (${completeness.completedCount}/${completeness.totalCount})",
                                style = MaterialTheme.typography.labelSmall,
                                color = compColor,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.headlineMedium,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(4.dp))
                    if (track.artist.isNotBlank()) {
                        Text(
                            text = track.artist,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textDecoration = TextDecoration.Underline,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onOpenArtist(track.artist) }
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                                .testTag("player_artist_link")
                        )
                    } else {
                        Text(
                            text = "Artiste inconnu",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    val workTarget: Pair<String, WorkCategory?>? = when (track.recognitionMode) {
                        RecognitionMode.ANIME -> track.animeTitle?.takeIf { it.isNotBlank() }?.let {
                            it to WorkCategory.ANIME
                        }
                        RecognitionMode.OST -> track.ostWorkTitle?.takeIf { it.isNotBlank() }?.let { ostTitle ->
                            val cat = when {
                                track.ostWorkType.equals("Film", ignoreCase = true) -> WorkCategory.FILM
                                track.ostWorkType.equals("Série", ignoreCase = true) -> WorkCategory.SERIES
                                else -> null
                            }
                            ostTitle to cat
                        }
                        RecognitionMode.CLASSIC_MUSIC -> null
                    }
                    if (workTarget != null) {
                        val displayLabel = if (track.recognitionMode == RecognitionMode.OST && !track.ostWorkType.isNullOrBlank()) {
                            "${workTarget.first} • ${track.ostWorkType}"
                        } else {
                            workTarget.first
                        }
                        Text(
                            text = displayLabel,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onOpenWork(workTarget.first, workTarget.second) }
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                                .testTag("player_work_link")
                        )
                    }
                }
            }

            else -> {
                val lines = remember(playback.parsedLrcLines, track.syncedLyricsLrc) {
                    playback.parsedLrcLines.ifEmpty {
                        SyncedLyricsCodec.parseSynced(track.syncedLyricsLrc)
                    }
                }
                PlayerKaraokeLyricsPane(
                    track = track,
                    lines = lines,
                    progressFlow = progressFlow,
                    fallbackPositionMs = playback.positionMs,
                    fallbackActiveIndex = playback.activeLyricIndex,
                    lyricsAppearance = lyricsAppearance,
                    showExportFormatMenu = showExportFormatMenu,
                    onToggleExportFormatMenu = { showExportFormatMenu = it },
                    onOpenLyricsStyle = { showLyricsStyleSheet = true },
                    onImportSyncedLyrics = { onImportSyncedLyrics(track) },
                    onExportLyrics = { format -> onExportLyrics(track, format) },
                    onSeekTo = onSeekTo,
                    onEditLyricLine = { idx, text, ts -> onEditLyricLine(track, idx, text, ts) },
                    onDeleteLyricLine = { idx -> onDeleteLyricLine(track, idx) },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                )
            }
        }

        // Quick Tools Row (Favorite, Sleep Timer, Playback Speed) + Playback Controls Footer
        Column(modifier = Modifier.fillMaxWidth()) {
            val sleepActive = playback.sleepTimerRemainingSec != null || playback.sleepTimerStopAtEndOfTrack
            val speedModified = playback.playbackSpeed != 1.0f

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 4.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier.testTag("player_favorite_btn")
                ) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = if (isFavorite) "Retirer des favoris" else "Ajouter aux favoris",
                        tint = if (isFavorite) OstCoral else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(Modifier.width(8.dp))

                Surface(
                    color = if (sleepActive) VinylAmber.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .heightIn(min = 38.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .clickable { showSleepTimerDialog = true }
                        .testTag("player_sleep_timer_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Bedtime,
                            contentDescription = "Minuteur de sommeil",
                            tint = if (sleepActive) VinylAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        val remainingSec = playback.sleepTimerRemainingSec
                        val timerLabel = when {
                            remainingSec != null -> formatCountdownSec(remainingSec)
                            playback.sleepTimerStopAtEndOfTrack -> "Fin piste"
                            else -> "Minuteur"
                        }
                        Text(
                            text = timerLabel,
                            style = MaterialTheme.typography.labelMedium,
                            fontFamily = if (remainingSec != null) JetBrainsMonoFamily else MaterialTheme.typography.labelMedium.fontFamily,
                            color = if (sleepActive) VinylAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = if (sleepActive) FontWeight.SemiBold else FontWeight.Medium
                        )
                    }
                }

                Spacer(Modifier.width(8.dp))

                Surface(
                    color = if (speedModified) VinylAmber.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .heightIn(min = 38.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .clickable { showSpeedDialog = true }
                        .testTag("player_speed_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Speed,
                            contentDescription = "Vitesse de lecture",
                            tint = if (speedModified) VinylAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "${playback.playbackSpeed}×",
                            style = MaterialTheme.typography.labelMedium,
                            fontFamily = JetBrainsMonoFamily,
                            color = if (speedModified) VinylAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = if (speedModified) FontWeight.SemiBold else FontWeight.Medium
                        )
                    }
                }
            }

            PlayerSeekSection(
                progressFlow = progressFlow,
                fallbackPositionMs = playback.positionMs,
                fallbackDurationMs = playback.durationMs,
                onSeekTo = onSeekTo
            )

            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onToggleShuffle, modifier = Modifier.testTag("player_shuffle_btn")) {
                    Icon(
                        Icons.Rounded.Shuffle,
                        contentDescription = if (playback.shuffleEnabled) "Lecture aléatoire activée" else "Lecture dans l'ordre",
                        tint = if (playback.shuffleEnabled) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(onClick = onSkipPrevious, modifier = Modifier.testTag("player_prev_btn")) {
                    Icon(
                        Icons.Rounded.SkipPrevious,
                        contentDescription = "Précédent",
                        modifier = Modifier.size(28.dp)
                    )
                }
                IconButton(
                    onClick = onSeekBack10s,
                    modifier = Modifier.testTag("player_seek_back_10s_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Replay10,
                        contentDescription = "Reculer de 10 secondes",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(24.dp)
                    )
                }
                IconButton(
                    onClick = onTogglePlayPause,
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                        .testTag("player_play_pause_btn")
                ) {
                    Icon(
                        imageVector = if (playback.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (playback.isPlaying) "Pause" else "Lecture",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(30.dp)
                    )
                }
                IconButton(
                    onClick = onSeekForward10s,
                    modifier = Modifier.testTag("player_seek_forward_10s_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Forward10,
                        contentDescription = "Avancer de 10 secondes",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(24.dp)
                    )
                }
                IconButton(onClick = onSkipNext, modifier = Modifier.testTag("player_next_btn")) {
                    Icon(
                        Icons.Rounded.SkipNext,
                        contentDescription = "Suivant",
                        modifier = Modifier.size(28.dp)
                    )
                }
                val repeatDesc = when (playback.repeatMode) {
                    Player.REPEAT_MODE_ONE -> "Répéter une chanson"
                    Player.REPEAT_MODE_ALL -> "Répéter tout"
                    else -> "Lecture continue"
                }
                IconButton(onClick = onCycleRepeat, modifier = Modifier.testTag("player_repeat_btn")) {
                    Icon(
                        imageVector = if (playback.repeatMode == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                        contentDescription = repeatDesc,
                        tint = if (playback.repeatMode != Player.REPEAT_MODE_OFF) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }

    if (showLyricsStyleSheet) {
        ModalBottomSheet(
            onDismissRequest = { showLyricsStyleSheet = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Apparence des paroles karaoké",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                LyricsAppearanceEditor(
                    config = lyricsAppearance,
                    onUpdate = onUpdateLyricsAppearance,
                    showLivePreview = true,
                    testTagPrefix = "player_style"
                )
                Spacer(Modifier.height(14.dp))
            }
        }
    }

    if (showSleepTimerDialog) {
        val sleepActive = playback.sleepTimerRemainingSec != null || playback.sleepTimerStopAtEndOfTrack
        AlertDialog(
            onDismissRequest = { showSleepTimerDialog = false },
            title = { Text("Minuteur de sommeil") },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sleep_timer_dialog")
                ) {
                    listOf(15, 30, 45, 60).forEach { mins ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    onSetSleepTimerMinutes(mins)
                                    showSleepTimerDialog = false
                                }
                                .testTag("sleep_timer_option_$mins")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.Bedtime, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(10.dp))
                                Text("$mins minutes", style = MaterialTheme.typography.titleMedium)
                            }
                        }
                    }
                    Surface(
                        color = if (playback.sleepTimerStopAtEndOfTrack) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                onSetSleepTimerEndOfTrack()
                                showSleepTimerDialog = false
                            }
                            .testTag("sleep_timer_option_end_of_track")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Fin du morceau", style = MaterialTheme.typography.titleMedium)
                            if (playback.sleepTimerStopAtEndOfTrack) {
                                Icon(Icons.Rounded.Check, contentDescription = "Sélectionné", tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                    if (sleepActive) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    onCancelSleepTimer()
                                    showSleepTimerDialog = false
                                }
                                .testTag("sleep_timer_option_cancel")
                        ) {
                            Text(
                                text = "Désactiver le minuteur",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showSleepTimerDialog = false }) { Text("Fermer") }
            }
        )
    }

    if (showSpeedDialog) {
        val speeds = listOf(0.75f, 1.0f, 1.15f, 1.25f, 1.5f)
        AlertDialog(
            onDismissRequest = { showSpeedDialog = false },
            title = { Text("Vitesse de lecture") },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("playback_speed_dialog")
                ) {
                    speeds.forEach { speed ->
                        val selected = playback.playbackSpeed == speed
                        Surface(
                            color = if (selected) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    onSetPlaybackSpeed(speed)
                                    showSpeedDialog = false
                                }
                                .testTag("speed_option_${(speed * 100).toInt()}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = if (speed == 1.0f) "1.0× (Normale)" else "${speed}×",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontFamily = JetBrainsMonoFamily,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                )
                                if (selected) {
                                    Icon(Icons.Rounded.Check, contentDescription = "Sélectionné", tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showSpeedDialog = false }) { Text("Fermer") }
            }
        )
    }
}

@Composable
private fun PlayerSeekSection(
    progressFlow: StateFlow<PlaybackProgressState>?,
    fallbackPositionMs: Long,
    fallbackDurationMs: Long,
    onSeekTo: (Long) -> Unit
) {
    val progressState = if (progressFlow != null) {
        progressFlow.collectAsStateWithLifecycle().value
    } else {
        PlaybackProgressState(
            positionMs = fallbackPositionMs,
            durationMs = fallbackDurationMs
        )
    }
    val pos = progressState.positionMs
    val rawDur = progressState.durationMs.takeIf { it > 0L } ?: fallbackDurationMs
    val dur = rawDur.coerceAtLeast(1L)

    Slider(
        value = pos.coerceIn(0L, dur).toFloat(),
        onValueChange = { onSeekTo(it.toLong()) },
        valueRange = 0f..dur.toFloat(),
        modifier = Modifier.testTag("player_seek_slider")
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            formatDurationMs(pos),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            formatDurationMs(rawDur),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun PlayerKaraokeLyricsPane(
    track: TrackEntity,
    lines: List<LrcLine>,
    progressFlow: StateFlow<PlaybackProgressState>?,
    fallbackPositionMs: Long,
    fallbackActiveIndex: Int,
    lyricsAppearance: LyricsAppearanceConfig,
    showExportFormatMenu: Boolean,
    onToggleExportFormatMenu: (Boolean) -> Unit,
    onOpenLyricsStyle: () -> Unit,
    onImportSyncedLyrics: () -> Unit,
    onExportLyrics: (LyricsFormat) -> Unit,
    onSeekTo: (Long) -> Unit,
    onEditLyricLine: (Int, String, Long) -> Unit = { _, _, _ -> },
    onDeleteLyricLine: (Int) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val progressState = if (progressFlow != null) {
        progressFlow.collectAsStateWithLifecycle().value
    } else {
        PlaybackProgressState(
            positionMs = fallbackPositionMs,
            activeLyricIndex = fallbackActiveIndex
        )
    }
    val activeIdx = progressState.activeLyricIndex
    val currentPosMs = progressState.positionMs
    val listState = rememberLazyListState()
    var editingLineIndex by remember(track.id) { mutableStateOf<Int?>(null) }

    LaunchedEffect(activeIdx) {
        if (activeIdx >= 0 && lines.isNotEmpty()) {
            listState.animateScrollToItem((activeIdx - 2).coerceAtLeast(0))
        }
    }

    Column(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = onOpenLyricsStyle,
                shape = RoundedCornerShape(999.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier.testTag("player_lyrics_style_btn")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Tune,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text("Style", style = MaterialTheme.typography.labelLarge)
            }
            OutlinedButton(
                onClick = onImportSyncedLyrics,
                shape = RoundedCornerShape(999.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier.testTag("player_import_lyrics_btn")
            ) {
                Icon(
                    imageVector = Icons.Rounded.UploadFile,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text("Importer", style = MaterialTheme.typography.labelLarge)
            }
            if (lines.isNotEmpty()) {
                Box {
                    OutlinedButton(
                        onClick = { onToggleExportFormatMenu(true) },
                        shape = RoundedCornerShape(999.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("player_export_lrc_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Exporter", style = MaterialTheme.typography.labelLarge)
                    }
                    DropdownMenu(
                        expanded = showExportFormatMenu,
                        onDismissRequest = { onToggleExportFormatMenu(false) }
                    ) {
                        LyricsFormat.entries.forEach { format ->
                            DropdownMenuItem(
                                text = { Text(format.labelFr) },
                                onClick = {
                                    onToggleExportFormatMenu(false)
                                    onExportLyrics(format)
                                },
                                modifier = Modifier.testTag("export_format_${format.extension}")
                            )
                        }
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            if (lines.isNotEmpty()) {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(vertical = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("synced_lyrics_list")
                ) {
                    itemsIndexed(
                        items = lines,
                        key = { idx, line -> "${idx}_${line.timestampMs}" },
                        contentType = { _, _ -> "lyric_line" }
                    ) { index, line ->
                        val isActive = index == activeIdx
                        val isPast = activeIdx >= 0 && index < activeIdx
                        val nextTs = lines.getOrNull(index + 1)?.timestampMs
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SmoothKaraokeLyricLine(
                                line = line,
                                nextLineTimestampMs = nextTs,
                                positionMs = if (isActive) currentPosMs else 0L,
                                isActive = isActive,
                                isPast = isPast,
                                appearance = lyricsAppearance,
                                onClick = { onSeekTo(line.timestampMs) },
                                onLongClick = { editingLineIndex = index },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("lyric_line_$index")
                            )
                            if (isActive) {
                                IconButton(
                                    onClick = { editingLineIndex = index },
                                    modifier = Modifier.testTag("lyric_line_edit_btn_$index")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Edit,
                                        contentDescription = "Modifier cette ligne",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        Icons.Rounded.Lyrics,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(44.dp)
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "Aucune parole synchronisée",
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Seules les paroles horodatées sont affichées pour le karaoké (.lrc, .srt, .vtt, .ttml, .csv, .txt).",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(14.dp))
                    OutlinedButton(
                        onClick = onImportSyncedLyrics,
                        modifier = Modifier.testTag("player_empty_import_lyrics_btn")
                    ) {
                        Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Importer un fichier synchronisé")
                    }
                }
            }
        }
    }

    val editIdx = editingLineIndex
    if (editIdx != null && editIdx in lines.indices) {
        val targetLine = lines[editIdx]
        QuickEditLyricLineDialog(
            initialText = targetLine.text,
            initialTimestampMs = targetLine.timestampMs,
            onDismiss = { editingLineIndex = null },
            onSave = { newText, newTs ->
                editingLineIndex = null
                onEditLyricLine(editIdx, newText, newTs)
            },
            onDelete = {
                editingLineIndex = null
                onDeleteLyricLine(editIdx)
            }
        )
    }
}

@Composable
private fun QuickEditLyricLineDialog(
    initialText: String,
    initialTimestampMs: Long,
    onDismiss: () -> Unit,
    onSave: (String, Long) -> Unit,
    onDelete: () -> Unit
) {
    var text by remember(initialText) { mutableStateOf(initialText) }
    var timestampMs by remember(initialTimestampMs) { mutableLongStateOf(initialTimestampMs.coerceAtLeast(0L)) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Modifier la ligne") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("quick_edit_lyric_dialog")
            ) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Texte de la ligne") },
                    singleLine = false,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("quick_edit_lyric_input")
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Temps : ${formatLyricTimestampMs(timestampMs)}",
                        style = MaterialTheme.typography.labelLarge,
                        fontFamily = JetBrainsMonoFamily,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(-500L to "-0.5s", -100L to "-0.1s", 100L to "+0.1s", 500L to "+0.5s").forEach { (delta, label) ->
                            OutlinedButton(
                                onClick = { timestampMs = (timestampMs + delta).coerceAtLeast(0L) },
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("quick_edit_nudge_$delta")
                            ) {
                                Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(text, timestampMs) },
                enabled = text.isNotBlank(),
                modifier = Modifier.testTag("quick_edit_lyric_save_btn")
            ) {
                Text("Enregistrer")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("quick_edit_lyric_delete_btn")
                ) {
                    Text("Supprimer", color = MaterialTheme.colorScheme.error)
                }
                TextButton(onClick = onDismiss) {
                    Text("Annuler")
                }
            }
        }
    )
}

private fun formatLyricTimestampMs(ms: Long): String {
    val safe = ms.coerceAtLeast(0L)
    val totalSec = safe / 1000L
    val min = totalSec / 60L
    val sec = totalSec % 60L
    val centi = (safe % 1000L) / 10L
    return "%02d:%02d.%02d".format(min, sec, centi)
}

private fun formatCountdownSec(totalSec: Int): String {
    val s = totalSec.coerceAtLeast(0)
    val min = s / 60
    val sec = s % 60
    return "%02d:%02d".format(min, sec)
}

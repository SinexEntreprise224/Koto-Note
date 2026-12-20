package com.example.ui.screens

import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Subject
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.material.icons.rounded.Close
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
import androidx.compose.ui.draw.shadow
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
/** Style karaoké unique : lisible, centré, surbrillance progressive mot à mot. */
private val KaraokeLyricsStyle = LyricsAppearanceConfig(fontSizeSp = 22f, lineSpacingMultiplier = 1.4f)

@Composable
fun PlayerScreen(
    playback: PlaybackUiState,
    progressFlow: StateFlow<PlaybackProgressState>? = null,
    isFavorite: Boolean = false,
    selectedTab: Int? = null,
    onSelectTab: (Int) -> Unit = {},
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
    upNext: List<com.example.player.UpNextEntry> = emptyList(),
    onPlayUpNext: (com.example.player.UpNextEntry) -> Unit = {},
    onRemoveUpNext: (com.example.player.UpNextEntry) -> Unit = {},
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

    val coverAccent = com.example.ui.theme.rememberCoverAccent(track?.artworkLocalPath, track?.artworkRemoteUrl)
    val ambience by androidx.compose.animation.animateColorAsState(
        targetValue = coverAccent ?: MaterialTheme.colorScheme.primary,
        animationSpec = androidx.compose.animation.core.tween(700),
        label = "player_ambience"
    )

    var showSleepTimerDialog by remember { mutableStateOf(false) }
    var showSpeedDialog by remember { mutableStateOf(false) }
    var showExportFormatMenu by remember { mutableStateOf(false) }

    val white = androidx.compose.ui.graphics.Color.White
    val darkBase = androidx.compose.ui.graphics.Color(0xFF07080B)
    val accentSoft = androidx.compose.ui.graphics.lerp(ambience, white, 0.55f)
    var panel by remember {
        mutableStateOf(
            when (selectedTab ?: 0) {
                1 -> PlayerPanel.LYRICS
                2 -> PlayerPanel.KARAOKE
                else -> PlayerPanel.COVER
            }
        )
    }
    val isKaraoke = panel == PlayerPanel.KARAOKE
    var showMoreMenu by remember { mutableStateOf(false) }
    val baseScheme = MaterialTheme.colorScheme
    // Comme Downtify : la vue « Lecture en cours » est toujours sombre, quel que soit le thème de l'app.
    MaterialTheme(
        colorScheme = baseScheme.copy(
            background = darkBase,
            surface = darkBase,
            onBackground = white,
            onSurface = white,
            onSurfaceVariant = white.copy(alpha = 0.65f),
            surfaceVariant = white.copy(alpha = 0.10f),
            surfaceContainerHighest = white.copy(alpha = 0.12f),
            outline = white.copy(alpha = 0.20f)
        )
    ) {
    Box(modifier = modifier.fillMaxSize().background(darkBase)) {
        PlayerBackdrop(track = track, tint = ambience, karaoke = isKaraoke)
        if (track == null) {
            Column(modifier = Modifier.fillMaxSize().padding(20.dp)) {
                PlayerCircleButton(onClick = onBack, tag = "player_back_btn", description = "Fermer le lecteur") {
                    Icon(Icons.Rounded.KeyboardArrowDown, null, tint = white, modifier = Modifier.size(26.dp))
                }
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        "Sélectionnez un morceau dans la bibliothèque pour lancer la lecture hors ligne.",
                        color = white.copy(alpha = 0.7f),
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
        val landscape = androidx.compose.ui.platform.LocalConfiguration.current.orientation ==
            android.content.res.Configuration.ORIENTATION_LANDSCAPE
        // En paysage, le panneau de droite ne montre jamais « pochette seule » : la pochette est déjà à gauche.
        val shownPanel = if (landscape && panel == PlayerPanel.COVER) PlayerPanel.LYRICS else panel
        val playerPills: @Composable (Boolean) -> Unit = { compact ->
                Row(
                    modifier = if (compact) Modifier else Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = if (compact) Arrangement.spacedBy(6.dp) else Arrangement.SpaceBetween
                ) {
                    listOf(
                        Triple(PlayerPanel.LYRICS, Icons.Rounded.Subject, "Paroles"),
                        Triple(PlayerPanel.KARAOKE, Icons.Rounded.Mic, "Karaoké"),
                        Triple(PlayerPanel.EQUALIZER, Icons.Rounded.Tune, "Égaliseur")
                    ).forEach { (target, icon, label) ->
                        val selected = panel == target
                        Row(
                            modifier = Modifier
                                .height(40.dp)
                                .clip(CircleShape)
                                .background(if (selected) white else white.copy(alpha = 0.12f))
                                .clickable {
                                    panel = if (selected) PlayerPanel.COVER else target
                                    onSelectTab(
                                        when (panel) {
                                            PlayerPanel.LYRICS -> 1
                                            PlayerPanel.KARAOKE -> 2
                                            else -> 0
                                        }
                                    )
                                }
                                .padding(horizontal = 11.dp)
                                .testTag(
                                    when (target) {
                                        PlayerPanel.LYRICS -> "player_tab_1"
                                        PlayerPanel.KARAOKE -> "player_panel_karaoke"
                                        else -> "player_panel_equalizer"
                                    }
                                ),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                icon,
                                contentDescription = label,
                                tint = if (selected) androidx.compose.ui.graphics.Color(0xFF0B0C0E) else white,
                                modifier = Modifier.size(18.dp)
                            )
                            if (selected && !compact) {
                                Text(
                                    label,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = androidx.compose.ui.graphics.Color(0xFF0B0C0E),
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
        }
        val headerBlock: @Composable ColumnScope.() -> Unit = {
            // En-tête : chevron rond, « Lecture en cours » + contexte, menu ⋯
            Row(
                modifier = Modifier.fillMaxWidth().height(48.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                PlayerCircleButton(onClick = onBack, tag = "player_back_btn", description = "Fermer le lecteur") {
                    Icon(Icons.Rounded.KeyboardArrowDown, null, tint = white, modifier = Modifier.size(26.dp))
                }
                if (isKaraoke || landscape) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (!landscape) com.example.ui.components.TrackCoverArt(track = track, size = 40.dp, cornerRadius = 9.dp)
                        Column {
                            Text(track.title, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = white, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(track.artist, fontSize = 13.sp, color = white.copy(alpha = 0.70f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                } else Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        "LECTURE EN COURS",
                        fontSize = 11.sp,
                        letterSpacing = 1.1.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = white.copy(alpha = 0.55f)
                    )
                    Text(
                        track.album.ifBlank { track.animeTitle ?: track.ostWorkTitle ?: "Bibliothèque" },
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = white,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (landscape) playerPills(true)
                Box {
                    IconButton(onClick = { showMoreMenu = true }, modifier = Modifier.size(40.dp).testTag("player_more_btn")) {
                        Icon(Icons.Rounded.MoreHoriz, contentDescription = "Plus", tint = white, modifier = Modifier.size(22.dp))
                    }
                    androidx.compose.material3.DropdownMenu(expanded = showMoreMenu, onDismissRequest = { showMoreMenu = false }) {
                        androidx.compose.material3.DropdownMenuItem(
                            text = { Text("Détails") },
                            leadingIcon = { Icon(Icons.Rounded.Info, null) },
                            onClick = { showMoreMenu = false; panel = PlayerPanel.DETAILS; onSelectTab(0) },
                            modifier = Modifier.testTag("player_details_btn")
                        )
                        androidx.compose.material3.DropdownMenuItem(
                            text = { Text("Minuteur de sommeil") },
                            leadingIcon = { Icon(Icons.Rounded.Bedtime, null) },
                            onClick = { showMoreMenu = false; showSleepTimerDialog = true },
                            modifier = Modifier.testTag("player_sleep_timer_btn")
                        )
                        androidx.compose.material3.DropdownMenuItem(
                            text = { Text("Vitesse de lecture") },
                            leadingIcon = { Icon(Icons.Rounded.Speed, null) },
                            onClick = { showMoreMenu = false; showSpeedDialog = true },
                            modifier = Modifier.testTag("player_speed_btn")
                        )
                        androidx.compose.material3.DropdownMenuItem(
                            text = { Text("Reculer de 10 secondes") },
                            leadingIcon = { Icon(Icons.Rounded.Replay10, null) },
                            onClick = { onSeekBack10s() },
                            modifier = Modifier.testTag("player_seek_back_10s_btn")
                        )
                        androidx.compose.material3.DropdownMenuItem(
                            text = { Text("Avancer de 10 secondes") },
                            leadingIcon = { Icon(Icons.Rounded.Forward10, null) },
                            onClick = { onSeekForward10s() },
                            modifier = Modifier.testTag("player_seek_forward_10s_btn")
                        )
                        androidx.compose.material3.DropdownMenuItem(
                            text = { Text("À suivre") },
                            leadingIcon = { Icon(Icons.AutoMirrored.Rounded.QueueMusic, null) },
                            onClick = { showMoreMenu = false; panel = PlayerPanel.QUEUE; onSelectTab(0) },
                            modifier = Modifier.testTag("player_queue_btn")
                        )
                        androidx.compose.material3.DropdownMenuItem(
                            text = { Text("Modifier les infos") },
                            leadingIcon = { Icon(Icons.Rounded.Edit, null) },
                            onClick = { showMoreMenu = false; onOpenIdentify() },
                            modifier = Modifier.testTag("player_edit_track_btn")
                        )
                    }
                }
            }

        }
        val bodyBlock: @Composable ColumnScope.() -> Unit = {
            // Corps : pochette, paroles ou détails (comme les panneaux de Downtify)
            when {
                shownPanel == PlayerPanel.LYRICS || shownPanel == PlayerPanel.KARAOKE -> {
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
                        lyricsAppearance = (if (isKaraoke) KaraokeStageStyle else KaraokeLyricsStyle).let { if (landscape) it.copy(fontSizeSp = it.fontSizeSp * 0.72f) else it },
                        compact = landscape,
                        karaoke = isKaraoke,
                        showExportFormatMenu = showExportFormatMenu,
                        onToggleExportFormatMenu = { showExportFormatMenu = it },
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

                shownPanel == PlayerPanel.QUEUE -> {
                    PlayerQueuePanel(
                        items = upNext,
                        current = track,
                        onPlayAt = onPlayUpNext,
                        onRemove = onRemoveUpNext,
                        onOpenFullQueue = onOpenQueue,
                        modifier = Modifier.weight(1f).fillMaxWidth()
                    )
                }

                shownPanel == PlayerPanel.EQUALIZER -> {
                    PlayerEqualizerPanel(
                        accent = accentSoft,
                        modifier = Modifier.weight(1f).fillMaxWidth()
                    )
                }

                shownPanel == PlayerPanel.DETAILS -> {
                    PlayerDetailsPanel(
                        track = track,
                        onOpenIdentify = onOpenIdentify,
                        modifier = Modifier.weight(1f).fillMaxWidth()
                    )
                }

                else -> {
                    val swipeThresholdPx = with(LocalDensity.current) { 78.dp.toPx() }
                    var dragOffsetX by remember(track.id) { mutableFloatStateOf(0f) }
                    val animatedOffsetX by animateFloatAsState(
                        targetValue = dragOffsetX,
                        animationSpec = spring(stiffness = 500f, dampingRatio = 0.78f),
                        label = "cover_swipe_offset"
                    )
                    val coverScale by animateFloatAsState(
                        targetValue = if (playback.isPlaying) 1f else 0.94f,
                        animationSpec = androidx.compose.animation.core.tween(500),
                        label = "cover_scale"
                    )
                    val previewAlpha = (abs(animatedOffsetX) / swipeThresholdPx).coerceIn(0f, 1f)

                    androidx.compose.foundation.layout.BoxWithConstraints(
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
                        contentAlignment = Alignment.Center
                    ) {
                        val coverSize = minOf(maxWidth, maxHeight - 110.dp).coerceAtLeast(140.dp)
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                if (previewAlpha > 0.12f) {
                                    Icon(
                                        imageVector = if (animatedOffsetX < 0f) Icons.Rounded.SkipNext else Icons.Rounded.SkipPrevious,
                                        contentDescription = null,
                                        tint = white.copy(alpha = previewAlpha * 0.9f),
                                        modifier = Modifier
                                            .align(if (animatedOffsetX < 0f) Alignment.CenterEnd else Alignment.CenterStart)
                                            .padding(horizontal = 8.dp)
                                            .size(34.dp)
                                    )
                                }
                                com.example.ui.components.TrackCoverArt(
                                    track = track,
                                    size = coverSize,
                                    cornerRadius = 20.dp,
                                    modifier = Modifier
                                        .offset { IntOffset(animatedOffsetX.roundToInt(), 0) }
                                        .graphicsLayer { scaleX = coverScale; scaleY = coverScale }
                                        .semantics {
                                            contentDescription = if (playback.isPlaying) "Pochette de ${track.title}" else "Pochette de ${track.title} (en pause)"
                                        }
                                        .clip(RoundedCornerShape(20.dp))
                                        .clickable(onClick = onTogglePlayPause)
                                        .testTag("player_cover_artwork")
                                )
                            }
                            Spacer(Modifier.height(18.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Bottom
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = track.title,
                                        fontFamily = com.example.ui.theme.SoraFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 26.sp,
                                        lineHeight = 31.sp,
                                        color = white,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    if (track.artist.isNotBlank()) {
                                        Text(
                                            text = track.artist,
                                            fontSize = 16.sp,
                                            color = white.copy(alpha = 0.70f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .clickable { onOpenArtist(track.artist) }
                                                .testTag("player_artist_link")
                                        )
                                    } else {
                                        Text("Artiste inconnu", fontSize = 16.sp, color = white.copy(alpha = 0.70f))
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
                                            fontSize = 14.sp,
                                            color = accentSoft,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier
                                                .padding(top = 2.dp)
                                                .clip(RoundedCornerShape(6.dp))
                                                .clickable { onOpenWork(workTarget.first, workTarget.second) }
                                                .testTag("player_work_link")
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = onToggleFavorite,
                                    modifier = Modifier.size(44.dp).testTag("player_favorite_btn")
                                ) {
                                    Icon(
                                        imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                        contentDescription = if (isFavorite) "Retirer des favoris" else "Ajouter aux favoris",
                                        tint = if (isFavorite) MaterialTheme.colorScheme.primary else white.copy(alpha = 0.85f),
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

        }
        val footerBlock: @Composable () -> Unit = {
            Column(modifier = Modifier.fillMaxWidth()) {
                PlayerSeekSection(
                    progressFlow = progressFlow,
                    fallbackPositionMs = playback.positionMs,
                    fallbackDurationMs = playback.durationMs,
                    onSeekTo = onSeekTo,
                    fill = accentSoft
                )

                Spacer(Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onToggleShuffle, modifier = Modifier.size(48.dp).testTag("player_shuffle_btn")) {
                        Icon(
                            Icons.Rounded.Shuffle,
                            contentDescription = if (playback.shuffleEnabled) "Lecture aléatoire activée" else "Lecture dans l'ordre",
                            tint = if (playback.shuffleEnabled) MaterialTheme.colorScheme.primary else white.copy(alpha = 0.80f),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    IconButton(onClick = onSkipPrevious, modifier = Modifier.size(52.dp).testTag("player_prev_btn")) {
                        Icon(Icons.Rounded.SkipPrevious, contentDescription = "Précédent", tint = white, modifier = Modifier.size(32.dp))
                    }
                    Box(
                        modifier = Modifier
                            .size(68.dp)
                            .shadow(elevation = 12.dp, shape = CircleShape)
                            .clip(CircleShape)
                            .background(white)
                            .clickable(onClick = onTogglePlayPause)
                            .testTag("player_play_pause_btn"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (playback.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (playback.isPlaying) "Pause" else "Lecture",
                            tint = androidx.compose.ui.graphics.Color(0xFF0B0C0E),
                            modifier = Modifier.size(34.dp)
                        )
                    }
                    IconButton(onClick = onSkipNext, modifier = Modifier.size(52.dp).testTag("player_next_btn")) {
                        Icon(Icons.Rounded.SkipNext, contentDescription = "Suivant", tint = white, modifier = Modifier.size(32.dp))
                    }
                    val repeatDesc = when (playback.repeatMode) {
                        Player.REPEAT_MODE_ONE -> "Répéter une chanson"
                        Player.REPEAT_MODE_ALL -> "Répéter tout"
                        else -> "Lecture continue"
                    }
                    IconButton(onClick = onCycleRepeat, modifier = Modifier.size(48.dp).testTag("player_repeat_btn")) {
                        Icon(
                            imageVector = if (playback.repeatMode == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                            contentDescription = repeatDesc,
                            tint = if (playback.repeatMode != Player.REPEAT_MODE_OFF) MaterialTheme.colorScheme.primary else white.copy(alpha = 0.80f),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

            }
        }
        if (landscape) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 20.dp)
                    .padding(top = 8.dp, bottom = 10.dp)
            ) {
                androidx.compose.foundation.layout.BoxWithConstraints(
                    modifier = Modifier.weight(0.38f).fillMaxHeight().padding(end = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val coverSide = minOf(maxWidth, maxHeight).coerceAtLeast(120.dp)
                    com.example.ui.components.TrackCoverArt(
                        track = track,
                        size = coverSide,
                        cornerRadius = 18.dp,
                        modifier = Modifier
                            .semantics {
                                contentDescription = if (playback.isPlaying) "Pochette de ${track.title}" else "Pochette de ${track.title} (en pause)"
                            }
                            .clip(RoundedCornerShape(18.dp))
                            .clickable(onClick = onTogglePlayPause)
                            .testTag("player_cover_artwork")
                    )
                }
                Column(modifier = Modifier.weight(0.62f).fillMaxHeight()) {
                    headerBlock()
                    bodyBlock()
                    footerBlock()
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 20.dp)
                    .padding(top = 8.dp, bottom = 12.dp)
            ) {
                headerBlock()
                bodyBlock()
                footerBlock()
                Spacer(Modifier.height(12.dp))
                playerPills(false)
            }
        }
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlayerSeekSection(
    progressFlow: StateFlow<PlaybackProgressState>?,
    fallbackPositionMs: Long,
    fallbackDurationMs: Long,
    onSeekTo: (Long) -> Unit,
    fill: androidx.compose.ui.graphics.Color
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
    val white = androidx.compose.ui.graphics.Color.White

    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            formatDurationMs(pos),
            fontSize = 12.sp,
            color = white.copy(alpha = 0.65f),
            modifier = Modifier.width(40.dp)
        )
        Slider(
            value = pos.coerceIn(0L, dur).toFloat(),
            onValueChange = { onSeekTo(it.toLong()) },
            valueRange = 0f..dur.toFloat(),
            thumb = {
                Box(Modifier.size(22.dp).shadow(4.dp, CircleShape).clip(CircleShape).background(fill))
            },
            track = { state ->
                val frac = (state.value / state.valueRange.endInclusive).coerceIn(0f, 1f)
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(CircleShape)
                        .background(white.copy(alpha = 0.20f))
                ) {
                    Box(Modifier.fillMaxWidth(frac).fillMaxHeight().background(fill))
                }
            },
            modifier = Modifier.weight(1f).height(44.dp).testTag("player_seek_slider")
        )
        Text(
            formatDurationMs(rawDur),
            fontSize = 12.sp,
            color = white.copy(alpha = 0.65f),
            textAlign = TextAlign.End,
            modifier = Modifier.width(40.dp)
        )
    }
}

@Composable
private fun PlayerCircleButton(
    onClick: () -> Unit,
    tag: String,
    description: String,
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(androidx.compose.ui.graphics.Color.White.copy(alpha = 0.10f))
            .clickable(onClick = onClick)
            .semantics { contentDescription = description }
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) { content() }
}

@Composable
private fun PlayerExtraChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    label: String?,
    active: Boolean,
    tag: String,
    onClick: () -> Unit
) {
    val tint = if (active) MaterialTheme.colorScheme.primary else androidx.compose.ui.graphics.Color.White.copy(alpha = 0.8f)
    Row(
        modifier = Modifier
            .height(40.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(icon, contentDescription = description, tint = tint, modifier = Modifier.size(22.dp))
        if (label != null) {
            Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = tint, maxLines = 1, softWrap = false)
        }
    }
}

@Composable
private fun PlayerBackdrop(track: TrackEntity?, tint: androidx.compose.ui.graphics.Color, karaoke: Boolean = false) {
    val black = androidx.compose.ui.graphics.Color.Black
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().background(tint.copy(alpha = 0.35f)))
        if (track != null && android.os.Build.VERSION.SDK_INT >= 31) {
            androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize().clipToBounds()) {
                com.example.ui.components.TrackCoverArt(
                    track = track,
                    size = maxOf(maxWidth, maxHeight),
                    cornerRadius = 0.dp,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .graphicsLayer { scaleX = 1.25f; scaleY = 1.25f }
                        .blur(90.dp)
                        .alpha(0.55f)
                )
            }
        }
        Box(
            Modifier.fillMaxSize().background(
                androidx.compose.ui.graphics.Brush.verticalGradient(
                    listOf(black.copy(alpha = 0.25f), black.copy(alpha = 0.45f), black.copy(alpha = 0.80f))
                )
            )
        )
        if (karaoke) {
            // Brume colorée qui dérive lentement derrière les paroles (équivalent du « smoke » de Downtify)
            val t = androidx.compose.animation.core.rememberInfiniteTransition(label = "karaoke_smoke")
            val drift by t.animateFloat(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec = androidx.compose.animation.core.infiniteRepeatable(
                    androidx.compose.animation.core.tween(14000, easing = androidx.compose.animation.core.LinearEasing),
                    androidx.compose.animation.core.RepeatMode.Reverse
                ),
                label = "drift"
            )
            androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                drawCircle(
                    brush = androidx.compose.ui.graphics.Brush.radialGradient(
                        listOf(tint.copy(alpha = 0.55f), androidx.compose.ui.graphics.Color.Transparent),
                        center = androidx.compose.ui.geometry.Offset(w * (0.2f + 0.6f * drift), h * 0.35f),
                        radius = w * 0.9f
                    ),
                    radius = w * 0.9f,
                    center = androidx.compose.ui.geometry.Offset(w * (0.2f + 0.6f * drift), h * 0.35f)
                )
                drawCircle(
                    brush = androidx.compose.ui.graphics.Brush.radialGradient(
                        listOf(tint.copy(alpha = 0.40f), androidx.compose.ui.graphics.Color.Transparent),
                        center = androidx.compose.ui.geometry.Offset(w * (0.9f - 0.6f * drift), h * 0.75f),
                        radius = w * 0.8f
                    ),
                    radius = w * 0.8f,
                    center = androidx.compose.ui.geometry.Offset(w * (0.9f - 0.6f * drift), h * 0.75f)
                )
            }
        }
    }
}

private enum class PlayerPanel { COVER, LYRICS, KARAOKE, QUEUE, DETAILS, EQUALIZER }

/** Mode karaoké : grandes lignes centrées, remplissage mot à mot. */
private val KaraokeStageStyle = LyricsAppearanceConfig(fontSizeSp = 30f, lineSpacingMultiplier = 1.25f)

@Composable
private fun PlayerQueuePanel(
    items: List<com.example.player.UpNextEntry>,
    current: TrackEntity,
    onPlayAt: (com.example.player.UpNextEntry) -> Unit,
    onRemove: (com.example.player.UpNextEntry) -> Unit,
    onOpenFullQueue: () -> Unit,
    modifier: Modifier = Modifier
) {
    val white = androidx.compose.ui.graphics.Color.White
    Column(modifier = modifier.padding(top = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.weight(1f)) {
                Text("À suivre", fontFamily = com.example.ui.theme.SoraFontFamily, fontWeight = FontWeight.Bold, fontSize = 22.sp, color = white)
                val totalMin = items.sumOf { it.track.durationMs } / 60000
                Text("${items.size} morceaux · $totalMin min", fontSize = 13.sp, color = white.copy(alpha = 0.6f), modifier = Modifier.testTag("player_up_next_count"))
            }
            Text(
                "Gérer",
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = white.copy(alpha = 0.85f),
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onOpenFullQueue).padding(8.dp).testTag("player_queue_manage_btn")
            )
        }
        Spacer(Modifier.height(8.dp))
        androidx.compose.foundation.lazy.LazyColumn(modifier = Modifier.fillMaxSize().testTag("player_queue_list")) {
            item(key = "now") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(white.copy(alpha = 0.10f))
                        .padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    com.example.ui.components.TrackCoverArt(track = current, size = 44.dp, cornerRadius = 8.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("EN COURS", fontSize = 10.sp, letterSpacing = 1.sp, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                        Text(current.title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = white, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(current.artist, fontSize = 13.sp, color = white.copy(alpha = 0.6f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            if (items.isEmpty()) {
                item(key = "empty") {
                    Text(
                        "Rien à suivre après ce morceau.",
                        color = white.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxWidth().padding(24.dp).testTag("player_up_next_empty"),
                        textAlign = TextAlign.Center
                    )
                }
            }
            itemsIndexed(items, key = { _, e -> e.windowIndex }) { index, entry ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onPlayAt(entry) }
                        .padding(8.dp)
                        .testTag("player_up_next_row_$index"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    com.example.ui.components.TrackCoverArt(track = entry.track, size = 44.dp, cornerRadius = 8.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(entry.track.title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = white, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(entry.track.artist, fontSize = 13.sp, color = white.copy(alpha = 0.6f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text(formatDurationMs(entry.track.durationMs), fontSize = 12.sp, color = white.copy(alpha = 0.55f))
                    IconButton(onClick = { onRemove(entry) }, modifier = Modifier.size(36.dp).testTag("player_up_next_remove_$index")) {
                        Icon(Icons.Rounded.Close, contentDescription = "Retirer de la liste", tint = white.copy(alpha = 0.6f), modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerEqualizerPanel(accent: androidx.compose.ui.graphics.Color, modifier: Modifier = Modifier) {
    val white = androidx.compose.ui.graphics.Color.White
    val eq by com.example.player.EqualizerEngine.state.collectAsStateWithLifecycle()
    var presetMenu by remember { mutableStateOf(false) }
    Column(
        modifier = modifier.padding(top = 12.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Égaliseur", fontFamily = com.example.ui.theme.SoraFontFamily, fontWeight = FontWeight.Bold, fontSize = 22.sp, color = white)
            Spacer(Modifier.width(10.dp))
            Text(
                "EXPÉRIMENTAL",
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.8.sp,
                color = androidx.compose.ui.graphics.Color(0xFFE8B04B),
                modifier = Modifier
                    .clip(CircleShape)
                    .background(androidx.compose.ui.graphics.Color(0xFFE8B04B).copy(alpha = 0.15f))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            )
            Spacer(Modifier.weight(1f))
            Row(
                modifier = Modifier
                    .height(36.dp)
                    .clip(CircleShape)
                    .background(white.copy(alpha = 0.10f))
                    .clickable(enabled = eq.supported) { com.example.player.EqualizerEngine.setEnabled(!eq.enabled) }
                    .padding(start = 6.dp, end = 12.dp)
                    .testTag("player_eq_switch"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    Modifier.width(40.dp).height(24.dp).clip(CircleShape)
                        .background(if (eq.enabled) accent else white.copy(alpha = 0.2f))
                ) {
                    Box(
                        Modifier
                            .padding(4.dp)
                            .offset(x = if (eq.enabled) 16.dp else 0.dp)
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(white)
                    )
                }
                Text(if (eq.enabled) "Activé" else "Désactivé", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = white)
            }
        }

        if (!eq.supported) {
            Text(
                if (eq.error) "L'égaliseur n'a pas pu démarrer sur cet appareil. Lance un morceau puis réessaie."
                else "Lance un morceau pour activer l'égaliseur.",
                fontSize = 14.sp,
                color = white.copy(alpha = 0.7f)
            )
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box {
                    Row(
                        modifier = Modifier
                            .height(36.dp)
                            .clip(CircleShape)
                            .background(white.copy(alpha = 0.10f))
                            .clickable { presetMenu = true }
                            .padding(horizontal = 14.dp)
                            .testTag("player_eq_preset_btn"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("Préréglage", fontSize = 13.sp, color = white.copy(alpha = 0.55f))
                        Text(
                            eq.presets.getOrNull(eq.preset) ?: "Personnalisé",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = white
                        )
                        Icon(Icons.Rounded.KeyboardArrowDown, null, tint = white.copy(alpha = 0.6f), modifier = Modifier.size(16.dp))
                    }
                    androidx.compose.material3.DropdownMenu(expanded = presetMenu, onDismissRequest = { presetMenu = false }) {
                        eq.presets.forEachIndexed { i, name ->
                            androidx.compose.material3.DropdownMenuItem(
                                text = { Text(name) },
                                onClick = { presetMenu = false; com.example.player.EqualizerEngine.usePreset(i) }
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier
                        .height(36.dp)
                        .clip(CircleShape)
                        .clickable { com.example.player.EqualizerEngine.reset() }
                        .padding(horizontal = 12.dp)
                        .testTag("player_eq_reset_btn"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Rounded.Refresh, null, tint = white.copy(alpha = 0.7f), modifier = Modifier.size(15.dp))
                    Text("Réinitialiser", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = white.copy(alpha = 0.7f))
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(white.copy(alpha = 0.06f))
                    .padding(horizontal = 8.dp, vertical = 14.dp)
                    .alpha(if (eq.enabled) 1f else 0.6f),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                eq.bands.forEachIndexed { i, band ->
                    EqBandSlider(
                        level = band.level,
                        min = eq.minLevel,
                        max = eq.maxLevel,
                        label = band.label,
                        color = accent,
                        onChange = { com.example.player.EqualizerEngine.setBandLevel(i, it) },
                        modifier = Modifier.testTag("player_eq_band_$i")
                    )
                }
            }
        }
    }
}

@Composable
private fun EqBandSlider(
    level: Int,
    min: Int,
    max: Int,
    label: String,
    color: androidx.compose.ui.graphics.Color,
    onChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val white = androidx.compose.ui.graphics.Color.White
    val trackHeight = 190.dp
    val density = LocalDensity.current
    val trackPx = with(density) { trackHeight.toPx() }
    fun levelAt(y: Float): Int {
        val frac = 1f - (y / trackPx).coerceIn(0f, 1f)
        return (min + frac * (max - min)).roundToInt()
    }
    Column(modifier = modifier.width(52.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            "%+.0f".format(level / 100f),
            fontSize = 11.sp,
            color = white.copy(alpha = 0.7f)
        )
        Spacer(Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .height(trackHeight)
                .width(44.dp)
                .pointerInput(min, max) {
                    detectTapGestures { onChange(levelAt(it.y)) }
                }
                .pointerInput(min, max) {
                    detectVerticalDragGestures { change, _ ->
                        onChange(levelAt(change.position.y))
                    }
                },
            contentAlignment = Alignment.TopCenter
        ) {
            val frac = ((level - min).toFloat() / (max - min).toFloat()).coerceIn(0f, 1f)
            Box(Modifier.fillMaxHeight().width(8.dp).clip(CircleShape).background(white.copy(alpha = 0.2f)))
            // remplissage depuis le milieu (0 dB) vers le niveau courant
            val zeroFrac = (-min).toFloat() / (max - min).toFloat()
            val topFrac = 1f - maxOf(frac, zeroFrac)
            val bottomFrac = 1f - minOf(frac, zeroFrac)
            Box(
                Modifier
                    .offset(y = trackHeight * topFrac)
                    .width(8.dp)
                    .height(trackHeight * (bottomFrac - topFrac))
                    .background(color)
            )
            Box(
                Modifier
                    .offset(y = trackHeight * (1f - frac) - 9.dp)
                    .size(18.dp)
                    .shadow(3.dp, CircleShape)
                    .clip(CircleShape)
                    .background(color)
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(label, fontSize = 11.sp, color = white.copy(alpha = 0.65f), maxLines = 1, softWrap = false)
    }
}

@Composable
private fun PlayerDetailsPanel(
    track: TrackEntity,
    onOpenIdentify: () -> Unit,
    modifier: Modifier = Modifier
) {
    val white = androidx.compose.ui.graphics.Color.White
    val completeness = remember(track) { track.computeCompleteness() }
    val rows = buildList {
        add("Titre" to track.title)
        add("Artiste" to track.artist.ifBlank { "—" })
        if (track.album.isNotBlank()) add("Album" to track.album)
        track.animeTitle?.takeIf { it.isNotBlank() }?.let { add("Œuvre" to it) }
        track.ostWorkTitle?.takeIf { it.isNotBlank() }?.let { add("Œuvre" to it) }
        if (track.genre.isNotBlank()) add("Genre" to track.genre)
        add("Format" to buildString {
            append(track.format)
            if (track.bitrateKbps > 0) append(" • ${track.bitrateKbps} kbps")
        })
        add("Durée" to formatDurationMs(track.durationMs))
        if (track.isrc.isNotBlank()) add("ISRC" to track.isrc)
        if (track.identificationExplanation.isNotBlank()) add("Identification" to track.identificationExplanation)
        add("Fichier" to track.filePath)
    }
    Column(
        modifier = modifier
            .padding(top = 16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            "Détails",
            fontFamily = com.example.ui.theme.SoraFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 22.sp,
            color = white
        )
        rows.forEach { (label, value) ->
            Column {
                Text(label.uppercase(), fontSize = 11.sp, letterSpacing = 1.1.sp, fontWeight = FontWeight.SemiBold, color = white.copy(alpha = 0.55f))
                Text(value, fontSize = 15.sp, color = white)
            }
        }
        val compColor = if (completeness.isComplete) ConfidenceMint else WarningGold
        Surface(
            color = compColor.copy(alpha = 0.16f),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onOpenIdentify)
                .testTag("player_completeness_pill")
        ) {
            Text(
                text = "Identification ${completeness.percent}% (${completeness.completedCount}/${completeness.totalCount}) · modifier",
                fontSize = 13.sp,
                color = compColor,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
            )
        }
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
    karaoke: Boolean = false,
    compact: Boolean = false,
    showExportFormatMenu: Boolean,
    onToggleExportFormatMenu: (Boolean) -> Unit,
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
        if (!karaoke && !compact) Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            verticalAlignment = Alignment.CenterVertically
        ) {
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
                            if (karaoke) {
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
                            } else {
                                val lineAlpha by animateFloatAsState(
                                    targetValue = if (isActive) 1f else if (isPast) 0.45f else 0.38f,
                                    animationSpec = androidx.compose.animation.core.tween(300),
                                    label = "lyric_alpha"
                                )
                                Text(
                                    text = line.text,
                                    fontFamily = com.example.ui.theme.SoraFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 24.sp,
                                    lineHeight = 30.sp,
                                    color = androidx.compose.ui.graphics.Color.White.copy(alpha = lineAlpha),
                                    modifier = Modifier
                                        .weight(1f)
                                        .pointerInput(line.timestampMs, index) {
                                            detectTapGestures(
                                                onTap = { onSeekTo(line.timestampMs) },
                                                onLongPress = { editingLineIndex = index }
                                            )
                                        }
                                        .testTag("lyric_line_$index")
                                )
                            }
                            if (isActive && !karaoke) {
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
                    Text(
                        text = "Les lignes suivantes sont décalées du même écart.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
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

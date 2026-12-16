package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOff
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.media3.common.Player
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Scale
import com.example.data.local.PersonalPlaylistEntity
import com.example.data.local.TrackEntity
import com.example.data.local.computeCompleteness
import com.example.data.lyrics.SyncedLyricsCodec
import com.example.domain.model.ConfidenceStatus
import com.example.domain.model.IdentificationCompleteness
import com.example.domain.model.IdentificationFilter
import com.example.domain.model.ProfileCompleteness
import com.example.domain.model.RecognitionMode
import com.example.domain.model.ScrollPositionState
import com.example.domain.model.SortOption
import com.example.domain.model.WorkCategory
import com.example.ui.theme.ConfidenceMint
import com.example.ui.theme.OstCoral
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.VinylAmber
import com.example.ui.theme.WarningGold
import java.io.File

@Composable
fun rememberPersistedLazyListState(
    scrollKey: String,
    savedPositions: Map<String, ScrollPositionState>,
    itemCount: Int,
    onSaveScroll: (String, Int, Int) -> Unit
): LazyListState {
    val saved = savedPositions[scrollKey] ?: ScrollPositionState()
    val state = rememberLazyListState(
        initialFirstVisibleItemIndex = saved.index,
        initialFirstVisibleItemScrollOffset = saved.offset
    )
    var restoredForKey by remember(scrollKey) { mutableStateOf(false) }
    LaunchedEffect(scrollKey, itemCount, saved) {
        if (!restoredForKey && itemCount > 0) {
            if (saved.index > 0 || saved.offset > 0) {
                val targetIdx = saved.index.coerceIn(0, (itemCount - 1).coerceAtLeast(0))
                state.scrollToItem(targetIdx, saved.offset)
            }
            restoredForKey = true
        }
    }
    val latestOnSave by rememberUpdatedState(onSaveScroll)
    LaunchedEffect(state, scrollKey) {
        snapshotFlow {
            state.isScrollInProgress to (state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset)
        }.collect { (inProgress, pos) ->
            if (!inProgress && restoredForKey) {
                latestOnSave(scrollKey, pos.first, pos.second)
            }
        }
    }
    DisposableEffect(state, scrollKey) {
        onDispose {
            if (restoredForKey) {
                latestOnSave(scrollKey, state.firstVisibleItemIndex, state.firstVisibleItemScrollOffset)
            }
        }
    }
    return state
}

@Composable
fun rememberPersistedLazyGridState(
    scrollKey: String,
    savedPositions: Map<String, ScrollPositionState>,
    itemCount: Int,
    onSaveScroll: (String, Int, Int) -> Unit
): LazyGridState {
    val saved = savedPositions[scrollKey] ?: ScrollPositionState()
    val state = rememberLazyGridState(
        initialFirstVisibleItemIndex = saved.index,
        initialFirstVisibleItemScrollOffset = saved.offset
    )
    var restoredForKey by remember(scrollKey) { mutableStateOf(false) }
    LaunchedEffect(scrollKey, itemCount, saved) {
        if (!restoredForKey && itemCount > 0) {
            if (saved.index > 0 || saved.offset > 0) {
                val targetIdx = saved.index.coerceIn(0, (itemCount - 1).coerceAtLeast(0))
                state.scrollToItem(targetIdx, saved.offset)
            }
            restoredForKey = true
        }
    }
    val latestOnSave by rememberUpdatedState(onSaveScroll)
    LaunchedEffect(state, scrollKey) {
        snapshotFlow {
            state.isScrollInProgress to (state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset)
        }.collect { (inProgress, pos) ->
            if (!inProgress && restoredForKey) {
                latestOnSave(scrollKey, pos.first, pos.second)
            }
        }
    }
    DisposableEffect(state, scrollKey) {
        onDispose {
            if (restoredForKey) {
                latestOnSave(scrollKey, state.firstVisibleItemIndex, state.firstVisibleItemScrollOffset)
            }
        }
    }
    return state
}

@Composable
fun rememberPersistedScrollState(
    scrollKey: String,
    savedPositions: Map<String, ScrollPositionState>,
    onSaveScroll: (String, Int, Int) -> Unit
): ScrollState {
    val saved = savedPositions[scrollKey] ?: ScrollPositionState()
    val state = rememberScrollState(initial = saved.offset)
    var restoredForKey by remember(scrollKey) { mutableStateOf(false) }
    LaunchedEffect(scrollKey, saved.offset, state.maxValue) {
        if (!restoredForKey && (saved.offset == 0 || state.maxValue > 0)) {
            if (saved.offset > 0) {
                state.scrollTo(saved.offset.coerceAtMost(state.maxValue))
            }
            restoredForKey = true
        }
    }
    val latestOnSave by rememberUpdatedState(onSaveScroll)
    LaunchedEffect(state, scrollKey) {
        snapshotFlow { state.isScrollInProgress to state.value }
            .collect { (inProgress, value) ->
                if (!inProgress && restoredForKey) {
                    latestOnSave(scrollKey, 0, value)
                }
            }
    }
    DisposableEffect(state, scrollKey) {
        onDispose {
            if (restoredForKey) {
                latestOnSave(scrollKey, 0, state.value)
            }
        }
    }
    return state
}

fun formatDurationMs(ms: Long): String {
    if (ms <= 0L) return "0:00"
    val totalSec = ms / 1000L
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return "%d:%02d".format(min, sec)
}

fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return "0 o"
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1.0) "%.1f Mo".format(mb) else "${bytes / 1024L} Ko"
}

private val STORAGE_EMULATED_REGEX = Regex("^/storage/emulated/\\d+")
private val SDCARD_REGEX = Regex("^/sdcard")

fun formatDisplayFolderPath(rawPath: String): String {
    val clean = rawPath.trim().trimEnd('/')
    if (clean.isEmpty() || clean == "/") return "/Stockage interne"
    val normalized = clean
        .replace(STORAGE_EMULATED_REGEX, "/Stockage interne")
        .replace(SDCARD_REGEX, "/Stockage interne")
    return if (normalized.startsWith("/")) normalized else "/Stockage interne/$normalized"
}

fun folderDisplayName(rawPath: String): String {
    val formatted = formatDisplayFolderPath(rawPath).trimEnd('/')
    if (formatted == "/Stockage interne") return "Stockage interne"
    return formatted.substringAfterLast('/').ifBlank { "Stockage interne" }
}

@Composable
fun OneUiCategoryTabs(
    tabs: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    testTagPrefix: String = "oneui_tab"
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(22.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        tabs.forEachIndexed { index, label ->
            val selected = index == selectedIndex
            Text(
                text = label,
                fontSize = if (selected) 21.sp else 16.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onSelect(index) }
                    .padding(vertical = 4.dp)
                    .testTag("${testTagPrefix}_$index")
            )
        }
    }
}

@Composable
fun OneUiContentSheet(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
        modifier = modifier.fillMaxSize()
    ) {
        Column(modifier = Modifier.fillMaxSize(), content = content)
    }
}

@Composable
fun FolderTileIcon(
    sampleTrack: TrackEntity?,
    size: Dp = 52.dp,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val targetPx = with(LocalDensity.current) { size.roundToPx().coerceAtLeast(48) }
    val localPath = sampleTrack?.artworkLocalPath?.takeIf { it.isNotBlank() }
    val remoteUrl = sampleTrack?.artworkRemoteUrl?.takeIf { it.isNotBlank() }
    val artData: Any? = remember(localPath, remoteUrl) {
        localPath?.let { File(it) } ?: remoteUrl
    }
    var imageFailed by remember(artData) { mutableStateOf(false) }
    val imageRequest = remember(artData, targetPx, context) {
        artData?.let { data ->
            ImageRequest.Builder(context)
                .data(data)
                .size(targetPx)
                .scale(Scale.FILL)
                .crossfade(false)
                .build()
        }
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        contentAlignment = Alignment.Center
    ) {
        if (imageRequest != null && !imageFailed) {
            AsyncImage(
                model = imageRequest,
                contentDescription = "Aperçu du dossier",
                contentScale = ContentScale.Crop,
                onError = { imageFailed = true },
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(3.dp)
                    .size(18.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(Color.Black.copy(alpha = 0.72f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Folder,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(12.dp)
                )
            }
        } else {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = Color(0xFFD1D1D6),
                    modifier = Modifier
                        .size(size * 0.44f)
                        .padding(end = 4.dp, bottom = 3.dp)
                )
                Icon(
                    imageVector = Icons.Rounded.Folder,
                    contentDescription = null,
                    tint = Color(0xFF8E8E93),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(7.dp)
                        .size(14.dp)
                )
            }
        }
    }
}

@Composable
fun AlphabetIndexBar(
    letters: List<Char>,
    onLetterSelected: (Char) -> Unit,
    modifier: Modifier = Modifier
) {
    if (letters.isEmpty()) return
    var barHeightPx by remember { mutableIntStateOf(1) }

    Column(
        modifier = modifier
            .width(22.dp)
            .padding(vertical = 8.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
            .onSizeChanged { barHeightPx = it.height.coerceAtLeast(1) }
            .pointerInput(letters) {
                detectVerticalDragGestures { change, _ ->
                    change.consume()
                    val idx = ((change.position.y / barHeightPx.toFloat()) * letters.size)
                        .toInt()
                        .coerceIn(0, letters.lastIndex)
                    onLetterSelected(letters[idx])
                }
            }
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceEvenly
    ) {
        letters.forEach { ch ->
            Text(
                text = ch.toString(),
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .clickable { onLetterSelected(ch) }
                    .padding(horizontal = 3.dp, vertical = 1.dp)
            )
        }
    }
}

@Composable
fun ScrollToTopButton(
    visible: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f),
            shape = CircleShape,
            shadowElevation = 6.dp,
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .clickable(onClick = onClick)
                .testTag("scroll_to_top_btn")
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowUp,
                    contentDescription = "Remonter en haut",
                    tint = Color.White
                )
            }
        }
    }
}

fun sortTracksByOption(tracks: List<TrackEntity>, option: SortOption): List<TrackEntity> = when (option) {
    SortOption.A_TO_Z -> tracks.sortedBy { it.title.lowercase() }
    SortOption.Z_TO_A -> tracks.sortedByDescending { it.title.lowercase() }
    SortOption.RECENT_FIRST -> tracks.sortedWith(
        compareByDescending<TrackEntity> { it.dateModifiedSec }
            .thenByDescending { it.addedAt }
            .thenByDescending { it.id }
    )
}

fun TrackEntity.matchesIdentificationFilter(filter: IdentificationFilter): Boolean {
    if (filter == IdentificationFilter.ALL) return true
    val comp = computeCompleteness()
    return when (filter) {
        IdentificationFilter.ALL -> true
        IdentificationFilter.COMPLETE -> comp.isComplete
        IdentificationFilter.PARTIAL -> !comp.isComplete && comp.completedCount >= 2
        IdentificationFilter.FAR_FROM_COMPLETE -> comp.completedCount <= 1
    }
}

fun matchesProfileIdentificationFilter(
    completeness: ProfileCompleteness,
    tracks: List<TrackEntity>,
    filter: IdentificationFilter
): Boolean {
    if (filter == IdentificationFilter.ALL) return true
    if (tracks.isEmpty()) {
        return when (filter) {
            IdentificationFilter.ALL -> true
            IdentificationFilter.COMPLETE -> completeness.isComplete
            IdentificationFilter.PARTIAL -> !completeness.isComplete && completeness.completedCount >= 1
            IdentificationFilter.FAR_FROM_COMPLETE -> completeness.completedCount == 0
        }
    }
    val allTracksComplete = tracks.all { it.computeCompleteness().isComplete }
    val avgTrackPercent = tracks.sumOf { it.computeCompleteness().percent } / tracks.size.toDouble()
    val combinedPercent = (completeness.percent + avgTrackPercent) / 2.0
    return when (filter) {
        IdentificationFilter.ALL -> true
        IdentificationFilter.COMPLETE -> completeness.isComplete && allTracksComplete
        IdentificationFilter.FAR_FROM_COMPLETE -> !(completeness.isComplete && allTracksComplete) && combinedPercent < 40.0
        IdentificationFilter.PARTIAL -> !(completeness.isComplete && allTracksComplete) && combinedPercent >= 40.0
    }
}

@Composable
fun IdentificationFilterBar(
    selectedFilter: IdentificationFilter,
    onSelectFilter: (IdentificationFilter) -> Unit,
    modifier: Modifier = Modifier,
    testTagPrefix: String = "id_filter"
) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items(IdentificationFilter.entries) { filter ->
            FilterChip(
                selected = selectedFilter == filter,
                onClick = { onSelectFilter(filter) },
                label = { Text(filter.labelFr) },
                modifier = Modifier.testTag("${testTagPrefix}_${filter.name.lowercase()}")
            )
        }
    }
}

@Composable
fun SortMenuPill(
    currentOption: SortOption,
    prefixText: String? = null,
    onSelectOption: (SortOption) -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .clickable { expanded = true }
                .padding(horizontal = 6.dp, vertical = 6.dp)
                .testTag(testTag),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.Sort,
                contentDescription = "Trier",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = if (!prefixText.isNullOrBlank()) "$prefixText • ${currentOption.shortLabelFr}" else currentOption.shortLabelFr,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Icon(
                imageVector = Icons.Rounded.ArrowDropDown,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            SortOption.entries.forEach { option ->
                val selected = option == currentOption
                DropdownMenuItem(
                    text = {
                        Text(
                            text = option.labelFr,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                    },
                    trailingIcon = {
                        if (selected) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "Sélectionné",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    },
                    onClick = {
                        expanded = false
                        onSelectOption(option)
                    },
                    modifier = Modifier.testTag("${testTag}_${option.name.lowercase()}")
                )
            }
        }
    }
}

@Composable
fun TrackCoverArt(
    track: TrackEntity,
    size: Dp = 52.dp,
    cornerRadius: Dp = 12.dp,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val targetPx = with(LocalDensity.current) { size.roundToPx().coerceAtLeast(48) }
    val localPath = track.artworkLocalPath?.takeIf { it.isNotBlank() }
    val remoteUrl = track.artworkRemoteUrl?.takeIf { it.isNotBlank() }
    val artData: Any? = remember(localPath, remoteUrl) {
        localPath?.let { File(it) } ?: remoteUrl
    }
    var imageFailed by remember(artData) { mutableStateOf(false) }
    val imageRequest = remember(artData, targetPx, context) {
        artData?.let { data ->
            ImageRequest.Builder(context)
                .data(data)
                .size(targetPx)
                .scale(Scale.FILL)
                .crossfade(false)
                .build()
        }
    }
    val gradient = when (track.recognitionMode) {
        RecognitionMode.ANIME -> listOf(Color(0xFF14283D), Color(0xFF1E1E26))
        RecognitionMode.CLASSIC_MUSIC -> listOf(Color(0xFF2D2518), Color(0xFF1B1B20))
        RecognitionMode.OST -> listOf(Color(0xFF331B24), Color(0xFF1D1B22))
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(Brush.linearGradient(gradient)),
        contentAlignment = Alignment.Center
    ) {
        if (imageRequest != null && !imageFailed) {
            AsyncImage(
                model = imageRequest,
                contentDescription = "Pochette de ${track.title}",
                contentScale = ContentScale.Crop,
                onError = { imageFailed = true },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                imageVector = when (track.recognitionMode) {
                    RecognitionMode.ANIME -> Icons.Rounded.AutoAwesome
                    RecognitionMode.CLASSIC_MUSIC -> Icons.Rounded.MusicNote
                    RecognitionMode.OST -> Icons.Rounded.Movie
                },
                contentDescription = null,
                tint = Color(0xFFB0B0B8),
                modifier = Modifier.size(size * 0.44f)
            )
        }
    }
}

@Composable
fun ModeBadge(mode: RecognitionMode, modifier: Modifier = Modifier) {
    val (bg, fg) = when (mode) {
        RecognitionMode.ANIME -> StudioCyan.copy(alpha = 0.14f) to StudioCyan
        RecognitionMode.CLASSIC_MUSIC -> VinylAmber.copy(alpha = 0.14f) to VinylAmber
        RecognitionMode.OST -> OstCoral.copy(alpha = 0.14f) to OstCoral
    }
    Surface(
        color = bg,
        shape = RoundedCornerShape(6.dp),
        modifier = modifier
    ) {
        Text(
            text = mode.shortLabel,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@Composable
fun ConfidencePill(status: ConfidenceStatus, score: Int, modifier: Modifier = Modifier) {
    val color = when (status) {
        ConfidenceStatus.CONFIRMED_AUTO, ConfidenceStatus.CONFIRMED_USER -> ConfidenceMint
        ConfidenceStatus.NEEDS_REVIEW -> WarningGold
        ConfidenceStatus.UNIDENTIFIED -> MaterialTheme.colorScheme.error
    }
    Surface(
        color = color.copy(alpha = 0.14f),
        shape = RoundedCornerShape(999.dp),
        modifier = modifier
    ) {
        Text(
            text = "${status.labelFr} • $score%",
            style = MaterialTheme.typography.labelSmall,
            color = color,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CompletenessProgressGauge(
    completeness: IdentificationCompleteness,
    isSearching: Boolean,
    attempts: Int,
    selectedMode: RecognitionMode,
    modifier: Modifier = Modifier
) {
    val accentColor = when {
        completeness.isComplete -> ConfidenceMint
        completeness.completedCount >= 3 -> WarningGold
        else -> MaterialTheme.colorScheme.error
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (completeness.isComplete) ConfidenceMint.copy(alpha = 0.08f)
                else MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.6f)
            )
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Complétude : ${completeness.percent}% (${completeness.completedCount}/${completeness.totalCount})",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (isSearching) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(12.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = "Recherche…",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            } else {
                Text(
                    text = if (completeness.isComplete) "Complet" else "À compléter",
                    style = MaterialTheme.typography.labelSmall,
                    color = accentColor,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        LinearProgressIndicator(
            progress = { completeness.progress },
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(999.dp)),
            color = accentColor,
            trackColor = MaterialTheme.colorScheme.outline
        )

        val criteria = listOf(
            "Image" to completeness.hasArtwork,
            "Artiste" to completeness.hasArtist,
            (if (completeness.hasValidatedType) selectedMode.shortLabel else "Type") to completeness.hasValidatedType,
            "Paroles" to completeness.hasLyrics
        )

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            criteria.forEach { (label, ok) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                        contentDescription = if (ok) "$label validé" else "$label manquant",
                        tint = if (ok) ConfidenceMint else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(12.dp)
                    )
                    Spacer(Modifier.width(3.dp))
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (ok) ConfidenceMint else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
fun TrackListRow(
    track: TrackEntity,
    isPlayingNow: Boolean,
    onPlay: () -> Unit,
    onAddToQueue: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onOpenIdentify: () -> Unit,
    onRemoveFromLibrary: () -> Unit,
    onDeletePermanently: () -> Unit,
    onPickLocalArtwork: (() -> Unit)? = null,
    isFavorite: Boolean = false,
    onToggleFavorite: (() -> Unit)? = null,
    onArtistClick: ((String) -> Unit)? = null,
    onWorkClick: ((String, WorkCategory?) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val bgColor = if (isPlayingNow) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)
    } else {
        Color.Transparent
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(bgColor)
            .clickable(onClick = onPlay)
            .testTag("track_row_${track.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box {
                TrackCoverArt(track = track, size = 48.dp, cornerRadius = 12.dp)
                if (isPlayingNow) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.Black.copy(alpha = 0.5f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = "En lecture",
                            tint = VinylAmber
                        )
                    }
                }
            }

            Spacer(Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (isPlayingNow) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isFavorite) {
                        Icon(
                            imageVector = Icons.Rounded.Favorite,
                            contentDescription = "Dans les favoris",
                            tint = OstCoral,
                            modifier = Modifier
                                .size(14.dp)
                                .testTag("track_fav_indicator_${track.id}")
                        )
                    }
                }
                Spacer(Modifier.height(2.dp))
                val comp = remember(track) { track.computeCompleteness() }
                val folderLeaf = remember(track.folderPath) {
                    track.folderPath.trimEnd('/', '\\').substringAfterLast('/').substringAfterLast('\\')
                }
                val safeAnime = track.animeTitle?.takeIf {
                    it.isNotBlank() && (track.confidenceStatus == ConfidenceStatus.CONFIRMED_USER || !it.equals(folderLeaf, ignoreCase = true))
                }
                val safeOst = track.ostWorkTitle?.takeIf {
                    it.isNotBlank() && (track.confidenceStatus == ConfidenceStatus.CONFIRMED_USER || !it.equals(folderLeaf, ignoreCase = true))
                }
                val workTarget: Pair<String, WorkCategory?>? = when (track.recognitionMode) {
                    RecognitionMode.ANIME -> safeAnime?.let {
                        val suffix = track.animeThemeType?.let { t ->
                            " (${t.labelFr}${track.animeThemeNumber?.let { n -> " $n" } ?: ""})"
                        }.orEmpty()
                        ("$it$suffix" to WorkCategory.ANIME) to it
                    }?.second?.let { workName ->
                        workName to WorkCategory.ANIME
                    }
                    RecognitionMode.OST -> safeOst?.let { ostName ->
                        val cat = when {
                            track.ostWorkType.equals("Film", ignoreCase = true) -> WorkCategory.FILM
                            track.ostWorkType.equals("Série", ignoreCase = true) -> WorkCategory.SERIES
                            else -> null
                        }
                        ostName to cat
                    }
                    RecognitionMode.CLASSIC_MUSIC -> null
                }
                val workLabel = when (track.recognitionMode) {
                    RecognitionMode.ANIME -> safeAnime?.let {
                        val suffix = track.animeThemeType?.let { t ->
                            " (${t.labelFr}${track.animeThemeNumber?.let { n -> " $n" } ?: ""})"
                        }.orEmpty()
                        "$it$suffix"
                    }
                    RecognitionMode.OST -> safeOst
                    RecognitionMode.CLASSIC_MUSIC -> null
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val artistText = track.artist.ifBlank { "Artiste inconnu" }
                    if (track.artist.isNotBlank() && onArtistClick != null) {
                        Text(
                            text = artistText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textDecoration = TextDecoration.Underline,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .clickable { onArtistClick(track.artist) }
                                .weight(1f, fill = false)
                        )
                    } else {
                        Text(
                            text = artistText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                    if (!workLabel.isNullOrBlank()) {
                        Text(
                            text = "•",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (workTarget != null && onWorkClick != null) {
                            Text(
                                text = workLabel,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .clickable { onWorkClick(workTarget.first, workTarget.second) }
                                    .weight(1f, fill = false)
                            )
                        } else {
                            Text(
                                text = workLabel,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(3.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ModeBadge(track.recognitionMode)
                    Text(
                        text = formatDurationMs(track.durationMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (SyncedLyricsCodec.hasValidSyncedTimecodes(track.syncedLyricsLrc)) {
                        Text(
                            text = "LRC",
                            style = MaterialTheme.typography.labelSmall,
                            color = ConfidenceMint
                        )
                    }
                    if (!comp.isComplete) {
                        Text(
                            text = "${comp.percent}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = WarningGold
                        )
                    }
                }
            }

            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.testTag("track_menu_${track.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "Options du morceau",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("Ajouter à la file d'attente") },
                        leadingIcon = { Icon(Icons.AutoMirrored.Rounded.QueueMusic, null) },
                        onClick = {
                            menuExpanded = false
                            onAddToQueue()
                        }
                    )
                    if (onToggleFavorite != null) {
                        DropdownMenuItem(
                            text = { Text(if (isFavorite) "Retirer des favoris" else "Ajouter aux favoris") },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                    contentDescription = null,
                                    tint = if (isFavorite) OstCoral else MaterialTheme.colorScheme.onSurface
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onToggleFavorite()
                            },
                            modifier = Modifier.testTag("track_favorite_${track.id}")
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Ajouter à une playlist") },
                        leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, null) },
                        onClick = {
                            menuExpanded = false
                            onAddToPlaylist()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Identifier / Corriger") },
                        leadingIcon = { Icon(Icons.Rounded.AutoAwesome, null) },
                        onClick = {
                            menuExpanded = false
                            onOpenIdentify()
                        }
                    )
                    if (onPickLocalArtwork != null) {
                        DropdownMenuItem(
                            text = { Text("Changer l'image locale") },
                            leadingIcon = { Icon(Icons.Rounded.Image, null) },
                            onClick = {
                                menuExpanded = false
                                onPickLocalArtwork()
                            }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Retirer de la bibliothèque (garder fichier)") },
                        leadingIcon = { Icon(Icons.Rounded.FolderOff, null) },
                        onClick = {
                            menuExpanded = false
                            onRemoveFromLibrary()
                        }
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                "Supprimer définitivement le fichier",
                                color = MaterialTheme.colorScheme.error
                            )
                        },
                        leadingIcon = {
                            Icon(
                                Icons.Rounded.DeleteForever,
                                null,
                                tint = MaterialTheme.colorScheme.error
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onDeletePermanently()
                        }
                    )
                }
            }
        }
        HorizontalDivider(
            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.65f),
            thickness = 0.5.dp,
            modifier = Modifier.padding(start = 78.dp, end = 16.dp)
        )
    }
}

@Composable
fun MiniPlayerBar(
    track: TrackEntity,
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long,
    onOpenPlayer: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onOpenQueue: () -> Unit,
    onSkipPrevious: (() -> Unit)? = null,
    shuffleEnabled: Boolean = false,
    repeatMode: Int = Player.REPEAT_MODE_OFF,
    onSeekBack10s: (() -> Unit)? = null,
    onSeekForward10s: (() -> Unit)? = null,
    onToggleShuffle: (() -> Unit)? = null,
    onCycleRepeat: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val progress = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f

    val hasUnifiedControls = onSeekBack10s != null || onSeekForward10s != null || onToggleShuffle != null || onCycleRepeat != null

    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(22.dp),
        shadowElevation = 8.dp,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onOpenPlayer)
            .testTag("mini_player_bar")
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = if (hasUnifiedControls) 0.dp else 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TrackCoverArt(track = track, size = 38.dp, cornerRadius = 19.dp)
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = track.artist.ifBlank { track.animeTitle ?: track.ostWorkTitle ?: "Hors ligne" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (!hasUnifiedControls) {
                    if (onSkipPrevious != null) {
                        IconButton(
                            onClick = onSkipPrevious,
                            modifier = Modifier.testTag("mini_player_prev_btn")
                        ) {
                            Icon(
                                Icons.Rounded.SkipPrevious,
                                contentDescription = "Précédent",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    IconButton(
                        onClick = onTogglePlayPause,
                        modifier = Modifier.testTag("mini_player_play_btn")
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Lire",
                            tint = Color.White,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                    IconButton(
                        onClick = onSkipNext,
                        modifier = Modifier.testTag("mini_player_next_btn")
                    ) {
                        Icon(
                            Icons.Rounded.SkipNext,
                            contentDescription = "Suivant",
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                IconButton(
                    onClick = onOpenQueue,
                    modifier = Modifier.testTag("mini_player_queue_btn")
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.QueueMusic,
                        contentDescription = "File d'attente",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            if (hasUnifiedControls) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (onToggleShuffle != null) {
                        IconButton(
                            onClick = onToggleShuffle,
                            modifier = Modifier.testTag("mini_player_shuffle_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shuffle,
                                contentDescription = if (shuffleEnabled) "Lecture aléatoire activée" else "Lecture dans l'ordre",
                                tint = if (shuffleEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    if (onSkipPrevious != null) {
                        IconButton(
                            onClick = onSkipPrevious,
                            modifier = Modifier.testTag("mini_player_prev_btn")
                        ) {
                            Icon(
                                Icons.Rounded.SkipPrevious,
                                contentDescription = "Précédent",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    if (onSeekBack10s != null) {
                        IconButton(
                            onClick = onSeekBack10s,
                            modifier = Modifier.testTag("mini_player_seek_back_10s_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Replay10,
                                contentDescription = "Reculer de 10 secondes",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    IconButton(
                        onClick = onTogglePlayPause,
                        modifier = Modifier.testTag("mini_player_play_btn")
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Lire",
                            tint = Color.White,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                    if (onSeekForward10s != null) {
                        IconButton(
                            onClick = onSeekForward10s,
                            modifier = Modifier.testTag("mini_player_seek_forward_10s_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Forward10,
                                contentDescription = "Avancer de 10 secondes",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    IconButton(
                        onClick = onSkipNext,
                        modifier = Modifier.testTag("mini_player_next_btn")
                    ) {
                        Icon(
                            Icons.Rounded.SkipNext,
                            contentDescription = "Suivant",
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    if (onCycleRepeat != null) {
                        val repeatDesc = when (repeatMode) {
                            Player.REPEAT_MODE_ONE -> "Répéter une chanson"
                            Player.REPEAT_MODE_ALL -> "Répéter tout"
                            else -> "Lecture continue"
                        }
                        IconButton(
                            onClick = onCycleRepeat,
                            modifier = Modifier.testTag("mini_player_repeat_btn")
                        ) {
                            Icon(
                                imageVector = if (repeatMode == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                                contentDescription = repeatDesc,
                                tint = if (repeatMode != Player.REPEAT_MODE_OFF) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp),
                color = MaterialTheme.colorScheme.primary,
                trackColor = Color.Transparent
            )
        }
    }
}

@Composable
fun AddToPlaylistDialog(
    playlists: List<PersonalPlaylistEntity>,
    onSelectPlaylist: (Long) -> Unit,
    onCreateAndAdd: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var newName by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Ajouter à une playlist personnelle") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (playlists.isEmpty()) {
                    Text(
                        "Aucune playlist personnelle pour le moment.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    playlists.forEach { pl ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectPlaylist(pl.id) }
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.Album, null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(10.dp))
                                Text(pl.name, style = MaterialTheme.typography.titleMedium)
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("Nouvelle playlist") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { if (newName.isNotBlank()) onCreateAndAdd(newName) },
                enabled = newName.isNotBlank()
            ) {
                Text("Créer & ajouter")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Fermer") }
        }
    )
}

@Composable
fun ConfirmPermanentDeleteDialog(
    tracks: List<TrackEntity>,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Suppression définitive") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Attention : ${tracks.size} fichier(s) audio vont être supprimés définitivement du stockage sans corbeille intermédiaire.",
                    style = MaterialTheme.typography.bodyLarge
                )
                tracks.take(4).forEach { t ->
                    Text(
                        "• ${t.fileName} (${formatFileSize(t.sizeBytes)})",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (tracks.size > 4) {
                    Text("… et ${tracks.size - 4} autre(s)", style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.testTag("confirm_permanent_delete_btn")
            ) {
                Text("Supprimer définitivement")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Annuler") }
        }
    )
}

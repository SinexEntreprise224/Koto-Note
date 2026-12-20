package com.example.player

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.data.local.TrackEntity
import com.example.data.lyrics.LrcParser
import com.example.domain.model.LrcLine
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

data class PlaybackProgressState(
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val activeLyricIndex: Int = -1
)

data class PlaybackUiState(
    val currentTrack: TrackEntity? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val parsedLrcLines: List<LrcLine> = emptyList(),
    val activeLyricIndex: Int = -1,
    val errorMessage: String? = null,
    val playbackSpeed: Float = 1.0f,
    val sleepTimerRemainingSec: Int? = null,
    val sleepTimerStopAtEndOfTrack: Boolean = false
)

/** Un morceau de la vraie liste de lecture du lecteur ; [windowIndex] sert à y sauter ou à l'en retirer. */
data class UpNextEntry(val windowIndex: Int, val track: TrackEntity)

class PlayerController(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var positionTickerJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var currentTracksById: Map<Long, TrackEntity> = emptyMap()

    private var trackedPlayTrackId: Long? = null
    private var accumulatedTrackPlayMs: Long = 0L
    private var pendingListeningDeltaMs: Long = 0L
    private var currentPlayRecorded: Boolean = false
    private var lastTickWallMs: Long = 0L
    private var lastPersistedPosTickMs: Long = 0L
    private var hasRestoredInitialSession: Boolean = false

    private var desiredShuffleEnabled: Boolean = false
    private var desiredRepeatMode: Int = Player.REPEAT_MODE_OFF
    private var desiredPlaybackSpeed: Float = 1.0f
    private var desiredRestoreTrackId: Long? = null
    private var desiredRestorePositionMs: Long = 0L
    private var restoreTracksPool: List<TrackEntity> = emptyList()

    var onTrackEffectivePlay: ((Long) -> Unit)? = null
    var onTrackListeningProgress: ((Long, Long) -> Unit)? = null
    var onPlaybackStateSnapshotChanged: ((PlaybackUiState) -> Unit)? = null
    var onPersistPlaybackPrefs: ((Boolean, Int, Float, Long?, Long) -> Unit)? = null

    companion object {
        const val LISTENING_FLUSH_INTERVAL_MS = 30_000L
        const val POSITION_PERSIST_INTERVAL_MS = 30_000L
        const val WIDGET_PROGRESS_SYNC_INTERVAL_MS = 10_000L
        const val TICKER_INTERVAL_MS = 33L
        const val SEEK_STEP_MS = 10_000L
    }

    private var lastWidgetSyncWallMs: Long = 0L

    private val _uiState = MutableStateFlow(PlaybackUiState())
    val uiState: StateFlow<PlaybackUiState> = _uiState.asStateFlow()

    private val _upNext = MutableStateFlow<List<UpNextEntry>>(emptyList())

    /** Ce qui va vraiment être lu après le morceau courant, dans l'ordre de lecture (aléatoire et répétition compris). */
    val upNext: StateFlow<List<UpNextEntry>> = _upNext.asStateFlow()

    private fun refreshUpNext(controller: MediaController? = mediaController) {
        val c = controller ?: return
        val timeline = c.currentTimeline
        val current = c.currentMediaItemIndex
        if (timeline.isEmpty || current < 0) {
            _upNext.value = emptyList()
            return
        }
        val repeat = if (c.repeatMode == Player.REPEAT_MODE_ALL) Player.REPEAT_MODE_ALL else Player.REPEAT_MODE_OFF
        val out = ArrayList<UpNextEntry>()
        var idx = timeline.getNextWindowIndex(current, repeat, c.shuffleModeEnabled)
        val window = androidx.media3.common.Timeline.Window()
        while (idx != androidx.media3.common.C.INDEX_UNSET && idx != current && out.size < timeline.windowCount) {
            val id = timeline.getWindow(idx, window).mediaItem.mediaId.toLongOrNull()
            currentTracksById[id]?.let { out += UpNextEntry(idx, it) }
            idx = timeline.getNextWindowIndex(idx, repeat, c.shuffleModeEnabled)
        }
        _upNext.value = out
    }

    fun playUpNext(entry: UpNextEntry) {
        val c = mediaController ?: return
        if (entry.windowIndex !in 0 until c.mediaItemCount) return
        c.seekToDefaultPosition(entry.windowIndex)
        c.play()
    }

    fun removeUpNext(entry: UpNextEntry) {
        val c = mediaController ?: return
        if (entry.windowIndex in 0 until c.mediaItemCount && entry.windowIndex != c.currentMediaItemIndex) {
            c.removeMediaItem(entry.windowIndex)
        }
    }

    private val _progressState = MutableStateFlow(PlaybackProgressState())
    val progressState: StateFlow<PlaybackProgressState> = _progressState.asStateFlow()

    fun connect() {
        if (controllerFuture != null) return
        runCatching {
            val sessionToken = SessionToken(context, ComponentName(context, PlaybackService::class.java))
            val future = MediaController.Builder(context, sessionToken).buildAsync()
            controllerFuture = future
            future.addListener(
                {
                    runCatching {
                        val controller = future.get()
                        mediaController = controller
                        attachListener(controller)
                    }.onFailure { err ->
                        _uiState.update { it.copy(errorMessage = err.localizedMessage) }
                    }
                },
                ContextCompat.getMainExecutor(context)
            )
        }
    }

    suspend fun ensureConnected(timeoutMs: Long = 2_500L): MediaController? {
        mediaController?.let { return it }
        kotlinx.coroutines.withContext(Dispatchers.Main) { connect() }
        val start = System.currentTimeMillis()
        while (System.currentTimeMillis() - start < timeoutMs) {
            mediaController?.let { return it }
            delay(50L)
        }
        return mediaController
    }

    private fun attachListener(controller: MediaController) {
        controller.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (!isPlaying) {
                    flushPendingListeningDuration()
                } else {
                    lastTickWallMs = System.currentTimeMillis()
                }
                _uiState.update { it.copy(isPlaying = isPlaying) }
                onPlaybackStateSnapshotChanged?.invoke(_uiState.value)
                if (isPlaying) startPositionTicker() else stopPositionTicker()
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val trackId = mediaItem?.mediaId?.toLongOrNull()
                val track = trackId?.let { currentTracksById[it] }
                updateCurrentTrackState(track, controller)
                refreshUpNext(controller)
                val naturalEnd = reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO ||
                    reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT
                if (naturalEnd && _uiState.value.sleepTimerStopAtEndOfTrack) {
                    controller.pause()
                    controller.volume = 1f
                    _uiState.update {
                        it.copy(
                            sleepTimerStopAtEndOfTrack = false,
                            sleepTimerRemainingSec = null
                        )
                    }
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                updatePositionOnce(controller)
                if (playbackState == Player.STATE_ENDED && _uiState.value.sleepTimerStopAtEndOfTrack) {
                    controller.pause()
                    controller.volume = 1f
                    _uiState.update {
                        it.copy(
                            sleepTimerStopAtEndOfTrack = false,
                            sleepTimerRemainingSec = null
                        )
                    }
                }
            }

            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int
            ) {
                updatePositionOnce(controller)
                if (reason == Player.DISCONTINUITY_REASON_SEEK) {
                    onPlaybackStateSnapshotChanged?.invoke(_uiState.value)
                }
            }

            override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) {
                refreshUpNext(controller)
            }

            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                refreshUpNext(controller)
                desiredShuffleEnabled = shuffleModeEnabled
                _uiState.update { it.copy(shuffleEnabled = shuffleModeEnabled) }
                emitPersistPlaybackPrefs()
                onPlaybackStateSnapshotChanged?.invoke(_uiState.value)
            }

            override fun onRepeatModeChanged(repeatMode: Int) {
                refreshUpNext(controller)
                desiredRepeatMode = repeatMode
                _uiState.update { it.copy(repeatMode = repeatMode) }
                emitPersistPlaybackPrefs()
                onPlaybackStateSnapshotChanged?.invoke(_uiState.value)
            }

            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                _uiState.update {
                    it.copy(
                        isPlaying = false,
                        errorMessage = "Impossible de lire ce fichier local : ${error.localizedMessage ?: "format ou URI inaccessible"}"
                    )
                }
            }
        })
        controller.shuffleModeEnabled = desiredShuffleEnabled
        controller.repeatMode = desiredRepeatMode
        controller.setPlaybackSpeed(desiredPlaybackSpeed)
        refreshUpNext(controller)
        _uiState.update {
            it.copy(
                shuffleEnabled = desiredShuffleEnabled,
                repeatMode = desiredRepeatMode,
                playbackSpeed = desiredPlaybackSpeed
            )
        }
        applyDeferredSessionRestoreIfIdle(controller)
        updatePositionOnce(controller)
    }

    fun syncModesIfUninitialized(shuffleEnabled: Boolean, repeatMode: Int, playbackSpeed: Float) {
        if (hasRestoredInitialSession || mediaController != null) return
        desiredShuffleEnabled = shuffleEnabled
        desiredRepeatMode = repeatMode
        desiredPlaybackSpeed = playbackSpeed.coerceIn(0.5f, 2.0f)
        _uiState.update {
            it.copy(
                shuffleEnabled = desiredShuffleEnabled,
                repeatMode = desiredRepeatMode,
                playbackSpeed = desiredPlaybackSpeed
            )
        }
    }

    fun restorePersistedPlaybackState(
        tracks: List<TrackEntity>,
        shuffleEnabled: Boolean,
        repeatMode: Int,
        playbackSpeed: Float,
        lastTrackId: Long?,
        lastPositionMs: Long
    ) {
        if (hasRestoredInitialSession) return
        hasRestoredInitialSession = true
        desiredShuffleEnabled = shuffleEnabled
        desiredRepeatMode = repeatMode
        desiredPlaybackSpeed = playbackSpeed.coerceIn(0.5f, 2.0f)
        desiredRestoreTrackId = lastTrackId
        desiredRestorePositionMs = lastPositionMs.coerceAtLeast(0L)
        restoreTracksPool = tracks

        val targetTrack = lastTrackId?.let { id -> tracks.firstOrNull { it.id == id } }
        val lrcLines = LrcParser.parse(targetTrack?.syncedLyricsLrc)
        val activeIdx = LrcParser.findActiveLineIndex(lrcLines, desiredRestorePositionMs)
        val restoredPos = if (targetTrack != null) desiredRestorePositionMs else 0L
        val restoredDur = targetTrack?.durationMs ?: 0L
        _progressState.value = PlaybackProgressState(
            positionMs = restoredPos,
            durationMs = restoredDur,
            activeLyricIndex = activeIdx
        )
        _uiState.update { state ->
            if (state.currentTrack != null) {
                state.copy(
                    shuffleEnabled = desiredShuffleEnabled,
                    repeatMode = desiredRepeatMode,
                    playbackSpeed = desiredPlaybackSpeed
                )
            } else {
                state.copy(
                    currentTrack = targetTrack,
                    positionMs = restoredPos,
                    durationMs = restoredDur,
                    shuffleEnabled = desiredShuffleEnabled,
                    repeatMode = desiredRepeatMode,
                    playbackSpeed = desiredPlaybackSpeed,
                    parsedLrcLines = lrcLines,
                    activeLyricIndex = activeIdx
                )
            }
        }
        mediaController?.let { mc ->
            mc.shuffleModeEnabled = desiredShuffleEnabled
            mc.repeatMode = desiredRepeatMode
            mc.setPlaybackSpeed(desiredPlaybackSpeed)
            applyDeferredSessionRestoreIfIdle(mc)
        }
        onPlaybackStateSnapshotChanged?.invoke(_uiState.value)
    }

    private fun applyDeferredSessionRestoreIfIdle(controller: MediaController) {
        if (controller.currentMediaItem != null) return
        val targetId = desiredRestoreTrackId ?: return
        val pool = restoreTracksPool
        if (pool.isEmpty()) return
        val startIndex = pool.indexOfFirst { it.id == targetId }.takeIf { it >= 0 } ?: return
        currentTracksById = pool.associateBy { it.id }
        val mediaItems = pool.map { toMediaItem(it) }
        val safePos = desiredRestorePositionMs.coerceAtLeast(0L)
        controller.setMediaItems(mediaItems, startIndex, safePos)
        controller.prepare()
        val restoredTrack = pool[startIndex]
        val lrcLines = LrcParser.parse(restoredTrack.syncedLyricsLrc)
        val activeIdx = LrcParser.findActiveLineIndex(lrcLines, safePos)
        _progressState.value = PlaybackProgressState(
            positionMs = safePos,
            durationMs = restoredTrack.durationMs,
            activeLyricIndex = activeIdx
        )
        _uiState.update {
            it.copy(
                currentTrack = restoredTrack,
                positionMs = safePos,
                durationMs = restoredTrack.durationMs,
                parsedLrcLines = lrcLines,
                activeLyricIndex = activeIdx,
                errorMessage = null
            )
        }
        onPlaybackStateSnapshotChanged?.invoke(_uiState.value)
    }

    private fun emitPersistPlaybackPrefs() {
        val state = _uiState.value
        val progress = _progressState.value
        lastPersistedPosTickMs = System.currentTimeMillis()
        onPersistPlaybackPrefs?.invoke(
            state.shuffleEnabled,
            state.repeatMode,
            state.playbackSpeed,
            state.currentTrack?.id,
            progress.positionMs
        )
    }

    fun flushPlaybackPersistence() {
        flushPendingListeningDuration()
        emitPersistPlaybackPrefs()
    }

    fun playTracks(tracks: List<TrackEntity>, startIndex: Int = 0) {
        if (tracks.isEmpty()) return
        connect()
        currentTracksById = tracks.associateBy { it.id }
        val safeIndex = startIndex.coerceIn(0, tracks.lastIndex)
        val controller = mediaController
        val mediaItems = tracks.map { toMediaItem(it) }

        if (controller != null) {
            controller.setMediaItems(mediaItems, safeIndex, 0L)
            controller.prepare()
            controller.play()
            updateCurrentTrackState(tracks[safeIndex], controller)
        } else {
            // Queue action once MediaController finishes connecting
            scope.launch {
                repeat(20) {
                    delay(100)
                    mediaController?.let { mc ->
                        mc.setMediaItems(mediaItems, safeIndex, 0L)
                        mc.prepare()
                        mc.play()
                        updateCurrentTrackState(tracks[safeIndex], mc)
                        return@launch
                    }
                }
            }
        }
    }

    fun updateActiveTrackMetadata(updated: TrackEntity) {
        currentTracksById = currentTracksById + (updated.id to updated)
        refreshUpNext()
        if (_uiState.value.currentTrack?.id == updated.id) {
            val lrcLines = LrcParser.parse(updated.syncedLyricsLrc)
            val activeIdx = LrcParser.findActiveLineIndex(lrcLines, _progressState.value.positionMs)
            _progressState.update { it.copy(activeLyricIndex = activeIdx) }
            _uiState.update {
                it.copy(
                    currentTrack = updated,
                    parsedLrcLines = lrcLines,
                    activeLyricIndex = activeIdx
                )
            }
            onPlaybackStateSnapshotChanged?.invoke(_uiState.value)
        }
    }

    /**
     * Répercute sur le lecteur toute modification de la bibliothèque (identification en arrière-plan, édition,
     * fusion…) : le morceau en cours et la liste « à suivre » affichent toujours les infos à jour.
     */
    fun syncFromLibrary(library: List<TrackEntity>) {
        if (currentTracksById.isEmpty()) return
        var changed = false
        var currentUpdated: TrackEntity? = null
        val currentId = _uiState.value.currentTrack?.id
        for (fresh in library) {
            val known = currentTracksById[fresh.id] ?: continue
            if (known != fresh) {
                currentTracksById = currentTracksById + (fresh.id to fresh)
                changed = true
                if (fresh.id == currentId) currentUpdated = fresh
            }
        }
        if (!changed) return
        currentUpdated?.let { updateActiveTrackMetadata(it) } ?: refreshUpNext()
    }

    fun togglePlayPause() {
        val controller = mediaController ?: return
        if (controller.isPlaying) controller.pause() else controller.play()
    }

    fun pauseForVideo() {
        mediaController?.pause()
    }

    fun seekTo(positionMs: Long) {
        val controller = mediaController ?: return
        controller.seekTo(positionMs.coerceAtLeast(0L))
        updatePositionOnce(controller)
        emitPersistPlaybackPrefs()
        onPlaybackStateSnapshotChanged?.invoke(_uiState.value)
    }

    fun seekBack10s() {
        val controller = mediaController ?: return
        val target = (controller.currentPosition - SEEK_STEP_MS).coerceAtLeast(0L)
        controller.seekTo(target)
        updatePositionOnce(controller)
        emitPersistPlaybackPrefs()
        onPlaybackStateSnapshotChanged?.invoke(_uiState.value)
    }

    fun seekForward10s() {
        val controller = mediaController ?: return
        val rawDur = controller.duration.takeIf { it > 0 } ?: _uiState.value.durationMs
        val target = if (rawDur > 0L) {
            (controller.currentPosition + SEEK_STEP_MS).coerceAtMost(rawDur)
        } else {
            controller.currentPosition + SEEK_STEP_MS
        }
        controller.seekTo(target)
        updatePositionOnce(controller)
        emitPersistPlaybackPrefs()
        onPlaybackStateSnapshotChanged?.invoke(_uiState.value)
    }

    fun skipNext() {
        mediaController?.seekToNextMediaItem()
    }

    fun skipPrevious() {
        val controller = mediaController ?: return
        if (controller.currentPosition > 3500L) {
            controller.seekTo(0L)
        } else {
            controller.seekToPreviousMediaItem()
        }
    }

    fun toggleShuffle() {
        val next = !_uiState.value.shuffleEnabled
        desiredShuffleEnabled = next
        _uiState.update { it.copy(shuffleEnabled = next) }
        mediaController?.shuffleModeEnabled = next
        emitPersistPlaybackPrefs()
        onPlaybackStateSnapshotChanged?.invoke(_uiState.value)
    }

    fun cycleRepeatMode() {
        val next = when (_uiState.value.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
        desiredRepeatMode = next
        _uiState.update { it.copy(repeatMode = next) }
        mediaController?.repeatMode = next
        emitPersistPlaybackPrefs()
        onPlaybackStateSnapshotChanged?.invoke(_uiState.value)
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun setPlaybackSpeed(speed: Float) {
        val safeSpeed = speed.coerceIn(0.5f, 2.0f)
        desiredPlaybackSpeed = safeSpeed
        mediaController?.setPlaybackSpeed(safeSpeed)
        _uiState.update { it.copy(playbackSpeed = safeSpeed) }
        emitPersistPlaybackPrefs()
    }

    fun setSleepTimerMinutes(minutes: Int) {
        val totalSec = (minutes * 60).coerceAtLeast(1)
        sleepTimerJob?.cancel()
        mediaController?.volume = 1f
        _uiState.update {
            it.copy(
                sleepTimerRemainingSec = totalSec,
                sleepTimerStopAtEndOfTrack = false
            )
        }
        sleepTimerJob = scope.launch {
            var remaining = totalSec
            while (remaining > 0 && isActive) {
                delay(1000L)
                remaining--
                _uiState.update { it.copy(sleepTimerRemainingSec = remaining) }
                val ctrl = mediaController
                if (ctrl != null && ctrl.isPlaying) {
                    when (remaining) {
                        3 -> ctrl.volume = 0.75f
                        2 -> ctrl.volume = 0.45f
                        1 -> ctrl.volume = 0.2f
                    }
                }
            }
            if (isActive) {
                mediaController?.let { ctrl ->
                    ctrl.pause()
                    ctrl.volume = 1f
                }
                _uiState.update {
                    it.copy(
                        sleepTimerRemainingSec = null,
                        sleepTimerStopAtEndOfTrack = false
                    )
                }
            }
        }
    }

    fun setSleepTimerEndOfTrack() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        mediaController?.volume = 1f
        _uiState.update {
            it.copy(
                sleepTimerRemainingSec = null,
                sleepTimerStopAtEndOfTrack = true
            )
        }
    }

    fun cancelSleepTimer() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        mediaController?.volume = 1f
        _uiState.update {
            it.copy(
                sleepTimerRemainingSec = null,
                sleepTimerStopAtEndOfTrack = false
            )
        }
    }

    private fun resetTrackListeningSession(trackId: Long?) {
        flushPendingListeningDuration()
        trackedPlayTrackId = trackId
        accumulatedTrackPlayMs = 0L
        pendingListeningDeltaMs = 0L
        currentPlayRecorded = false
        lastTickWallMs = System.currentTimeMillis()
    }

    private fun flushPendingListeningDuration() {
        val tid = trackedPlayTrackId ?: return
        val delta = pendingListeningDeltaMs
        if (delta >= 1_000L) {
            pendingListeningDeltaMs = 0L
            onTrackListeningProgress?.invoke(tid, delta)
        }
    }

    private fun updateCurrentTrackState(track: TrackEntity?, controller: MediaController) {
        if (trackedPlayTrackId != track?.id) {
            resetTrackListeningSession(track?.id)
        }
        val lrcLines = LrcParser.parse(track?.syncedLyricsLrc)
        val pos = controller.currentPosition.coerceAtLeast(0L)
        val dur = controller.duration.takeIf { it > 0 } ?: track?.durationMs ?: 0L
        val activeIdx = LrcParser.findActiveLineIndex(lrcLines, pos)
        _progressState.value = PlaybackProgressState(
            positionMs = pos,
            durationMs = dur,
            activeLyricIndex = activeIdx
        )
        _uiState.update {
            it.copy(
                currentTrack = track,
                durationMs = dur,
                positionMs = pos,
                parsedLrcLines = lrcLines,
                activeLyricIndex = activeIdx,
                errorMessage = null
            )
        }
        onPlaybackStateSnapshotChanged?.invoke(_uiState.value)
        emitPersistPlaybackPrefs()
    }

    private fun startPositionTicker() {
        positionTickerJob?.cancel()
        lastTickWallMs = System.currentTimeMillis()
        lastPersistedPosTickMs = lastTickWallMs
        positionTickerJob = scope.launch {
            while (isActive) {
                mediaController?.let { ctrl ->
                    updatePositionOnce(ctrl)
                    if (ctrl.isPlaying) {
                        val now = System.currentTimeMillis()
                        val elapsed = (now - lastTickWallMs).coerceIn(0L, 1_500L)
                        lastTickWallMs = now
                        val activeTrack = _uiState.value.currentTrack
                        if (activeTrack != null && elapsed > 0L) {
                            if (trackedPlayTrackId != activeTrack.id) {
                                resetTrackListeningSession(activeTrack.id)
                            }
                            accumulatedTrackPlayMs += elapsed
                            pendingListeningDeltaMs += elapsed
                            val dur = _progressState.value.durationMs.takeIf { it > 0L } ?: activeTrack.durationMs
                            val thresholdMs = if (dur > 0L) {
                                minOf(30_000L, (dur * 0.5).toLong().coerceAtLeast(5_000L))
                            } else {
                                15_000L
                            }
                            if (!currentPlayRecorded && accumulatedTrackPlayMs >= thresholdMs) {
                                currentPlayRecorded = true
                                onTrackEffectivePlay?.invoke(activeTrack.id)
                            }
                            if (pendingListeningDeltaMs >= LISTENING_FLUSH_INTERVAL_MS) {
                                flushPendingListeningDuration()
                            }
                        }
                        if (now - lastPersistedPosTickMs >= POSITION_PERSIST_INTERVAL_MS) {
                            emitPersistPlaybackPrefs()
                        }
                        if (now - lastWidgetSyncWallMs >= WIDGET_PROGRESS_SYNC_INTERVAL_MS) {
                            lastWidgetSyncWallMs = now
                            val prog = _progressState.value
                            onPlaybackStateSnapshotChanged?.invoke(
                                _uiState.value.copy(
                                    positionMs = prog.positionMs,
                                    durationMs = prog.durationMs.takeIf { it > 0L } ?: _uiState.value.durationMs
                                )
                            )
                        }
                    }
                }
                delay(TICKER_INTERVAL_MS)
            }
        }
    }

    private fun stopPositionTicker() {
        flushPendingListeningDuration()
        emitPersistPlaybackPrefs()
        onPlaybackStateSnapshotChanged?.invoke(_uiState.value)
        positionTickerJob?.cancel()
        positionTickerJob = null
    }

    private fun updatePositionOnce(controller: MediaController) {
        val pos = controller.currentPosition.coerceAtLeast(0L)
        val dur = controller.duration.takeIf { it > 0 } ?: _uiState.value.currentTrack?.durationMs ?: 0L
        val lines = _uiState.value.parsedLrcLines
        val activeIdx = LrcParser.findActiveLineIndex(lines, pos)
        val prev = _progressState.value
        if (prev.positionMs != pos || prev.durationMs != dur || prev.activeLyricIndex != activeIdx) {
            _progressState.value = PlaybackProgressState(
                positionMs = pos,
                durationMs = dur,
                activeLyricIndex = activeIdx
            )
        }
    }

    private fun toMediaItem(track: TrackEntity): MediaItem {
        val artUri = track.artworkLocalPath?.takeIf { it.isNotBlank() }?.let { path ->
            Uri.fromFile(File(path))
        }
        val metadata = MediaMetadata.Builder()
            .setTitle(track.title)
            .setArtist(track.artist.ifBlank { track.animeTitle ?: track.ostWorkTitle ?: "Artiste inconnu" })
            .setArtworkUri(artUri)
            .build()
        return MediaItem.Builder()
            .setMediaId(track.id.toString())
            .setUri(Uri.parse(track.contentUri))
            .setMediaMetadata(metadata)
            .build()
    }

    fun release() {
        flushPendingListeningDuration()
        stopPositionTicker()
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        mediaController?.volume = 1f
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        mediaController = null
    }
}

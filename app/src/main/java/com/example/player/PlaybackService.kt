package com.example.player

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.example.KotoNoteApp
import com.example.MainActivity
import com.example.R
import com.example.ui.screens.LockScreenPlayerActivity
import com.example.widget.WidgetSyncManager
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class PlaybackService : MediaSessionService() {

    companion object {
        const val ACTION_TOGGLE_SHUFFLE = "com.example.kotonote.ACTION_TOGGLE_SHUFFLE"
        const val ACTION_CYCLE_REPEAT = "com.example.kotonote.ACTION_CYCLE_REPEAT"
        const val ACTION_SEEK_BACK_10S = "com.example.kotonote.ACTION_SEEK_BACK_10S"
        const val ACTION_SEEK_FORWARD_10S = "com.example.kotonote.ACTION_SEEK_FORWARD_10S"
        private const val SEEK_STEP_MS = 10_000L
    }

    private var mediaSession: MediaSession? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var lockScreenPlayerEnabled: Boolean = true

    private var screenOffReceiverRegistered = false
    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != Intent.ACTION_SCREEN_OFF) return
            val player = mediaSession?.player ?: return
            if (lockScreenPlayerEnabled && player.isPlaying && player.mediaItemCount > 0) {
                val lockIntent = Intent(this@PlaybackService, LockScreenPlayerActivity::class.java).apply {
                    addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_SINGLE_TOP or
                            Intent.FLAG_ACTIVITY_NO_USER_ACTION
                    )
                }
                runCatching { startActivity(lockIntent) }
            }
        }
    }

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setSeekBackIncrementMs(SEEK_STEP_MS)
            .setSeekForwardIncrementMs(SEEK_STEP_MS)
            .build()

        // Égaliseur : suit la session audio d'ExoPlayer
        EqualizerEngine.attach(applicationContext, player.audioSessionId)
        player.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                EqualizerEngine.attach(applicationContext, audioSessionId)
            }
        })

        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val callback = object : MediaSession.Callback {
            override fun onConnect(
                session: MediaSession,
                controller: MediaSession.ControllerInfo
            ): MediaSession.ConnectionResult {
                val sessionCommands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()
                    .add(SessionCommand(ACTION_TOGGLE_SHUFFLE, Bundle.EMPTY))
                    .add(SessionCommand(ACTION_CYCLE_REPEAT, Bundle.EMPTY))
                    .add(SessionCommand(ACTION_SEEK_BACK_10S, Bundle.EMPTY))
                    .add(SessionCommand(ACTION_SEEK_FORWARD_10S, Bundle.EMPTY))
                    .build()
                return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                    .setAvailableSessionCommands(sessionCommands)
                    .setCustomLayout(buildNotificationCustomButtons(session.player))
                    .build()
            }

            override fun onCustomCommand(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
                customCommand: SessionCommand,
                args: Bundle
            ): ListenableFuture<SessionResult> {
                val activePlayer = session.player
                when (customCommand.customAction) {
                    ACTION_TOGGLE_SHUFFLE -> {
                        activePlayer.shuffleModeEnabled = !activePlayer.shuffleModeEnabled
                    }
                    ACTION_CYCLE_REPEAT -> {
                        activePlayer.repeatMode = when (activePlayer.repeatMode) {
                            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                            else -> Player.REPEAT_MODE_OFF
                        }
                    }
                    ACTION_SEEK_BACK_10S -> {
                        val target = (activePlayer.currentPosition - SEEK_STEP_MS).coerceAtLeast(0L)
                        activePlayer.seekTo(target)
                    }
                    ACTION_SEEK_FORWARD_10S -> {
                        val dur = activePlayer.duration
                        val target = if (dur > 0L) {
                            (activePlayer.currentPosition + SEEK_STEP_MS).coerceAtMost(dur)
                        } else {
                            activePlayer.currentPosition + SEEK_STEP_MS
                        }
                        activePlayer.seekTo(target)
                    }
                    else -> return super.onCustomCommand(session, controller, customCommand, args)
                }
                refreshNotificationCustomLayout(activePlayer)
                syncWidgetFromPlayer(activePlayer)
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            }
        }

        val session = MediaSession.Builder(this, player)
            .setSessionActivity(pendingIntent)
            .setCallback(callback)
            .setCustomLayout(buildNotificationCustomButtons(player))
            .build()
        mediaSession = session

        setMediaNotificationProvider(DefaultMediaNotificationProvider(this))

        player.addListener(object : Player.Listener {
            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                refreshNotificationCustomLayout(player)
                syncWidgetFromPlayer(player)
            }

            override fun onRepeatModeChanged(repeatMode: Int) {
                refreshNotificationCustomLayout(player)
                syncWidgetFromPlayer(player)
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                syncWidgetFromPlayer(player)
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                syncWidgetFromPlayer(player)
            }

            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int
            ) {
                if (reason == Player.DISCONTINUITY_REASON_SEEK) {
                    syncWidgetFromPlayer(player)
                }
            }
        })

        runCatching {
            val app = application as? KotoNoteApp
            if (app != null) {
                serviceScope.launch {
                    app.sleepDataStore.configFlow.collect { cfg ->
                        lockScreenPlayerEnabled = cfg.lockScreenPlayerEnabled
                    }
                }
            }
        }

        runCatching {
            ContextCompat.registerReceiver(
                this,
                screenOffReceiver,
                IntentFilter(Intent.ACTION_SCREEN_OFF),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            screenOffReceiverRegistered = true
        }
    }

    @OptIn(UnstableApi::class)
    private fun refreshNotificationCustomLayout(player: Player) {
        mediaSession?.setCustomLayout(buildNotificationCustomButtons(player))
    }

    @OptIn(UnstableApi::class)
    fun buildNotificationCustomButtons(player: Player): List<CommandButton> {
        val shuffleEnabled = player.shuffleModeEnabled
        val shuffleBtn = CommandButton.Builder()
            .setSessionCommand(SessionCommand(ACTION_TOGGLE_SHUFFLE, Bundle.EMPTY))
            .setIconResId(if (shuffleEnabled) R.drawable.ic_notif_shuffle_on else R.drawable.ic_notif_shuffle_off)
            .setDisplayName(getString(if (shuffleEnabled) R.string.playback_shuffle_on else R.string.playback_shuffle_off))
            .setEnabled(true)
            .build()

        val (repeatIcon, repeatLabelRes) = when (player.repeatMode) {
            Player.REPEAT_MODE_ONE -> R.drawable.ic_notif_repeat_one to R.string.playback_repeat_one
            Player.REPEAT_MODE_ALL -> R.drawable.ic_notif_repeat_all to R.string.playback_repeat_all
            else -> R.drawable.ic_notif_repeat_off to R.string.playback_repeat_off
        }
        val repeatBtn = CommandButton.Builder()
            .setSessionCommand(SessionCommand(ACTION_CYCLE_REPEAT, Bundle.EMPTY))
            .setIconResId(repeatIcon)
            .setDisplayName(getString(repeatLabelRes))
            .setEnabled(true)
            .build()

        val back10Btn = CommandButton.Builder()
            .setSessionCommand(SessionCommand(ACTION_SEEK_BACK_10S, Bundle.EMPTY))
            .setIconResId(R.drawable.ic_widget_replay_10)
            .setDisplayName(getString(R.string.playback_seek_back_10s))
            .setEnabled(true)
            .build()

        val forward10Btn = CommandButton.Builder()
            .setSessionCommand(SessionCommand(ACTION_SEEK_FORWARD_10S, Bundle.EMPTY))
            .setIconResId(R.drawable.ic_widget_forward_10)
            .setDisplayName(getString(R.string.playback_seek_forward_10s))
            .setEnabled(true)
            .build()

        return listOf(shuffleBtn, repeatBtn, back10Btn, forward10Btn)
    }

    private fun syncWidgetFromPlayer(player: Player) {
        val item = player.currentMediaItem
        val trackId = item?.mediaId?.toLongOrNull()
        val meta = item?.mediaMetadata
        val title = meta?.title?.toString()
        val artist = meta?.artist?.toString()
        val artPath = meta?.artworkUri?.path
        val isPlaying = player.isPlaying
        val shuffleEnabled = player.shuffleModeEnabled
        val repeatMode = player.repeatMode
        val positionMs = player.currentPosition.coerceAtLeast(0L)
        val durationMs = player.duration.coerceAtLeast(0L)

        serviceScope.launch {
            runCatching {
                WidgetSyncManager.syncFromService(
                    context = this@PlaybackService,
                    trackId = trackId,
                    fallbackTitle = title,
                    fallbackArtist = artist,
                    fallbackArtPath = artPath,
                    isPlaying = isPlaying,
                    shuffleEnabled = shuffleEnabled,
                    repeatMode = repeatMode,
                    positionMs = positionMs,
                    durationMs = durationMs
                )
            }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0 ||
            player.playbackState == Player.STATE_ENDED
        ) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        if (screenOffReceiverRegistered) {
            runCatching { unregisterReceiver(screenOffReceiver) }
            screenOffReceiverRegistered = false
        }
        serviceScope.cancel()
        EqualizerEngine.release()
        mediaSession?.run {
            player.release()
            release()
            mediaSession = null
        }
        super.onDestroy()
    }
}

package com.example.audio

import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.SimpleBasePlayer
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.example.MainActivity
import com.example.R
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import java.io.File

@OptIn(UnstableApi::class)
class VozLibroPlaybackService : MediaSessionService(), PlaybackServiceController {

    private var mediaSession: MediaSession? = null
    private var exoPlayer: ExoPlayer? = null
    private var ttsBridgePlayer: TtsMediaSessionPlayer? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var isUsingExoPlayer = false
    private var lastChapterSequenceToken = -1L

    private val positionPollRunnable = object : Runnable {
        override fun run() {
            val player = exoPlayer
            if (isUsingExoPlayer && player != null) {
                val duration = player.duration.takeIf { it > 0L && it != C.TIME_UNSET } ?: 0L
                val pos = player.currentPosition.coerceAtLeast(0L)
                PlaybackCoordinator.delegate?.onOfflinePositionUpdate(
                    positionMs = pos,
                    durationMs = duration,
                    isPlaying = player.isPlaying
                )
                if (player.isPlaying) {
                    mainHandler.postDelayed(this, POSITION_POLL_INTERVAL_MS)
                }
            }
        }
    }

    private val exoListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (!isUsingExoPlayer) return
            mainHandler.removeCallbacks(positionPollRunnable)
            val player = exoPlayer ?: return
            val duration = player.duration.takeIf { it > 0L && it != C.TIME_UNSET } ?: 0L
            PlaybackCoordinator.delegate?.onOfflinePositionUpdate(
                positionMs = player.currentPosition.coerceAtLeast(0L),
                durationMs = duration,
                isPlaying = isPlaying
            )
            if (isPlaying) {
                mainHandler.postDelayed(positionPollRunnable, POSITION_POLL_INTERVAL_MS)
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (!isUsingExoPlayer) return
            val player = exoPlayer ?: return
            val duration = player.duration.takeIf { it > 0L && it != C.TIME_UNSET } ?: 0L
            PlaybackCoordinator.delegate?.onOfflinePositionUpdate(
                positionMs = player.currentPosition.coerceAtLeast(0L),
                durationMs = duration,
                isPlaying = player.isPlaying
            )
            if (playbackState == Player.STATE_ENDED) {
                mainHandler.removeCallbacks(positionPollRunnable)
                PlaybackCoordinator.delegate?.onOfflineAudioEnded()
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            Log.e(TAG, "ExoPlayer offline playback error", error)
            mainHandler.removeCallbacks(positionPollRunnable)
            PlaybackCoordinator.delegate?.onOfflinePlaybackError(
                error.localizedMessage ?: getString(R.string.tts_error_playback)
            )
        }
    }

    override fun onCreate() {
        super.onCreate()
        val speechAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
            .build()

        val exo = ExoPlayer.Builder(this)
            .setAudioAttributes(speechAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setSeekBackIncrementMs(SEEK_INCREMENT_MS)
            .setSeekForwardIncrementMs(SEEK_INCREMENT_MS)
            .build()
        exo.addListener(exoListener)
        exoPlayer = exo

        val bridge = TtsMediaSessionPlayer(Looper.getMainLooper())
        ttsBridgePlayer = bridge

        val sessionActivityIntent = Intent(this, MainActivity::class.java).apply {
            putExtra(EXTRA_OPEN_PLAYER, true)
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val sessionActivityPendingIntent = PendingIntent.getActivity(
            this,
            0,
            sessionActivityIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this)
                .setChannelId(PLAYBACK_CHANNEL_ID)
                .setChannelName(R.string.notification_playback_channel_name)
                .build()
                .apply {
                    setSmallIcon(R.drawable.ic_stat_vozlibro)
                }
        )

        mediaSession = MediaSession.Builder(this, bridge)
            .setSessionActivity(sessionActivityPendingIntent)
            .build()

        PlaybackCoordinator.serviceController = this
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        val snap = PlaybackCoordinator.sessionSnapshot.value
        if (snap.isOfflineFile && !snap.offlineFilePath.isNullOrBlank() && !isUsingExoPlayer) {
            loadOfflineWavAndPlay(
                filePath = snap.offlineFilePath,
                startPositionMs = snap.positionMs,
                speed = snap.playbackSpeed,
                pitch = snap.voicePitch
            )
        } else if (!snap.isOfflineFile) {
            ttsBridgePlayer?.notifySnapshotUpdated()
        }
        return START_STICKY
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun loadOfflineWavAndPlay(
        filePath: String,
        startPositionMs: Long,
        speed: Float,
        pitch: Float
    ) {
        mainHandler.post {
            val file = File(filePath)
            if (!file.exists() || file.length() <= 44L) {
                PlaybackCoordinator.delegate?.onOfflinePlaybackError(getString(R.string.tts_error_playback))
                return@post
            }
            val exo = exoPlayer ?: return@post
            try {
                val snapshot = PlaybackCoordinator.sessionSnapshot.value
                isUsingExoPlayer = true
                if (mediaSession?.player !== exo) {
                    mediaSession?.player = exo
                }
                val item = MediaItem.Builder()
                    .setMediaId(snapshot.mediaId.ifBlank { file.name })
                    .setUri(Uri.fromFile(file))
                    .setMediaMetadata(buildMediaMetadata(snapshot))
                    .build()

                val isSameChapter = lastChapterSequenceToken == snapshot.chapterSequenceToken &&
                    exo.currentMediaItem?.mediaId == item.mediaId
                lastChapterSequenceToken = snapshot.chapterSequenceToken

                if (!isSameChapter) {
                    exo.setMediaItem(item)
                    exo.prepare()
                }
                if (startPositionMs > 0L) {
                    exo.seekTo(startPositionMs)
                }
                exo.playbackParameters = PlaybackParameters(
                    speed.coerceIn(0.5f, 3.0f),
                    pitch.coerceIn(0.5f, 2.0f)
                )
                exo.playWhenReady = true
            } catch (e: Exception) {
                Log.e(TAG, "Failed preparing offline WAV in ExoPlayer", e)
                PlaybackCoordinator.delegate?.onOfflinePlaybackError(getString(R.string.tts_error_playback))
            }
        }
    }

    override fun seekOfflineTo(positionMs: Long) {
        mainHandler.post {
            val exo = exoPlayer ?: return@post
            runCatching { exo.seekTo(positionMs.coerceAtLeast(0L)) }
        }
    }

    override fun setOfflinePlayWhenReady(playWhenReady: Boolean) {
        mainHandler.post {
            val exo = exoPlayer ?: return@post
            runCatching {
                exo.playWhenReady = playWhenReady
            }
        }
    }

    override fun setOfflinePlaybackParameters(speed: Float, pitch: Float) {
        mainHandler.post {
            val exo = exoPlayer ?: return@post
            runCatching {
                exo.playbackParameters = PlaybackParameters(
                    speed.coerceIn(0.5f, 3.0f),
                    pitch.coerceIn(0.5f, 2.0f)
                )
            }
        }
    }

    override fun switchToTtsSessionMode() {
        mainHandler.post {
            mainHandler.removeCallbacks(positionPollRunnable)
            isUsingExoPlayer = false
            runCatching { exoPlayer?.pause() }
            val bridge = ttsBridgePlayer ?: return@post
            if (mediaSession?.player !== bridge) {
                mediaSession?.player = bridge
            }
            bridge.notifySnapshotUpdated()
        }
    }

    override fun notifyTtsStateChanged() {
        mainHandler.post {
            if (!isUsingExoPlayer) {
                ttsBridgePlayer?.notifySnapshotUpdated()
            }
        }
    }

    override fun stopForegroundAndReleaseMedia() {
        mainHandler.post {
            mainHandler.removeCallbacks(positionPollRunnable)
            isUsingExoPlayer = false
            runCatching { exoPlayer?.stop() }
            runCatching { exoPlayer?.clearMediaItems() }
            ttsBridgePlayer?.notifySnapshotUpdated()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val snap = PlaybackCoordinator.sessionSnapshot.value
        if (!snap.isPlaying) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        mainHandler.removeCallbacks(positionPollRunnable)
        if (PlaybackCoordinator.serviceController === this) {
            PlaybackCoordinator.serviceController = null
        }
        mediaSession?.run {
            release()
            mediaSession = null
        }
        runCatching {
            exoPlayer?.removeListener(exoListener)
            exoPlayer?.release()
        }
        exoPlayer = null
        ttsBridgePlayer = null
        super.onDestroy()
    }

    private fun buildMediaMetadata(snapshot: SessionMetadataSnapshot): MediaMetadata {
        val artworkBytes = PlaybackCoordinator.getCoverArtworkBytes(this, snapshot.coverKey)
        return MediaMetadata.Builder()
            .setTitle(snapshot.chapterTitle.ifBlank { snapshot.bookTitle })
            .setAlbumTitle(snapshot.bookTitle)
            .setArtist(snapshot.author)
            .setArtworkData(artworkBytes, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
            .build()
    }

    private inner class TtsMediaSessionPlayer(
        looper: Looper
    ) : SimpleBasePlayer(looper) {

        fun notifySnapshotUpdated() {
            invalidateState()
        }

        override fun getState(): State {
            val snap = PlaybackCoordinator.sessionSnapshot.value
            val hasMedia = snap.mediaId.isNotBlank() && snap.bookTitle.isNotBlank()
            val commandsBuilder = Player.Commands.Builder()
                .add(COMMAND_GET_CURRENT_MEDIA_ITEM)
                .add(COMMAND_GET_METADATA)
                .add(COMMAND_GET_TIMELINE)
                .add(COMMAND_STOP)
            if (hasMedia) {
                commandsBuilder
                    .add(COMMAND_PLAY_PAUSE)
                    .add(COMMAND_PREPARE)
                    .add(COMMAND_SET_SPEED_AND_PITCH)
                    .add(COMMAND_SEEK_BACK)
                    .add(COMMAND_SEEK_FORWARD)
                    .add(COMMAND_SEEK_TO_PREVIOUS)
                    .add(COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
                    .add(COMMAND_SEEK_TO_NEXT)
                    .add(COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
            }

            val playbackState = when {
                !hasMedia -> STATE_IDLE
                snap.isBuffering -> STATE_BUFFERING
                else -> STATE_READY
            }

            val builder = State.Builder()
                .setAvailableCommands(commandsBuilder.build())
                .setPlayWhenReady(snap.isPlaying, PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
                .setPlaybackState(playbackState)
                .setPlaybackParameters(
                    PlaybackParameters(
                        snap.playbackSpeed.coerceIn(0.5f, 3.0f),
                        snap.voicePitch.coerceIn(0.5f, 2.0f)
                    )
                )

            if (hasMedia) {
                val itemData = MediaItemData.Builder(snap.mediaId)
                    .setMediaMetadata(buildMediaMetadata(snap))
                    .setDurationUs(
                        if (snap.durationMs > 0L) snap.durationMs * 1000L else C.TIME_UNSET
                    )
                    .build()
                builder
                    .setPlaylist(listOf(itemData))
                    .setCurrentMediaItemIndex(0)
                    .setContentPositionMs(snap.positionMs.coerceAtLeast(0L))
            } else {
                builder.setPlaylist(emptyList())
            }
            return builder.build()
        }

        override fun handleSetPlayWhenReady(playWhenReady: Boolean): ListenableFuture<*> {
            if (playWhenReady) {
                PlaybackCoordinator.delegate?.onRemotePlay()
            } else {
                PlaybackCoordinator.delegate?.onRemotePause()
            }
            return Futures.immediateVoidFuture()
        }

        override fun handleSeek(
            mediaItemIndex: Int,
            positionMs: Long,
            seekCommand: @Player.Command Int
        ): ListenableFuture<*> {
            when (seekCommand) {
                COMMAND_SEEK_TO_PREVIOUS,
                COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM -> {
                    PlaybackCoordinator.delegate?.onRemoteSeekToPrevious()
                }
                COMMAND_SEEK_TO_NEXT,
                COMMAND_SEEK_TO_NEXT_MEDIA_ITEM -> {
                    PlaybackCoordinator.delegate?.onRemoteSeekToNext()
                }
                COMMAND_SEEK_BACK -> {
                    PlaybackCoordinator.delegate?.onRemoteSeekBack()
                }
                COMMAND_SEEK_FORWARD -> {
                    PlaybackCoordinator.delegate?.onRemoteSeekForward()
                }
                else -> {
                    if (positionMs != C.TIME_UNSET) {
                        PlaybackCoordinator.delegate?.onRemoteSeekToMs(positionMs)
                    }
                }
            }
            return Futures.immediateVoidFuture()
        }

        override fun handleSetPlaybackParameters(
            playbackParameters: PlaybackParameters
        ): ListenableFuture<*> {
            PlaybackCoordinator.delegate?.onRemoteSetPlaybackSpeed(playbackParameters.speed)
            return Futures.immediateVoidFuture()
        }

        override fun handleStop(): ListenableFuture<*> {
            PlaybackCoordinator.delegate?.onRemoteStop()
            return Futures.immediateVoidFuture()
        }
    }

    companion object {
        private const val TAG = "VozLibroPlaybackSvc"
        const val PLAYBACK_CHANNEL_ID = "vozlibro_playback_channel"
        const val EXTRA_OPEN_PLAYER = "vozlibro_open_player"
        private const val SEEK_INCREMENT_MS = 10_000L
        private const val POSITION_POLL_INTERVAL_MS = 500L
    }
}

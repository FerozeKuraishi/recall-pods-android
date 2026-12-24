package app.recall.pods.play

import android.app.PendingIntent
import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import app.recall.pods.MainActivity
import app.recall.pods.R
import app.recall.pods.data.Store
import app.recall.pods.data.Sync
import app.recall.pods.diag.AppLogs
import app.recall.pods.policy.PlaybackFiles
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Background audio with lock-screen / pull-down Quick Settings media controls, Bluetooth <-> speaker
 * Output Switcher chip, and automatic AudioFocus pause/resume when other apps play audio.
 */
@OptIn(UnstableApi::class) // Media3 marks the notification, button and session helpers used here as unstable.
class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onCreate() {
        super.onCreate()

        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this)
                .build()
                .apply { setSmallIcon(R.drawable.ic_notification) },
        )

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
            .build()

        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(audioAttributes, /* handleAudioFocus = */ true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .setSeekBackIncrementMs(15_000)
            .setSeekForwardIncrementMs(30_000)
            .build()

        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val back15 = CommandButton.Builder(CommandButton.ICON_SKIP_BACK_15)
            .setDisplayName("Back 15 seconds")
            .setPlayerCommand(Player.COMMAND_SEEK_BACK)
            .setSlots(CommandButton.SLOT_BACK)
            .build()

        val forward30 = CommandButton.Builder(CommandButton.ICON_SKIP_FORWARD_30)
            .setDisplayName("Forward 30 seconds")
            .setPlayerCommand(Player.COMMAND_SEEK_FORWARD)
            .setSlots(CommandButton.SLOT_FORWARD)
            .build()

        session = MediaSession.Builder(this, player)
            .setSessionActivity(openAppIntent)
            .setMediaButtonPreferences(listOf(back15, forward30))
            .setCallback(object : MediaSession.Callback {
                // setMediaItems also comes through here.
                override fun onAddMediaItems(
                    mediaSession: MediaSession, controller: MediaSession.ControllerInfo, mediaItems: MutableList<MediaItem>,
                ): ListenableFuture<MutableList<MediaItem>> =
                    if (mayLoadMedia(controller.packageName, packageName)) super.onAddMediaItems(mediaSession, controller, mediaItems)
                    else Futures.immediateFailedFuture(SecurityException("Only Recall Pods can choose what plays."))
            })
            .build()

        val store = Store.get(this)

        player.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                PlaybackFiles.protect(mediaItem?.mediaId?.toLongOrNull())
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (!isPlaying) {
                    val id = player.currentMediaItem?.mediaId?.toLongOrNull() ?: return
                    val pos = positionToSave(player)
                    scope.launch(Dispatchers.IO) { store.setPosition(id, pos) }
                }
            }

            /** The timer below only saves while playing, so a seek made while paused is saved here. */
            override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
                if (reason != Player.DISCONTINUITY_REASON_SEEK || player.isPlaying) return
                val id = newPosition.mediaItem?.mediaId?.toLongOrNull() ?: return
                val pos = positionToSave(newPosition.positionMs, player.duration)
                scope.launch(Dispatchers.IO) { store.setPosition(id, pos) }
            }

            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_ENDED) {
                    val id = player.currentMediaItem?.mediaId?.toLongOrNull() ?: return
                    scope.launch(Dispatchers.IO) {
                        store.setPosition(id, 0L)
                        store.markPlayed(id, true)
                        store.episode(id)?.let { Sync.applyPolicy(this@PlaybackService, it.showId) }
                    }
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                AppLogs.record("Playback", "player_error", error, error.errorCode)
            }
        })
        // Save the position every few seconds while playing.
        scope.launch {
            while (isActive) {
                delay(5_000)
                if (player.isPlaying) {
                    val id = player.currentMediaItem?.mediaId?.toLongOrNull()
                    val pos = positionToSave(player)
                    if (id != null) launch(Dispatchers.IO) { store.setPosition(id, pos) }
                }
            }
        }
    }

    private fun positionToSave(p: Player): Long =
        positionToSave(p.currentPosition, p.duration, ended = p.playbackState == Player.STATE_ENDED)

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo) = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        val p = session?.player
        if (p == null || !isPlaybackOngoing || p.mediaItemCount == 0) {
            pauseAllPlayersAndStopSelf()
        }
    }

    override fun onDestroy() {
        val p = session?.player
        val id = p?.currentMediaItem?.mediaId?.toLongOrNull()
        if (id != null) Store.get(this).setPosition(id, positionToSave(p))
        scope.cancel()
        session?.run { player.release(); release() }
        session = null
        PlaybackFiles.protect(null)
        super.onDestroy()
    }
}

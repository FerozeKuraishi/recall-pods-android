package app.recall.pods.ui

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import app.recall.pods.model.Episode
import app.recall.pods.play.PlaybackService
import app.recall.pods.policy.PlaybackFiles
import com.google.common.util.concurrent.MoreExecutors
import java.io.File
import kotlinx.coroutines.delay

/**
 * The saved position. The feed's length can be shorter than the real audio, so it never overrides the position of an
 * unfinished episode. It is only used for played ones, because older versions saved the end as their position.
 */
internal fun startPosition(ep: Episode): Long =
    if (ep.played && ep.durationS > 0 && ep.positionMs >= ep.durationS * 1000L - 5000) 0L else ep.positionMs.coerceAtLeast(0L)

/** Thin wrapper over the MediaController that talks to [PlaybackService]. */
class PlayerState(private val context: Context) {
    var controller: MediaController? = null
    var isPlaying by mutableStateOf(false)
    var title by mutableStateOf("")
    var subtitle by mutableStateOf("")
    var positionMs by mutableStateOf(0L)
    var durationMs by mutableStateOf(0L)
    var currentId by mutableStateOf<Long?>(null)

    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(playing: Boolean) { isPlaying = playing }
        override fun onMediaMetadataChanged(m: MediaMetadata) { title = m.title?.toString() ?: ""; subtitle = m.artist?.toString() ?: "" }
        override fun onMediaItemTransition(item: MediaItem?, reason: Int) { currentId = item?.mediaId?.toLongOrNull() }
    }

    fun connect() {
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        future.addListener({
            controller = future.get().also { c ->
                c.addListener(listener)
                isPlaying = c.isPlaying; currentId = c.currentMediaItem?.mediaId?.toLongOrNull()
                title = c.mediaMetadata.title?.toString() ?: ""; subtitle = c.mediaMetadata.artist?.toString() ?: ""
            }
        }, MoreExecutors.directExecutor())
    }

    fun disconnect() { controller?.removeListener(listener); controller?.release(); controller = null }

    fun poll() {
        val c = controller ?: return
        positionMs = c.currentPosition.coerceAtLeast(0)
        durationMs = c.duration.coerceAtLeast(0)
    }

    /**
     * Plays the downloaded file, or streams the original URL when nothing is stored on the phone.
     * Passing [startPositionMs] jumps directly before prepare(), avoiding a play-then-seek race.
     */
    fun play(ep: Episode, showTitle: String, showArtUrl: String? = null, startPositionMs: Long? = null) {
        val c = controller ?: return
        PlaybackFiles.protect(ep.id)
        val uri = ep.filePath?.takeIf { File(it).exists() }?.let { Uri.fromFile(File(it)) } ?: Uri.parse(ep.audioUrl)
        val artUri = (ep.artUrl ?: showArtUrl)?.let(Uri::parse)
        val item = MediaItem.Builder().setMediaId(ep.id.toString()).setUri(uri)
            .setMediaMetadata(
                MediaMetadata.Builder().setTitle(ep.title).setArtist(showTitle)
                    .setArtworkUri(artUri).build(),
            ).build()
        val start = startPositionMs?.coerceAtLeast(0L) ?: startPosition(ep)
        if (currentId == ep.id && c.mediaItemCount > 0) {
            if (startPositionMs != null) c.seekTo(start)
            resume(c)
            return
        }
        c.setMediaItem(item, start)
        c.prepare(); c.play()
    }

    fun toggle() { controller?.let { if (it.isPlaying) it.pause() else resume(it) } }

    /** play() alone does nothing after an error or at the end of an episode. */
    private fun resume(c: MediaController) {
        when (c.playbackState) {
            Player.STATE_IDLE -> c.prepare()
            Player.STATE_ENDED -> c.seekTo(0)
            Player.STATE_BUFFERING, Player.STATE_READY -> {}
        }
        c.play()
    }
    fun seekBy(ms: Long) { controller?.let { it.seekTo((it.currentPosition + ms).coerceIn(0, it.duration.coerceAtLeast(0))) } }
    fun seekTo(ms: Long) { controller?.seekTo(ms) }

    /** Unloads the episode so its file is no longer protected. Pausing first saves the position. */
    fun stop() { controller?.let { it.pause(); it.clearMediaItems() } }

    /** Opens Android's native speaker / Bluetooth / headphones Media Output Switcher sheet. */
    fun openOutputSwitcher() {
        val launched = runCatching {
            val sysUiIntent = Intent("com.android.systemui.action.LAUNCH_SYSTEM_MEDIA_OUTPUT_DIALOG").apply {
                `package` = "com.android.systemui"
                putExtra("package_name", context.packageName)
            }
            context.sendBroadcast(sysUiIntent)
            true
        }.getOrDefault(false)
        if (!launched) {
            runCatching {
                context.startActivity(Intent(Settings.ACTION_SOUND_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
    }
}

@Composable
fun rememberPlayer(): PlayerState {
    val context = LocalContext.current
    val state = remember { PlayerState(context) }
    DisposableEffect(Unit) { state.connect(); onDispose { state.disconnect() } }
    LaunchedEffect(state.isPlaying) {
        while (true) { state.poll(); kotlinx.coroutines.delay(500) }
    }
    return state
}

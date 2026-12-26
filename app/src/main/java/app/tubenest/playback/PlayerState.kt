package app.tubenest.playback

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import app.tubenest.data.DownloadItem
import app.tubenest.data.Kind
import kotlinx.coroutines.delay

/** What the player is doing, as Compose state. */
class PlayerState {
    var controller by mutableStateOf<MediaController?>(null)
    var item by mutableStateOf<MediaItem?>(null)
    var playing by mutableStateOf(false)
    var position by mutableLongStateOf(0)
    var duration by mutableLongStateOf(0)
    var hasNext by mutableStateOf(false)
    var error by mutableStateOf(false)

    val itemId: Long? get() = item?.mediaId?.substringAfterLast(':')?.toLongOrNull()
    val isVideo: Boolean get() = item?.mediaMetadata?.mediaType == androidx.media3.common.MediaMetadata.MEDIA_TYPE_VIDEO

    fun toggle() { controller?.let { if (it.isPlaying) it.pause() else { if (it.playbackState == Player.STATE_ENDED) it.seekTo(0); it.prepare(); it.play() } } }

    internal fun sync() {
        val c = controller ?: return
        item = c.currentMediaItem
        playing = c.isPlaying
        position = c.currentPosition.coerceAtLeast(0)
        duration = c.duration.takeIf { it != C.TIME_UNSET } ?: 0
        hasNext = c.hasNextMediaItem()
        error = c.playerError != null
    }
}

@Composable
fun rememberPlayerState(): PlayerState {
    val context = LocalContext.current
    val state = remember { PlayerState() }
    DisposableEffect(Unit) {
        val future = MediaController.Builder(context.applicationContext, SessionToken(context, ComponentName(context, PlaybackService::class.java))).buildAsync()
        val listener = object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) = state.sync()
        }
        future.addListener({
            runCatching { future.get() }.onSuccess { it.addListener(listener); state.controller = it; state.sync() }
        }, ContextCompat.getMainExecutor(context))
        onDispose {
            state.controller?.removeListener(listener)
            state.controller = null
            MediaController.releaseFuture(future)
        }
    }
    LaunchedEffect(state.playing) { while (state.playing) { state.sync(); delay(250) } }
    return state
}

/** Songs start in the mini player; videos open the full-screen player. */
fun play(context: Context, controller: MediaController?, item: DownloadItem) {
    if (item.kind == Kind.AUDIO && controller != null) {
        controller.setMediaItem(item.toMediaItem())
        controller.prepare()
        controller.play()
    } else {
        context.startActivity(Intent(context, PlayerActivity::class.java).putExtra(PlayerActivity.ITEM, item.id))
    }
}

package app.tubenest.watch

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.SimpleBasePlayer
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import app.tubenest.App
import app.tubenest.MainActivity
import app.tubenest.core.Links
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** The lock screen's and notification's controls for what a page plays. Also keeps Android from ending the app meanwhile. */
@OptIn(UnstableApi::class)
class WatchService : MediaSessionService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var session: MediaSession

    override fun onCreate() {
        super.onCreate()
        val watch = App.of(this).watch
        val player = WebPlayer(watch)
        val open = PendingIntent.getActivity(this, 8, Intent(this, MainActivity::class.java).putExtra(MainActivity.WATCH, true), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        // Its own names, because PlaybackService has a session and a notification too.
        session = MediaSession.Builder(this, player).setId("watch").setSessionActivity(open).build()
        setMediaNotificationProvider(DefaultMediaNotificationProvider.Builder(this).setNotificationId(NOTICE).build())
        addSession(session)
        scope.launch {
            var played = false
            watch.playing.collect { p ->
                player.refresh()
                // Not when it was never playing: a late notification of the service before this one can bring it back, and Android ends
                // the app if it then goes without having shown itself. MediaSessionService takes care of that in onStartCommand.
                if (p != null) played = true else if (played) stopSelf()
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val answer = super.onStartCommand(intent, flags, startId)
        // The app's own start, but by now nothing plays any more.
        if (intent?.action == START && App.of(this).watch.playing.value == null) stopSelf(startId)
        return answer
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo) = session

    /** Swiped away from the recent apps: the page is gone, so nothing could play on. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        App.of(this).watch.stop(null)
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        session.player.release()
        session.release()
        super.onDestroy()
    }

    companion object {
        private const val NOTICE = 2002
        private const val START = "start"
        fun start(context: Context) { context.startService(Intent(context, WatchService::class.java).setAction(START)) }
    }
}

/** Presents the page's player to Android as if it were one of its own. */
@OptIn(UnstableApi::class)
private class WebPlayer(private val watch: Watch) : SimpleBasePlayer(Looper.getMainLooper()) {
    fun refresh() = invalidateState()

    override fun getState(): State {
        val p = watch.playing.value ?: return State.Builder().setAvailableCommands(COMMANDS).build()
        val meta = MediaMetadata.Builder().setTitle(p.title).setArtist(p.author).setArtworkUri(Uri.parse(Links.thumbnail(p.id))).build()
        return State.Builder().setAvailableCommands(COMMANDS)
            .setPlaylist(
                listOf(
                    MediaItemData.Builder(p.id).setMediaItem(MediaItem.Builder().setMediaId(p.id).setMediaMetadata(meta).build()).setMediaMetadata(meta)
                        .setDurationUs(if (p.durationMs > 0) p.durationMs * 1000 else C.TIME_UNSET).setIsSeekable(p.durationMs > 0).build(),
                ),
            )
            .setPlaybackState(Player.STATE_READY)
            .setPlayWhenReady(p.playing, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
            .setContentPositionMs(if (p.playing) PositionSupplier.getExtrapolating(p.positionMs, 1f) else PositionSupplier.getConstant(p.positionMs))
            .build()
    }

    override fun handleSetPlayWhenReady(playWhenReady: Boolean) = done { if (playWhenReady) watch.play() else watch.pause() }
    override fun handleStop() = done { watch.stop() }
    override fun handleRelease() = done {}

    /** The page knows what comes next; Android only sees one item. */
    override fun handleSeek(mediaItemIndex: Int, positionMs: Long, seekCommand: Int) = done {
        when (seekCommand) {
            Player.COMMAND_SEEK_TO_NEXT, Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM -> watch.next()
            Player.COMMAND_SEEK_TO_PREVIOUS, Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM -> watch.previous()
            else -> watch.seek(if (positionMs == C.TIME_UNSET) 0 else positionMs)
        }
    }

    private inline fun done(what: () -> Unit): ListenableFuture<*> { what(); return Futures.immediateVoidFuture() }

    private companion object {
        val COMMANDS: Player.Commands = Player.Commands.Builder().addAll(
            Player.COMMAND_PLAY_PAUSE, Player.COMMAND_STOP, Player.COMMAND_RELEASE, Player.COMMAND_SEEK_TO_NEXT, Player.COMMAND_SEEK_TO_PREVIOUS,
            Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM, Player.COMMAND_GET_CURRENT_MEDIA_ITEM, Player.COMMAND_GET_TIMELINE, Player.COMMAND_GET_METADATA,
        ).build()
    }
}

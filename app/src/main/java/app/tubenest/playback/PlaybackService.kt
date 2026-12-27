package app.tubenest.playback

import androidx.media3.common.Player
import androidx.media3.common.PlaybackException
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.distinctUntilChanged
import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import android.view.KeyEvent
import androidx.annotation.OptIn
import androidx.core.content.IntentCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import app.tubenest.App
import app.tubenest.data.DownloadItem
import app.tubenest.data.Kind
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.guava.future

/** One player for the app, the lock screen and Android Auto. Android Auto browses the downloaded music. */
@OptIn(UnstableApi::class)
class PlaybackService : MediaLibraryService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var session: MediaLibrarySession
    private val dao get() = App.of(this).db.downloads()

    override fun onCreate() {
        super.onCreate()
        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), true)
            .setHandleAudioBecomingNoisy(true)
            .build()
        val open = PendingIntent.getActivity(this, 7, Intent(this, PlayerActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        session = MediaLibrarySession.Builder(this, player, Library()).setSessionActivity(open).build()
        // Whatever leaves the list also leaves the player.
        scope.launch { dao.observePlayable().distinctUntilChanged().collect { ids -> drop(player, ids.toSet()) } }
        player.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                if (error.errorCode !in 2000..2999) return // reading the file
                scope.launch {
                    App.of(this@PlaybackService).queue.refresh().join()
                    if (drop(player, dao.observePlayable().first().toSet()) && player.mediaItemCount > 0) { player.prepare(); player.play() }
                }
            }
        })
    }

    private fun drop(player: Player, playable: Set<Long>): Boolean {
        val gone = (player.mediaItemCount - 1 downTo 0).filter { i -> player.getMediaItemAt(i).mediaId.substringAfterLast(':').toLongOrNull()?.let { it !in playable } == true }
        gone.forEach(player::removeMediaItem)
        return gone.isNotEmpty()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo) = session

    override fun onDestroy() {
        scope.cancel()
        session.player.release()
        session.release()
        super.onDestroy()
    }

    private inner class Library : MediaLibrarySession.Callback {
        /** While a YouTube page plays, Android may still send headset buttons here, because its session belongs to the same app. */
        override fun onMediaButtonEvent(session: MediaSession, controllerInfo: MediaSession.ControllerInfo, intent: Intent): Boolean {
            val watch = App.of(this@PlaybackService).watch
            val page = watch.playing.value ?: return false
            if (session.player.isPlaying || !page.playing && session.player.mediaItemCount > 0) return false
            val key = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_KEY_EVENT, KeyEvent::class.java) ?: return false
            val act: () -> Unit = when (key.keyCode) {
                KeyEvent.KEYCODE_MEDIA_PLAY -> watch::play
                KeyEvent.KEYCODE_MEDIA_PAUSE -> watch::pause
                KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_HEADSETHOOK -> watch::toggle
                KeyEvent.KEYCODE_MEDIA_NEXT -> watch::next
                KeyEvent.KEYCODE_MEDIA_PREVIOUS -> watch::previous
                KeyEvent.KEYCODE_MEDIA_STOP -> watch::stop
                else -> return false
            }
            if (key.action == KeyEvent.ACTION_DOWN && key.repeatCount == 0) act()
            return true
        }

        /** Must be answered on the spot: for Android Auto the main thread waits for this result. */
        override fun onGetLibraryRoot(session: MediaLibrarySession, browser: MediaSession.ControllerInfo, params: LibraryParams?): ListenableFuture<LibraryResult<MediaItem>> =
            Futures.immediateFuture(LibraryResult.ofItem(folder(ROOT, "PlayNKeep"), params))

        override fun onGetChildren(
            session: MediaLibrarySession, browser: MediaSession.ControllerInfo, parentId: String, page: Int, pageSize: Int, params: LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = scope.future {
            if (parentId != ROOT && page == 0) App.of(this@PlaybackService).queue.refresh().join()
            val all = when (parentId) {
                ROOT -> listOf(folder(LATEST, "Latest"), folder(A_TO_Z, "A to Z"))
                LATEST -> dao.songs().map { it.toMediaItem(LATEST) }
                A_TO_Z -> dao.songs().sortedBy { it.title.lowercase() }.map { it.toMediaItem(A_TO_Z) }
                else -> emptyList()
            }
            LibraryResult.ofItemList(ImmutableList.copyOf(all.drop(page * pageSize).take(pageSize)), params)
        }

        override fun onGetItem(session: MediaLibrarySession, browser: MediaSession.ControllerInfo, mediaId: String) = scope.future {
            val item = find(mediaId)
            if (item != null) LibraryResult.ofItem(item.toMediaItem(), null)
            else LibraryResult.ofError<MediaItem>(androidx.media3.session.SessionError.ERROR_BAD_VALUE)
        }

        /** Android Auto sends only an id or a spoken search; turn that into playable files. */
        override fun onSetMediaItems(
            mediaSession: MediaSession, controller: MediaSession.ControllerInfo, mediaItems: MutableList<MediaItem>, startIndex: Int, startPositionMs: Long,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> = scope.future {
            val first = mediaItems.firstOrNull()
            val query = first?.requestMetadata?.searchQuery
            val picked = first?.let { find(it.mediaId) }
            when {
                query != null -> {
                    val songs = dao.songs()
                    val hits = songs.filter { query.isBlank() || it.title.contains(query, true) || it.author.contains(query, true) }
                    MediaSession.MediaItemsWithStartPosition((hits.ifEmpty { songs }).map { it.toMediaItem() }, 0, 0)
                }
                // Picking one song queues the whole list from there.
                mediaItems.size == 1 && picked?.kind == Kind.AUDIO -> {
                    val list = dao.songs().let { s -> if (first.mediaId.startsWith(A_TO_Z)) s.sortedBy { it.title.lowercase() } else s }
                    MediaSession.MediaItemsWithStartPosition(list.map { it.toMediaItem() }, list.indexOfFirst { it.id == picked.id }.coerceAtLeast(0), startPositionMs)
                }
                else -> MediaSession.MediaItemsWithStartPosition(mediaItems.mapNotNull { find(it.mediaId)?.toMediaItem() }, startIndex, startPositionMs)
            }
        }

        override fun onAddMediaItems(mediaSession: MediaSession, controller: MediaSession.ControllerInfo, mediaItems: MutableList<MediaItem>) =
            scope.future { mediaItems.mapNotNull { find(it.mediaId)?.toMediaItem() }.toMutableList() }

        private suspend fun find(mediaId: String): DownloadItem? =
            mediaId.substringAfterLast(':').toLongOrNull()?.let { dao.get(it) }?.takeIf { it.fileUri != null && !it.missing }
    }

    private fun folder(id: String, title: String) = MediaItem.Builder().setMediaId(id).setMediaMetadata(
        MediaMetadata.Builder().setTitle(title).setIsBrowsable(true).setIsPlayable(false)
            .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED).build(),
    ).build()

    private companion object {
        const val ROOT = "root"
        const val LATEST = "latest"
        const val A_TO_Z = "az"
    }
}

fun DownloadItem.toMediaItem(list: String = "item"): MediaItem = MediaItem.Builder()
    .setMediaId("$list:$id")
    .setUri(fileUri?.let(Uri::parse))
    .setMediaMetadata(
        MediaMetadata.Builder().setTitle(title).setArtist(author).setArtworkUri(ArtProvider.uri(id))
            .setIsBrowsable(false).setIsPlayable(true)
            .setMediaType(if (kind == Kind.AUDIO) MediaMetadata.MEDIA_TYPE_MUSIC else MediaMetadata.MEDIA_TYPE_VIDEO)
            .build(),
    ).build()

package app.tubenest

import android.content.ComponentName
import android.media.browse.MediaBrowser
import android.media.session.MediaController
import android.media.session.PlaybackState
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.tubenest.data.DownloadItem
import app.tubenest.data.Kind
import app.tubenest.data.Status
import app.tubenest.playback.PlaybackService
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Browses and plays through the platform media browser, which is what Android Auto uses. */
@RunWith(AndroidJUnit4::class)
class CarLibraryTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val main = Handler(Looper.getMainLooper())

    private fun children(b: MediaBrowser, id: String): List<MediaBrowser.MediaItem> {
        val done = CountDownLatch(1)
        var result = emptyList<MediaBrowser.MediaItem>()
        main.post {
            b.subscribe(id, object : MediaBrowser.SubscriptionCallback() {
                override fun onChildrenLoaded(parentId: String, children: MutableList<MediaBrowser.MediaItem>) { result = children; done.countDown() }
            })
        }
        assertTrue("$id loads", done.await(10, TimeUnit.SECONDS))
        return result
    }

    @Test fun browsesAndPlaysMusic() {
        val dao = App.of(context).db.downloads()
        val wav = File(context.cacheDir, "tone.wav").apply { writeBytes(silentWav()) }
        val id = runBlocking {
            dao.insert(DownloadItem(videoId = "x", title = "Car test song", author = "Tester", thumbnail = null, durationSec = 5,
                kind = Kind.AUDIO, quality = 128, withSound = true, format = "", expectedBytes = 1, status = Status.DONE,
                fileUri = "file://${wav.path}", fileName = "tone.wav", finishedAt = Long.MAX_VALUE))
        }
        lateinit var browser: MediaBrowser
        try {
            val connected = CountDownLatch(1)
            main.post {
                browser = MediaBrowser(context, ComponentName(context, PlaybackService::class.java), object : MediaBrowser.ConnectionCallback() {
                    override fun onConnected() = connected.countDown()
                }, Bundle())
                browser.connect()
            }
            assertTrue("connects", connected.await(10, TimeUnit.SECONDS))
            val folders = children(browser, browser.root)
            assertEquals(listOf("Latest", "A to Z"), folders.map { it.description.title.toString() })
            val song = children(browser, folders[0].mediaId!!).first()
            assertEquals("Car test song", song.description.title.toString())
            assertTrue(song.isPlayable)

            val controller = MediaController(context, browser.sessionToken)
            controller.transportControls.playFromMediaId(song.mediaId, null)
            val end = System.currentTimeMillis() + 10_000
            while (controller.playbackState?.state != PlaybackState.STATE_PLAYING && System.currentTimeMillis() < end) Thread.sleep(100)
            assertEquals(PlaybackState.STATE_PLAYING, controller.playbackState?.state)
            controller.transportControls.stop()
        } finally {
            runBlocking { dao.delete(id) }
            main.post { runCatching { browser.disconnect() } }
            wav.delete()
        }
    }

    private fun silentWav(): ByteArray {
        val data = 8000 * 5
        val b = java.nio.ByteBuffer.allocate(44 + data).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        b.put("RIFF".toByteArray()).putInt(36 + data).put("WAVEfmt ".toByteArray()).putInt(16).putShort(1).putShort(1)
            .putInt(8000).putInt(8000).putShort(1).putShort(8).put("data".toByteArray()).putInt(data)
        while (b.hasRemaining()) b.put(128.toByte())
        return b.array()
    }
}

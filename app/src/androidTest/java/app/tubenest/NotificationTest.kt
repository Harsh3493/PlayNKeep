package app.tubenest

import android.app.Notification
import android.app.NotificationManager
import android.content.Intent
import android.os.Build
import android.service.notification.StatusBarNotification
import androidx.core.content.ContextCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.tubenest.core.LiveProgress
import app.tubenest.data.DownloadItem
import app.tubenest.data.Kind
import app.tubenest.data.Status
import app.tubenest.download.DownloadService
import app.tubenest.download.Outcome
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NotificationTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val nm = context.getSystemService(NotificationManager::class.java)
    /** Without the music player's, which another test may have left open, and the untitled header Android adds to four or more. */
    private fun ours() = nm.activeNotifications.filter { it.notification.category != Notification.CATEGORY_TRANSPORT && it.notification.extras.getCharSequence("android.title") != null }
    private fun titles() = ours().map(StatusBarNotification::getNotification).map { it.extras.getCharSequence("android.title").toString() }

    @Before fun allow() {
        if (Build.VERSION.SDK_INT >= 33) InstrumentationRegistry.getInstrumentation().uiAutomation.grantRuntimePermission(context.packageName, "android.permission.POST_NOTIFICATIONS")
        nm.cancelAll()
    }

    /** The user saw "Preparing download" with nothing to download. */
    @Test fun nothingToDownloadLeavesNothing() {
        val seen = mutableSetOf<String>()
        InstrumentationRegistry.getInstrumentation().runOnMainSync { ContextCompat.startForegroundService(context, Intent(context, DownloadService::class.java)) }
        repeat(30) { seen += titles(); Thread.sleep(100) }
        assertEquals("never claims a download", emptySet<String>(), seen - "Checking downloads") // Android may insist on showing something for a moment
        assertEquals("nothing stays", emptyList<String>(), titles())
    }

    private fun item(id: Long, title: String = "Song $id", folder: String? = null, status: Status = Status.RUNNING, error: String? = null) = DownloadItem(
        id = id, videoId = "x", title = title, author = "", thumbnail = null, durationSec = 1, kind = Kind.AUDIO, quality = 192, withSound = true,
        format = "f", expectedBytes = 1, status = status, savedFraction = 0.45f, error = error, folder = folder, fileBytes = 5_000_000,
    )
    private val notices get() = App.of(context).notices
    private fun texts(): List<String> { Thread.sleep(400); return ours().map { it.notification.extras }.map { "${it.getCharSequence("android.title")}: ${it.getCharSequence("android.text")}" }.sorted() }

    @Test fun eachEndingSaysWhatHappened() {
        notices.show(Outcome.Done(item(1)))
        notices.show(Outcome.Failed(item(2, error = "No internet connection.")))
        notices.show(Outcome.Paused(listOf(item(3))))
        notices.show(Outcome.Cancelled(listOf(item(4))))
        assertEquals(listOf("Download failed: Song 2", "Song 1: Download complete, 192kbps, 5.0 MB", "Song 3: Download paused at 45%", "Song 4: Download cancelled"), texts())
        notices.show(Outcome.Cleared(listOf(2, 3)))
        assertEquals(listOf("Song 1: Download complete, 192kbps, 5.0 MB", "Song 4: Download cancelled"), texts())
    }

    @Test fun manyAtOnceMakeOneNotification() {
        notices.show(Outcome.Cancelled((1L..5L).map { item(it) }))
        Thread.sleep(400)
        assertEquals(listOf("5 downloads cancelled"), titles())
    }

    @Test fun playlistCountsFailures() {
        notices.show(Outcome.Done(item(1, folder = "Mix")), left = 2, failed = 1)
        assertEquals(listOf("Mix: Downloading, 2 to go, 1 failed"), texts())
        notices.show(Outcome.Done(item(2, folder = "Mix")), left = 0, failed = 0)
        assertEquals(listOf("Mix: Playlist complete"), texts())
    }

    /** Android ended the app in the middle of a download. */
    @Test fun leftoverProgressIsRemoved() {
        nm.notify(101, notices.progress(item(1), LiveProgress(1, 2, 3)))
        notices.show(Outcome.Done(item(2)))
        Thread.sleep(400)
        notices.clearStale()
        assertEquals(listOf("Song 2: Download complete, 192kbps, 5.0 MB"), texts())
    }
}

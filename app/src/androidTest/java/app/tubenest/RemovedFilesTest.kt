package app.tubenest

import android.content.ContentValues
import android.os.Build
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.tubenest.data.DownloadItem
import app.tubenest.data.Kind
import app.tubenest.data.Status
import app.tubenest.download.Publisher
import app.tubenest.ui.Library
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class RemovedFilesTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val app = App.of(context)
    private val dao = app.db.downloads()
    private var id = 0L
    private lateinit var saved: Publisher.Published

    private fun item(id: Long, title: String, status: Status, kind: Kind = Kind.AUDIO) = DownloadItem(
        id = id, videoId = "x", title = title, author = "", thumbnail = null, durationSec = 1, kind = kind, quality = 192, withSound = true,
        format = "f", expectedBytes = 1, status = status,
    )

    @Before fun saveOne() = runBlocking {
        val source = File(File(context.cacheDir, "removed-test").apply { mkdirs() }, "media.mp3").apply { writeBytes(ByteArray(4096)) }
        val new = item(0, "Removed test song", Status.DONE)
        saved = app.publisher.publish(new, source)
        source.parentFile!!.deleteRecursively()
        id = dao.insert(new.copy(fileUri = saved.uri.toString(), fileName = saved.name, finishedAt = 1))
        app.queue.refresh().join()
    }

    @After fun clean() = runBlocking { app.publisher.delete(saved.uri.toString()); dao.delete(id) }

    /** In the app's lists and in the car's. */
    private fun listed() = runBlocking {
        app.queue.refresh().join()
        val phone = dao.observeAll().first().any { it.id == id }
        assertEquals(phone, dao.songs().any { it.id == id })
        phone
    }

    @Test fun deletedFileDisappears() {
        assertTrue(listed())
        val path = context.contentResolver.query(saved.uri, arrayOf(MediaStore.MediaColumns.DATA), null, null, null)!!.use { it.moveToFirst(); it.getString(0) }
        assertTrue(File(path).delete()) // the way a file manager does it, without telling the app
        assertFalse(listed())
    }

    @Test fun trashedFileDisappearsAndComesBackWhenRestored() {
        assumeTrue(Build.VERSION.SDK_INT >= 30)
        fun trash(on: Int) = context.contentResolver.update(saved.uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_TRASHED, on) }, null, null)
        trash(1)
        assertFalse(listed())
        trash(0)
        assertTrue(listed())
    }

    @Test fun runningAndFinishedDownloadsAreSeparate() {
        rule.setContent { Library(listOf(item(901, "Running one", Status.PAUSED), item(902, "Finished one", Status.DONE)), null, PaddingValues()) }
        fun top(text: String) = rule.onNodeWithText(text).assertIsDisplayed().getUnclippedBoundsInRoot().top.value
        val order = listOf(top("In progress, 1"), top("Running one"), top("Completed, 1"), top("Finished one"))
        assertEquals(order.sorted(), order)
        assertEquals(4, order.toSet().size)
    }
}

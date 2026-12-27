package app.tubenest

import android.os.Environment
import androidx.core.content.FileProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.tubenest.data.DownloadItem
import app.tubenest.data.Kind
import app.tubenest.download.Publisher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class PublisherTest {
    /** The SD card was taken out, or the folder was deleted: the download must still be saved. */
    @Test fun unreachableFolderFallsBackToDownloads() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val publisher = Publisher(context)
        val gone = "content://com.android.externalstorage.documents/tree/1A2B-3C4D%3AGone"
        val file = File(File(context.cacheDir, "publisher-test").apply { mkdirs() }, "media.mp3").apply { writeBytes(ByteArray(2048)) }
        val item = DownloadItem(videoId = "x", title = "Publisher test", author = "", thumbnail = null, durationSec = 1, kind = Kind.AUDIO, quality = 192, withSound = true, format = "f", expectedBytes = 1)
        assertFalse(publisher.usable(gone))
        val saved = publisher.publish(item, file, gone)
        try {
            assertEquals(2048L, saved.bytes)
            assertTrue(publisher.exists(saved.uri.toString()))
            assertEquals("media", saved.uri.authority)
        } finally {
            publisher.delete(saved.uri.toString())
            file.parentFile!!.deleteRecursively()
        }
        assertFalse(publisher.exists(saved.uri.toString()))
    }

    /** Up to Android 9 a download is remembered by this address, and the app was called TubeNest until 1.24. */
    @Suppress("DEPRECATION")
    @Test fun filesSavedUnderTheOldNameKeepTheirAddress() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        fun address(path: String) = FileProvider.getUriForFile(context, "${context.packageName}.files", File(downloads, path)).toString()
        assertEquals("content://${context.packageName}.files/downloads/Video/a.mp4", address("TubeNest/Video/a.mp4"))
        assertEquals("content://${context.packageName}.files/saved/Video/a.mp4", address("${Publisher.ROOT}/Video/a.mp4"))
    }
}

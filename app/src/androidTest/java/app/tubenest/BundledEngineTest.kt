package app.tubenest

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.tubenest.download.BundledEngine
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** The small pack must leave ffmpeg and Python where the library looks for them, whatever was there before. */
@RunWith(AndroidJUnit4::class)
class BundledEngineTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val packages = File(context.noBackupFilesDir, "${YoutubeDL.baseName}/packages")

    private fun ffmpeg(): String = ProcessBuilder(File(context.applicationInfo.nativeLibraryDir, "libffmpeg.so").path, "-hide_banner", "-encoders")
        .redirectErrorStream(true).apply { environment()["LD_LIBRARY_PATH"] = "$packages/python/usr/lib:$packages/ffmpeg/usr/lib" }
        .start().run { inputStream.bufferedReader().readText().also { waitFor() } }

    private fun works() {
        YoutubeDL.init(context); FFmpeg.init(context)
        assertTrue(ffmpeg().contains("libmp3lame"))
        // Python, with the encryption, web and compression parts yt-dlp needs.
        val out = YoutubeDL.execute(YoutubeDLRequest(emptyList()).addOption("--version"), null, null).out
        assertTrue(out, out.trim().matches(Regex("""20\d\d\.\d\d.*""")))
    }

    @Test fun replacesTheOldFullSizeOne() {
        packages.deleteRecursively()
        val old = File(packages, "ffmpeg/usr/lib/libOld.so").apply { parentFile!!.mkdirs(); writeText("x") }
        BundledEngine.install(context)
        assertFalse(old.exists())
        works()
    }

    @Test fun startsOverAfterBeingInterrupted() {
        BundledEngine.install(context)
        File(packages, "engine").delete() // written last, so this is what an interrupted one looks like
        File(packages, "python/usr/lib/python3.12/ssl.py").delete()
        BundledEngine.install(context)
        works()
    }

    @Test fun isLeftAloneWhenItIsThere() {
        BundledEngine.install(context)
        val mark = File(packages, "ffmpeg/mark").apply { writeText("x") }
        BundledEngine.install(context)
        assertTrue(mark.exists())
        mark.delete()
    }

    @Test fun nothingBigIsLeftBehind() {
        BundledEngine.install(context)
        YoutubeDL.init(context); FFmpeg.init(context)
        assertEquals(setOf("python", "ffmpeg", "engine"), packages.list()!!.toSet())
    }
}

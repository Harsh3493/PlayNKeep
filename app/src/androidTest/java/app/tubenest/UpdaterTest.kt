package app.tubenest

import android.app.NotificationManager
import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.tubenest.data.AppSettings
import app.tubenest.update.Updater
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.IOException
import java.security.MessageDigest

/** Everything up to Android's own install window. GitHub is replaced by [answer] and [apk]. */
@RunWith(AndroidJUnit4::class)
class UpdaterTest {
    private val test = InstrumentationRegistry.getInstrumentation()
    private val context = test.targetContext
    private val app = App.of(context)
    private val nm = context.getSystemService(NotificationManager::class.java)
    private val home = File(context.cacheDir, "updater-test")
    private lateinit var before: AppSettings
    private var asked = 0
    private var apk = File(context.packageCodePath)
    private var answer: () -> String = { release("99.0.0") }

    private fun updater() = Updater(context, app.settings, app.notices, app.scope, home) { url -> if (url.endsWith("/latest")) { asked++; answer().byteInputStream() } else apk.inputStream() }
    private fun sum(f: File) = MessageDigest.getInstance("SHA-256").digest(f.readBytes()).joinToString("") { "%02x".format(it) }
    private fun release(version: String, sha: String = sum(apk)) = """{"html_url":"https://github.com/a/b/releases/tag/v$version","tag_name":"v$version","draft":false,"prerelease":false,
        "assets":[{"name":"x-universal.apk","size":${apk.length()},"digest":"sha256:$sha","browser_download_url":"https://github.com/a/b/x-universal.apk"}]}"""
    private fun news(): List<String> { Thread.sleep(400); return nm.activeNotifications.map { it.notification.extras.getCharSequence("android.title").toString() }.filter { "99" in it } }

    @Before fun prepare() = runBlocking {
        if (Build.VERSION.SDK_INT >= 33) test.uiAutomation.grantRuntimePermission(context.packageName, "android.permission.POST_NOTIFICATIONS")
        before = app.settings.flow.first()
        app.settings.setUpdateCheckedAt(0); app.settings.setUpdateTold("")
        home.deleteRecursively(); nm.cancelAll()
    }

    @After fun restore() = runBlocking {
        app.settings.setUpdateCheckedAt(before.updateCheckedAt); app.settings.setUpdateTold(before.updateTold)
        home.deleteRecursively(); nm.cancelAll()
    }

    @Test fun looksOnceADayAndTellsOnce() = runBlocking {
        val first = updater()
        first.check()
        assertEquals("99.0.0", first.state.value.release?.version)
        assertEquals(listOf("PlayNKeep 99.0.0 is ready"), news())
        nm.cancelAll()
        val later = updater() // the app was opened again
        later.check()
        assertEquals("asked once", 1, asked)
        assertEquals("still offered", "99.0.0", later.state.value.release?.version)
        later.check(force = true)
        assertEquals("asked again when told to", 2, asked)
        app.settings.setUpdateCheckedAt(0)
        updater().check()
        assertEquals("told once", emptyList<String>(), news())
    }

    @Test fun offersNothingThatIsNotNewer() = runBlocking {
        answer = { release(BuildConfig.VERSION_NAME) }
        val u = updater()
        u.check(force = true)
        assertNull(u.state.value.release)
        assertNull(u.state.value.problem)
        assertEquals(emptyList<String>(), news())
    }

    @Test fun saysSoWhenGitHubIsOutOfReach() = runBlocking {
        answer = { throw IOException("offline") }
        val u = updater()
        u.check()
        assertNull("not when nobody asked", u.state.value.problem)
        u.check(force = true)
        assertTrue(u.state.value.problem!!.startsWith("Couldn't check"))
        assertEquals("tries again the next time", 0L, app.settings.flow.first().updateCheckedAt)
    }

    private fun refused(why: String) = runBlocking {
        val u = updater()
        u.check(force = true)
        u.download().join()
        assertTrue("${u.state.value.problem}", why in u.state.value.problem.orEmpty())
        assertNull("nothing to install", u.toInstall.value)
        assertEquals("nothing left behind", emptyList<File>(), home.walk().filter { it.extension == "apk" || it.extension == "part" }.toList())
    }

    @Test fun refusesADamagedFile() { answer = { release("99.0.0", sha = "0".repeat(64)) }; refused("damaged") }
    @Test fun refusesAnotherApp() { apk = File(test.context.packageCodePath); refused("isn't PlayNKeep") }
    @Test fun refusesTheVersionThatIsInstalled() = refused("isn't newer")
}

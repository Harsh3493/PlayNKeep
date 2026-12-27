package app.tubenest

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.tubenest.data.AppSettings
import app.tubenest.data.StartAt
import app.tubenest.data.ThemeMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SettingsTest {
    private val settings = App.of(InstrumentationRegistry.getInstrumentation().targetContext).settings
    private lateinit var before: AppSettings
    private fun now() = runBlocking { settings.flow.first() }

    @Before fun remember() { before = now() }

    @After fun restore() = runBlocking {
        settings.setMaxParallel(before.maxParallel)
        settings.setTheme(before.theme)
        settings.setStartAt(before.startAt)
        settings.setHideShorts(before.hideShorts)
        settings.setSaveTo(before.saveTo)
        settings.setPaused("TEST", false)
    }

    @Test fun choicesAreKept() = runBlocking {
        settings.setTheme(ThemeMode.DARK)
        settings.setStartAt(StartAt.MUSIC)
        settings.setHideShorts(false)
        settings.setSaveTo("content://folder")
        now().run {
            assertEquals(ThemeMode.DARK, theme)
            assertEquals(StartAt.MUSIC, startAt)
            assertEquals(false, hideShorts)
            assertEquals("content://folder", saveTo)
        }
        settings.setSaveTo(null)
        assertEquals("back to Download/PlayNKeep", null, now().saveTo)
    }

    @Test fun downloadsAtOnceStayWithinOneAndSix() = runBlocking {
        settings.setMaxParallel(99); assertEquals(6, now().maxParallel)
        settings.setMaxParallel(0); assertEquals(1, now().maxParallel)
    }

    @Test fun historiesArePausedOneByOne() = runBlocking {
        settings.setPaused("TEST", true)
        assertEquals(before.paused + "TEST", now().paused)
        settings.setPaused("TEST", false)
        assertEquals(before.paused, now().paused)
    }
}

package app.tubenest

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.tubenest.core.Release
import app.tubenest.core.Site
import app.tubenest.data.AppSettings
import app.tubenest.data.StartAt
import app.tubenest.playback.rememberPlayerState
import app.tubenest.ui.Adaptive
import app.tubenest.ui.Main
import app.tubenest.ui.TubeNestTheme
import app.tubenest.update.Update
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Who starts in YouTube or Music never sees the card on PlayNKeep's own Home. */
@RunWith(AndroidJUnit4::class)
class UpdateDialogTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val test = InstrumentationRegistry.getInstrumentation()
    private val app = App.of(test.targetContext)
    private var settings by mutableStateOf(AppSettings(startAt = StartAt.MUSIC))
    private val before = app.updater.state.value

    @Before fun open() {
        app.updater.state.value = Update(Release("99.0.0", "https://github.com/a", 1_000_000, "0", "https://github.com/a"))
        rule.setContent { TubeNestTheme(settings) { Adaptive { Main(app.watch, settings, rememberPlayerState()) {} } } }
    }

    @After fun close() { app.updater.state.value = before; test.runOnMainSync { app.watch.clear(); app.watch.close() } }

    private fun shown(): Int { rule.waitForIdle(); return rule.onAllNodesWithTag("updateDialog").fetchSemanticsNodes().size }
    private fun show(site: Site) = test.runOnMainSync { app.watch.show(site) }

    @Test fun itShowsOnTheSiteThatOpensFirstOnce() {
        assertEquals("Home has its card", 0, shown())
        for (glass in listOf(false, true)) { settings = settings.copy(glassMusic = glass); show(Site.MUSIC); assertEquals("glass $glass", 1, shown()) }
        rule.onNodeWithText("PlayNKeep 99.0.0 is ready").assertExists()
        test.runOnMainSync { rule.activity.onBackPressedDispatcher.onBackPressed() }
        assertEquals("Back closes it", 0, shown())
        assertEquals("and stays in Music", Site.MUSIC, app.watch.open)
        show(Site.YOUTUBE)
        assertEquals("not twice in a visit", 0, shown())
    }

    @Test fun laterKeepsItAway() {
        show(Site.YOUTUBE)
        assertEquals(1, shown())
        settings = settings.copy(updateLater = System.currentTimeMillis() + 100_000)
        assertEquals(0, shown())
    }

    @Test fun whoStartsOnHomeOnlyGetsTheCard() {
        settings = settings.copy(startAt = StartAt.TUBENEST)
        show(Site.YOUTUBE)
        assertEquals(0, shown())
    }
}

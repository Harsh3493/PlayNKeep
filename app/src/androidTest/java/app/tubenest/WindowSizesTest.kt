package app.tubenest

import androidx.core.view.WindowCompat
import app.tubenest.data.ThemeMode
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.ForcedSize
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.tubenest.core.Site
import app.tubenest.data.AppSettings
import app.tubenest.playback.rememberPlayerState
import app.tubenest.tube.Item
import app.tubenest.tube.What
import app.tubenest.ui.Adaptive
import app.tubenest.ui.Main
import app.tubenest.ui.TubeNestTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The whole app in windows of other sizes, which change while it runs, as when a tablet is turned or a split is moved. */
@RunWith(AndroidJUnit4::class)
class WindowSizesTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val test = InstrumentationRegistry.getInstrumentation()
    private val app = App.of(test.targetContext)
    private var size by mutableStateOf(PHONE)
    private var settings by mutableStateOf(AppSettings())

    @Before fun open() = rule.setContent {
        DeviceConfigurationOverride(DeviceConfigurationOverride.ForcedSize(size)) { TubeNestTheme(settings) { Adaptive { Main(app.watch, settings, rememberPlayerState()) {} } } }
    }

    @After fun close() = test.runOnMainSync { app.deck.close(); app.watch.clear() }

    private fun tagged(tag: String) = rule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
    private fun become(to: DpSize) { size = to; rule.waitForIdle() }
    private fun play(site: Site, id: String) = test.runOnMainSync { app.watch.show(site); app.deck.play(site, Item(if (site == Site.MUSIC) What.SONG else What.VIDEO, id, "Test")) }

    @Test fun bothSitesHaveTheirBarAtTheSideInWideAndLowWindows() {
        for (site in Site.entries) {
            test.runOnMainSync { app.watch.show(site) }
            for ((window, side) in listOf(PHONE to false, TABLET to true, PHONE_TURNED to true, TABLET_UPRIGHT to true, FLOATING to false)) {
                become(window)
                assertEquals("$site in $window", side, tagged("sideBar"))
            }
        }
    }

    @Test fun theGlassBarFloatsOnlyWhereItWasTurnedOn() {
        settings = AppSettings(glassMusic = true)
        test.runOnMainSync { app.watch.show(Site.YOUTUBE) }
        rule.waitForIdle()
        assertTrue(!tagged("glassBar"))
        test.runOnMainSync { app.watch.show(Site.MUSIC) }
        for ((window, floats) in listOf(PHONE to true, FLOATING to true, TABLET to false, PHONE_TURNED to false)) {
            become(window)
            assertEquals("$window", floats, tagged("glassBar"))
        }
        become(PHONE)
        rule.onNodeWithText("Library").performClick()
        rule.waitForIdle()
        assertTrue(tagged("library"))
    }

    @Test fun theClockStaysReadableWhenASettingChanges() {
        settings = AppSettings(theme = ThemeMode.LIGHT)
        test.runOnMainSync { app.watch.show(Site.MUSIC) }
        rule.waitForIdle()
        fun black() = rule.runOnUiThread { WindowCompat.getInsetsController(rule.activity.window, rule.activity.window.decorView).isAppearanceLightStatusBars }
        assertTrue("white over Music's black", !black())
        settings = settings.copy(glassMusic = true)
        rule.waitForIdle()
        assertTrue("still white", !black())
    }

    @Test fun theVideoKeepsPlayingWithItsListBelowOrBeside() {
        play(Site.YOUTUBE, "jNQXAC9IVRw")
        rule.waitUntil(40_000) { tagged("miniPlayer") }
        rule.onNodeWithTag("miniPlayer").performClick()
        rule.waitUntil(5_000) { !tagged("miniPlayer") && tagged("videoPage") }
        assertTrue(!tagged("beside"))
        become(TABLET)
        assertTrue(tagged("beside"))
        become(FLOATING)
        assertTrue(!tagged("beside"))
        assertEquals("jNQXAC9IVRw", app.deck.queue?.item?.id)
    }

    @Test fun theCoverIsAboveOrBesideTheSongsButtons() {
        play(Site.MUSIC, "kJQP7kiw5Fk")
        rule.waitUntil(40_000) { tagged("songMini") }
        rule.onNodeWithTag("songMini").performClick()
        rule.mainClock.advanceTimeBy(1_500)
        fun box(tag: String) = rule.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
        fun controls() = rule.onNodeWithContentDescription("Shuffle", substring = true).fetchSemanticsNode().boundsInRoot
        for (window in listOf(PHONE, TABLET_UPRIGHT)) { become(window); assertTrue("$window", controls().top >= box("covers").bottom - 2) }
        for (window in listOf(TABLET, PHONE_TURNED)) { become(window); assertEquals("the pills stay where there is room", window == TABLET, rule.onAllNodesWithText("Like").fetchSemanticsNodes().isNotEmpty()); assertTrue("$window", controls().left >= box("covers").right - 2) }
        become(FLOATING)
        assertTrue("within a small window", controls().bottom < rule.onNodeWithTag("songPage").fetchSemanticsNode().boundsInRoot.bottom)
    }

    private companion object {
        val PHONE = DpSize(360.dp, 780.dp)
        val PHONE_TURNED = DpSize(780.dp, 360.dp)
        val TABLET = DpSize(1280.dp, 800.dp)
        val TABLET_UPRIGHT = DpSize(800.dp, 1280.dp)
        val FLOATING = DpSize(320.dp, 480.dp)
    }
}

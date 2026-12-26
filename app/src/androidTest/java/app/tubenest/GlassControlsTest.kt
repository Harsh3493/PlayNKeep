package app.tubenest

import android.os.Build
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.tubenest.data.AppSettings
import app.tubenest.data.ThemeMode
import app.tubenest.ui.Segmented
import app.tubenest.ui.Toggle
import app.tubenest.ui.TubeNestTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GlassControlsTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private var on by mutableStateOf(true)
    private var flips by mutableIntStateOf(0)
    private var pick by mutableStateOf("System")
    private var scrolled = { 0 }

    @Before fun show() = rule.setContent {
        TubeNestTheme(AppSettings(glass = true, theme = ThemeMode.LIGHT)) {
            val scroll = rememberScrollState()
            scrolled = { scroll.value }
            Column(Modifier.background(Color.White).verticalScroll(scroll).padding(20.dp)) {
                val flip: (Boolean) -> Unit = { on = it; flips++ }
                Row(Modifier.toggleable(on, onValueChange = flip).padding(20.dp)) { Toggle(on, flip, Modifier.testTag("switch")) }
                Segmented(listOf("System", "Light", "Dark"), pick, { it }, { pick = it }, Modifier.width(330.dp).testTag("modes"))
                Spacer(Modifier.height(3000.dp))
            }
        }
    }

    /** Colour in the middle of the knob, which sits at the right when on. */
    private fun knob() = rule.onNodeWithTag("switch", useUnmergedTree = true).captureToImage().toPixelMap().let { it[(it.width * 0.66f).toInt(), it.height / 2] }

    @Test fun heldKnobTurnsToGlassAndBack() {
        assumeTrue(Build.VERSION.SDK_INT >= 33)
        assertTrue("${knob()}", knob().red > 0.95f)
        rule.onNodeWithTag("switch", useUnmergedTree = true).performTouchInput { down(Offset(width * .66f, centerY)); advanceEventTime(400) }
        rule.mainClock.advanceTimeBy(1000)
        assertTrue("the track must show through: ${knob()}", knob().let { it.red < 0.7f && it.blue > it.red + 0.05f || it.red > it.blue + 0.2f })
        rule.onNodeWithTag("switch", useUnmergedTree = true).performTouchInput { up() }
        rule.waitForIdle()
        assertEquals(1, flips) // letting go flips it once, as on an iPhone
    }

    @Test fun switchFollowsTheFinger() {
        rule.onNodeWithTag("switch", useUnmergedTree = true).performTouchInput { down(Offset(width * .66f, centerY)); repeat(8) { moveBy(Offset(-width * .05f, 0f)) }; up() }
        rule.waitForIdle()
        assertEquals(false, on); assertEquals(1, flips)
    }

    @Test fun switchPulledHalfwayAndBackStays() {
        rule.onNodeWithTag("switch", useUnmergedTree = true).performTouchInput {
            down(Offset(width * .66f, centerY)); repeat(8) { moveBy(Offset(-width * .05f, 0f)) }; repeat(8) { moveBy(Offset(width * .05f, 0f)) }; up()
        }
        rule.waitForIdle()
        assertEquals(true, on); assertEquals(0, flips)
    }

    @Test fun switchStillWorksByTap() {
        rule.onNodeWithTag("switch", useUnmergedTree = true).performClick()
        rule.waitForIdle()
        assertEquals(false, on); assertEquals(1, flips)
    }

    @Test fun chipSlidesToAnotherChoice() {
        rule.onNodeWithTag("modes").performTouchInput { down(Offset(width / 6f, centerY)); repeat(10) { moveBy(Offset(width * .066f, 0f)) }; up() }
        rule.waitForIdle()
        assertEquals("Dark", pick)
        rule.onNodeWithText("Light").performClick()
        rule.waitForIdle()
        assertEquals("Light", pick)
    }

    /** Settings has to scroll even when the finger lands on a control. */
    @Test fun pageStillScrollsFromAControl() {
        rule.onNodeWithTag("modes").performTouchInput { down(center); repeat(10) { moveBy(Offset(0f, -30f)) }; up() }
        rule.waitForIdle()
        assertTrue(scrolled() > 100)
        assertEquals("System", pick)
    }
}

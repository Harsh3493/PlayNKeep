package app.tubenest

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.tubenest.ui.TrimBar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TrimBarTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private var start by mutableLongStateOf(0)
    private var end by mutableLongStateOf(300)

    @Before fun show() = rule.setContent {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Spacer(Modifier.height(300.dp))
            TrimBar(start, end, 300, { start = it }, { end = it }, Modifier.padding(horizontal = 10.dp).width(330.dp).testTag("bar"))
            Spacer(Modifier.height(3000.dp))
        }
    }

    /** From [dx], [dy] dp beside a handle's middle, drags [by] dp sideways while drifting [drift] dp down. */
    private fun drag(handle: String, dx: Int, dy: Int, by: Int, drift: Int = 0) = rule.onNodeWithContentDescription(handle).performTouchInput {
        down(center + Offset(dx.dp.toPx(), dy.dp.toPx()))
        repeat(10) { moveBy(Offset(by.dp.toPx() / 10, drift.dp.toPx() / 10)) }
        up()
    }

    @Test fun handlesAreLarge() = listOf("Start of the part", "End of the part").forEach {
        val b = rule.onNodeWithContentDescription(it).getBoundsInRoot()
        assertTrue("$it is ${b.width}", b.width >= 48.dp && b.bottom - b.top >= 48.dp)
    }

    /** 300 seconds over 300 dp: a second per dp, with no distance lost before it starts to move. */
    @Test fun startFollowsTheFingerFromTheFirstMove() {
        drag("Start of the part", 0, 0, 50)
        assertEquals(50f, start.toFloat(), 1.5f)
        assertEquals(300, end)
    }

    @Test fun aTouchBesideTheHandleGrabsItWithoutAJump() {
        drag("End of the part", -20, 18, -60)
        assertEquals(240f, end.toFloat(), 1.5f)
        drag("Start of the part", 20, -18, 40)
        assertEquals(40f, start.toFloat(), 1.5f)
    }

    /** A thumb never moves in a straight line; the sheet must not take over. */
    @Test fun driftingDownKeepsTheHandle() {
        drag("Start of the part", 0, 0, 50, drift = 90)
        assertEquals(50f, start.toFloat(), 1.5f)
    }

    @Test fun handlesNeverCross() {
        start = 100; end = 120
        rule.waitForIdle()
        drag("End of the part", 10, 0, -200)
        assertEquals(101, end)
        drag("Start of the part", -10, 0, -300)
        assertEquals(0, start)
    }

    /** Lying on top of each other, the direction decides which one moves. */
    @Test fun closeHandlesCanBePulledApart() {
        start = 150; end = 151
        rule.waitForIdle()
        drag("Start of the part", 0, 0, 30)
        assertEquals(150, start)
        assertEquals(181f, end.toFloat(), 2f)
        end = 151
        rule.waitForIdle()
        drag("Start of the part", 0, 0, -30)
        assertEquals(120f, start.toFloat(), 2f)
        assertEquals(151, end)
    }

    @Test fun aTapOnTheBarChangesNothing() {
        rule.onNodeWithTag("bar").performTouchInput { down(center); up() }
        assertEquals(0, start); assertEquals(300, end)
    }

    @Test fun screenReadersCanSetTheTimes() {
        rule.onNodeWithContentDescription("Start of the part").performSemanticsAction(SemanticsActions.SetProgress) { it(75f) }
        assertEquals(75, start)
    }
}

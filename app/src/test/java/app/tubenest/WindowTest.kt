package app.tubenest

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.tubenest.tube.Item
import app.tubenest.tube.What
import app.tubenest.ui.WindowShape
import app.tubenest.ui.music.SongShape
import app.tubenest.ui.tube.lines
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Phones, tablets, split screens and floating windows. */
class WindowTest {
    private fun window(w: Int, h: Int) = WindowShape(w.dp, h.dp, null)
    private fun song(w: Int, h: Int, top: Int = 24, under: Int = 24) = SongShape(w.dp, h.dp, top.dp, under.dp)

    @Test fun theBarGoesToTheSideWhereThereIsRoomOrTooLittleHeight() {
        assertFalse(window(360, 800).rail)
        assertFalse(window(360, 400).rail)
        assertTrue(window(800, 360).rail)
        assertTrue(window(800, 1280).rail)
    }

    @Test fun wideWindowsShowMoreInOneLine() {
        assertEquals(1, window(360, 800).columns(300.dp, 4))
        assertEquals(1, window(320, 480).columns(300.dp, 4))
        assertEquals(2, window(800, 1280).columns(300.dp, 4))
        assertEquals(4, window(1280, 800).columns(300.dp, 4))
        assertEquals("never more than asked for", 4, window(2560, 1440).columns(300.dp, 4))
        assertEquals("never fewer either", 3, window(320, 480).columns(150.dp, 8, 3))
    }

    @Test fun onlyWideWindowsHaveTheListBesideTheVideo() {
        assertTrue(window(1280, 800).beside)
        assertFalse(window(800, 1280).beside)
        assertFalse(window(800, 360).beside)
    }

    @Test fun entriesOfOneKindShareALineInTheirOrder() {
        val all = listOf("v1", "v2", "v3", "c1", "v4").map { Item(if (it[0] == 'c') What.CHANNEL else What.VIDEO, it, it) }
        assertEquals(listOf(listOf("v1", "v2"), listOf("v3"), listOf("c1"), listOf("v4")), lines(all, 2).map { l -> l.map { it.id } })
        assertEquals(5, lines(all, 1).size)
        assertTrue(lines(emptyList(), 3).isEmpty())
    }

    @Test fun theSongsPartsNeverCoverEachOther() {
        for (w in 320..1400 step 20) for (h in 360..1400 step 20) song(w, h).run {
            val at = "$w x $h"
            fun inside(from: Dp, to: Dp) = assertTrue(at, from <= to + 0.1.dp)
            inside(0.dp, coverX)
            inside(coverX + cover, half)
            inside(top + 48.dp, coverY)
            if (still) {
                if (bare) inside(title + 70.dp, controls) else { inside(title + 70.dp, marks); inside(marks + 36.dp, controls) }
                inside(controls + 112.dp, height - under - peek + 8.dp)
                if (sideways) inside(coverY + cover, height - under - peek)
            } else inside(coverY + cover, height - under - peek - 136.dp - 100.dp)
        }
    }

    @Test fun phonesHeldUprightLookLikeYouTubeMusic() = song(354, 792).run {
        assertFalse(sideways)
        assertFalse(low)
        assertEquals(298f, cover.value, 0.1f)
        assertEquals(84.dp, peek)
    }
}

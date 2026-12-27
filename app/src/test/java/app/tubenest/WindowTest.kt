package app.tubenest

import app.tubenest.ui.inside
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.tubenest.tube.Item
import app.tubenest.tube.What
import app.tubenest.ui.WindowShape
import app.tubenest.ui.music.SongShape
import app.tubenest.ui.music.coverPages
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

    @Test fun mixedEntriesFillTheirLines() {
        fun of(vararg ids: String) = ids.map { Item(when (it[0]) { 'c' -> What.CHANNEL; 'p' -> What.PLAYLIST; else -> What.VIDEO }, it, it) }
        fun ids(l: List<List<Item>>) = l.map { line -> line.joinToString(" ") { it.id } }
        val all = of("v1", "p1", "c1", "p2", "v2", "v3", "v4", "v5")
        assertEquals(listOf("v1 v2 v3 v4", "p1 c1", "p2", "v5"), ids(lines(all, 4, 2)))
        assertEquals("one below the other, nothing changes", all.map { it.id }, ids(lines(all, 1)))
        assertTrue(lines(emptyList(), 3).isEmpty())
    }

    @Test fun nothingMovesUpFromFarBelow() {
        val all = List(40) { Item(if (it == 0 || it == 39) What.CHANNEL else What.VIDEO, "$it", "") }
        assertEquals(listOf("0"), lines(all, 4, 2).first().map { it.id })
        assertEquals(all.map { it.id }.toSet(), lines(all, 4, 2).flatten().map { it.id }.toSet())
    }

    @Test fun theSmallWindowShowsTheVideoWithoutTheBlackBesideIt() {
        assertEquals("a wide phone in full screen", Rect(240f, 0f, 2160f, 1080f), inside(Rect(0f, 0f, 2400f, 1080f), 16f / 9))
        assertEquals("a tall phone with a Short", Rect(0f, 240f, 1080f, 2160f), inside(Rect(0f, 0f, 1080f, 2400f), 9f / 16))
        assertEquals("already its shape", Rect(0f, 100f, 1600f, 1000f), inside(Rect(0f, 100f, 1600f, 1000f), 16f / 9))
    }

    @Test fun noPageOfCoversHasRoomLeftOver() {
        fun sizes(songs: Int, across: Int, rows: Int) = coverPages(List(songs) { it }, across, rows).map { it.size }
        assertEquals("the two that are left over would sit in the room of nine", listOf(9, 9), sizes(20, 3, 3))
        assertEquals(listOf(9, 9, 9), sizes(27, 3, 3))
        assertEquals("whole rows while there is less than a page", listOf(6), sizes(8, 3, 3))
        assertEquals(listOf(3), sizes(3, 3, 3))
        assertEquals("a wide window's only row may be short", listOf(4), sizes(4, 7, 2))
        assertEquals(listOf(7), sizes(12, 7, 2))
        assertEquals("the latest come first", (0..8).toList(), coverPages(List(11) { it }, 3, 3).single())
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

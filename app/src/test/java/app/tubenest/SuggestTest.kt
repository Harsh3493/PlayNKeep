package app.tubenest

import app.tubenest.core.Site
import app.tubenest.data.Mine
import app.tubenest.data.MineItem
import app.tubenest.tube.Item
import app.tubenest.tube.Suggest
import app.tubenest.tube.What
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SuggestTest {
    private fun v(id: String) = Item(What.VIDEO, id, id)
    private fun kept(id: String, by: String?, at: Long, list: Long = Mine.HISTORY, what: What = What.VIDEO) = MineItem(list, Site.YOUTUBE, id, what, id, authorId = by, at = at)

    @Test fun takesTurnsAndLeavesOutWhatWasSeen() {
        val out = Suggest.mix(listOf(listOf(v("a1"), v("a2"), v("a3")), listOf(v("seen"), v("b1")), emptyList(), listOf(v("a1"), v("c1"))), setOf("seen"))
        assertEquals(listOf("a1", "b1", "c1", "a2", "a3"), out.map { it.id })
        assertEquals(2, Suggest.mix(listOf(listOf(v("a"), v("b"), v("c"))), emptySet(), 2).size)
        assertTrue(Suggest.mix(listOf(listOf(Item(What.CHANNEL, "x", "x"))), emptySet()).isEmpty())
    }

    @Test fun startsFromTheLatestOfDifferentChannels() {
        val all = listOf(kept("1", "A", 10), kept("2", "A", 30), kept("3", "B", 20), kept("4", null, 5, Mine.LIKES), kept("sub", "C", 99, Mine.SUBSCRIPTIONS, What.CHANNEL), kept("word", null, 98, Mine.SEARCHES))
        assertEquals(listOf("2", "3", "4"), Suggest.seeds(all))
    }

    @Test fun agesInHours() {
        assertEquals(48.0, Suggest.age("5K views · 2 days ago")!!, 0.0)
        assertTrue(Suggest.age("1 minute ago")!! < Suggest.age("1 hour ago")!!)
        assertNull(Suggest.age("5 हज़ार बार देखा गया")); assertNull(Suggest.age(""))
    }

    @Test fun goesOnWhereItStopped() {
        val m = kept("1", null, 1)
        assertEquals(60_000, m.copy(positionMs = 60_000, durationMs = 300_000).resumeMs)
        assertEquals(0, m.copy(positionMs = 5_000, durationMs = 300_000).resumeMs)
        assertEquals("nearly over", 0, m.copy(positionMs = 295_000, durationMs = 300_000).resumeMs)
    }
}

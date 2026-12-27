package app.tubenest

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.tubenest.core.Site
import app.tubenest.tube.Item
import app.tubenest.tube.What
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** The order of the queue. Whether anything can really be played doesn't matter here. */
@RunWith(AndroidJUnit4::class)
class DeckTest {
    private val test = InstrumentationRegistry.getInstrumentation()
    private val app = App.of(test.targetContext)
    private val deck = app.deck
    private fun v(id: String) = Item(What.VIDEO, id, id)
    private val ids get() = deck.queue!!.items.map { it.id }
    private val now get() = deck.queue!!.item.id
    /** All in one go, so that nothing that is still loading comes between. */
    private fun main(what: () -> Unit) = test.runOnMainSync(what)

    @After fun close() = main { deck.close(); app.watch.clear() }

    private fun abcd(at: Int = 1) = deck.play(Site.YOUTUBE, listOf(v("a"), v("b"), Item(What.CHANNEL, "x", "x"), v("c"), v("b"), v("d")), at)

    @Test fun takesOnlyWhatPlaysAndEverythingOnce() = main {
        abcd()
        assertEquals(listOf("a", "b", "c", "d"), ids)
        assertEquals("b", now)
        assertEquals("c", deck.upNext?.id)
    }

    @Test fun movingAndRemovingKeepWhatPlays() = main {
        abcd()
        deck.move(1, 3); assertEquals(listOf("a", "c", "d", "b"), ids); assertEquals("b", now)
        deck.move(0, 3); assertEquals("b", now)
        deck.remove(0); assertEquals("b", now)
        val at = deck.queue!!.at
        deck.remove(at); assertEquals("what plays can't be taken out", "b", now)
        deck.remove(99)
        assertEquals(3, ids.size)
    }

    @Test fun addedOnesComeNextOrLastButNeverTwice() = main {
        abcd()
        deck.add(Site.YOUTUBE, v("n"), true); assertEquals(listOf("a", "b", "n", "c", "d"), ids)
        deck.add(Site.YOUTUBE, v("a"), false); assertEquals(listOf("b", "n", "c", "d", "a"), ids)
        assertEquals("b", now)
        deck.extend(listOf(v("a"), v("z"))); assertEquals("z", ids.last()); assertEquals(6, ids.size)
    }

    @Test fun shufflingStartsWithWhatPlaysAndCanBeUndone() = main {
        abcd(3)
        deck.shuffle(true)
        assertTrue(deck.shuffled)
        assertEquals(0, deck.queue!!.at)
        assertEquals(setOf("a", "b", "c", "d"), ids.toSet())
        val playing = now
        deck.shuffle(false)
        assertEquals(listOf("a", "b", "c", "d"), ids)
        assertEquals(playing, now)
    }

    @Test fun theSleepTimerEndsWithTheQueue() = main {
        abcd()
        deck.sleepIn(0); assertEquals(Long.MAX_VALUE, deck.sleepAt)
        deck.sleepIn(30); assertTrue(deck.sleepAt!! in System.currentTimeMillis()..System.currentTimeMillis() + 31 * 60_000)
        deck.close()
        assertNull(deck.queue)
        assertNull(deck.sleepAt)
    }
}

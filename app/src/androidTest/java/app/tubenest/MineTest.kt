package app.tubenest

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.tubenest.core.Site
import app.tubenest.data.Db
import app.tubenest.data.Mine
import app.tubenest.tube.Item
import app.tubenest.tube.What
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** What the person keeps, in a database of its own that is gone afterwards. */
@RunWith(AndroidJUnit4::class)
class MineTest {
    private val db = Room.inMemoryDatabaseBuilder(InstrumentationRegistry.getInstrumentation().targetContext, Db::class.java).build()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val mine = Mine(db.mine(), scope)

    /** Reads that were cancelled have to end first, or they find the database closed. */
    @After fun close() { runBlocking { scope.coroutineContext.job.cancelAndJoin() }; db.close() }

    private fun video(id: String) = Item(What.VIDEO, id, "Video $id")
    private fun ids(list: Long, site: Site = Site.YOUTUBE, check: (List<String>) -> Boolean): List<String> = runBlocking { withTimeout(5_000) { mine.of(list, site).first { l -> check(l.map { it.id }) } } }.map { it.id }

    @Test fun likingTwiceTakesItBack() {
        mine.toggle(Mine.LIKES, Site.YOUTUBE, video("a"))
        ids(Mine.LIKES) { it == listOf("a") }
        assertTrue(mine.has(Mine.LIKES, Site.YOUTUBE, "a"))
        assertFalse("the sites are apart", mine.has(Mine.LIKES, Site.MUSIC, "a"))
        mine.toggle(Mine.LIKES, Site.YOUTUBE, video("a"))
        ids(Mine.LIKES) { it.isEmpty() }
    }

    @Test fun aPausedHistoryStaysAsItWas() {
        mine.watched(Site.YOUTUBE, video("before"))
        ids(Mine.HISTORY) { it.size == 1 }
        mine.paused = setOf(mine.pauseKey(Mine.HISTORY, Site.YOUTUBE), mine.pauseKey(Mine.SEARCHES, Site.MUSIC))
        mine.watched(Site.YOUTUBE, video("paused"))
        mine.searched(Site.MUSIC, "paused")
        // The other histories go on, and show that the two above have had their turn.
        mine.watched(Site.MUSIC, video("song"))
        mine.searched(Site.YOUTUBE, "word")
        ids(Mine.HISTORY, Site.MUSIC) { it == listOf("song") }
        ids(Mine.SEARCHES) { it == listOf("word") }
        assertEquals(listOf("before"), ids(Mine.HISTORY) { true })
        assertTrue(ids(Mine.SEARCHES, Site.MUSIC) { true }.isEmpty())
    }

    @Test fun clearingOneHistoryLeavesTheRest() {
        mine.watched(Site.YOUTUBE, video("a"))
        mine.searched(Site.YOUTUBE, "word")
        mine.add(Mine.LIKES, Site.YOUTUBE, video("a"))
        ids(Mine.HISTORY) { it.size == 1 }; ids(Mine.SEARCHES) { it.size == 1 }; ids(Mine.LIKES) { it.size == 1 }
        mine.clear(Mine.HISTORY, Site.YOUTUBE)
        ids(Mine.HISTORY) { it.isEmpty() }
        assertEquals(1, ids(Mine.SEARCHES) { true }.size)
        mine.forget()
        ids(Mine.SEARCHES) { it.isEmpty() }
        assertEquals("likes are not history", 1, ids(Mine.LIKES) { true }.size)
    }

    @Test fun aPlaylistGoesWithWhatIsInIt() {
        mine.newList(Site.YOUTUBE, "Evening", video("a"))
        val list = runBlocking { withTimeout(5_000) { mine.lists(Site.YOUTUBE).first { it.isNotEmpty() } } }.single()
        assertEquals("Evening", list.name)
        ids(list.id) { it == listOf("a") }
        mine.deleteList(list)
        ids(list.id) { it.isEmpty() }
        runBlocking { withTimeout(5_000) { mine.lists(Site.YOUTUBE).first { it.isEmpty() } } }
    }

    @Test fun remembersHowFarAVideoWasWatched() {
        mine.watched(Site.YOUTUBE, video("a"))
        ids(Mine.HISTORY) { it.size == 1 }
        mine.position(Site.YOUTUBE, "a", 120_000, 600_000)
        runBlocking { withTimeout(5_000) { mine.of(Mine.HISTORY, Site.YOUTUBE).first { it.single().positionMs == 120_000L } } }
        assertEquals(120_000, mine.resumeAt(Site.YOUTUBE, "a"))
    }
}

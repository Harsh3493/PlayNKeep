package app.tubenest

import app.tubenest.core.Site
import app.tubenest.data.Mine
import app.tubenest.data.MineItem
import app.tubenest.tube.Item
import app.tubenest.tube.What
import app.tubenest.ui.link
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ItemsTest {
    private fun watched(at: Long, of: Long) = MineItem(Mine.HISTORY, Site.YOUTUBE, "v", What.VIDEO, "v", positionMs = at, durationMs = of).resumeMs

    @Test fun goesOnWhereItStoppedUnlessItHadOnlyBegunOrWasNearlyOver() {
        assertEquals(0, watched(10_000, 600_000))
        assertEquals(300_000, watched(300_000, 600_000))
        assertEquals(0, watched(590_000, 600_000))
        assertEquals(0, watched(0, 0))
    }

    @Test fun everyKindHasAnAddressThatCanBeSharedAndDownloaded() {
        fun link(what: What, list: String? = null, site: Site = Site.YOUTUBE) = Item(what, "ID", "", list = list).link(site)
        assertEquals("https://www.youtube.com/watch?v=ID", link(What.VIDEO))
        assertEquals("https://music.youtube.com/watch?v=ID", link(What.SONG, site = Site.MUSIC))
        assertEquals("https://www.youtube.com/playlist?list=ID", link(What.PLAYLIST))
        assertEquals("https://music.youtube.com/playlist?list=OLAK", link(What.ALBUM, "OLAK", Site.MUSIC))
        assertEquals("https://music.youtube.com/browse/ID", link(What.ALBUM, site = Site.MUSIC))
        assertEquals("https://www.youtube.com/channel/ID", link(What.CHANNEL))
    }

    @Test fun onlyVideosShortsAndSongsPlay() {
        assertEquals(setOf(What.VIDEO, What.SHORT, What.SONG), What.entries.filter { Item(it, "x", "x").playable }.toSet())
        assertTrue(Item(What.SONG, "x", "x").playable)
        assertFalse(Item(What.GENRE, "x", "x").playable)
    }
}

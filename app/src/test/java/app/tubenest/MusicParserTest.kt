package app.tubenest

import app.tubenest.tube.Layout
import app.tubenest.tube.MusicParser
import app.tubenest.tube.What
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Reads real answers, saved without signing in. */
class MusicParserTest {
    private fun answer(name: String) = JSONObject(javaClass.getResource("/tube/$name.json")!!.readText())
    private fun feed(name: String) = MusicParser.feed(answer(name))

    @Test fun home() {
        val f = feed("m-home")
        assertEquals(11, f.chips.size); assertEquals("Podcasts", f.chips.first().label); assertNotNull(f.chips.first().params); assertNotNull(f.next)
        val songs = f.shelves.first { it.title == "Song mixes" }
        assertEquals(20, songs.items.size); assertEquals(Layout.PAGES, songs.layout)
        val s = songs.items.first()
        assertEquals(What.SONG, s.what); assertEquals("BmRX2g6-iQI", s.id); assertTrue(s.by.startsWith("Sai Abhyankkar, Nargis Teji")); assertNotNull(s.image)
        val lists = f.shelves.first { it.layout == Layout.ROW }
        assertEquals(10, lists.items.size); assertEquals(What.PLAYLIST, lists.items.first().what); assertEquals("RDCLAK5uy_n9Fbdw7e6ap-98_A-8JYBmPv64v-Uaq1g", lists.items.first().id)
    }

    @Test fun search() {
        val f = feed("m-search")
        val top = f.shelves.first().items.first()
        assertEquals(What.ARTIST, top.what); assertEquals("Arijit Singh", top.title); assertEquals("UCDxKh1gFWeYsqePvgVzmPoQ", top.id)
        val song = f.items.first { it.id == "XPDec1vxj6s" }
        assertEquals("Tu Mil Jaaye", song.title); assertEquals("5:16", song.length)
        assertEquals(9, f.chips.size); assertTrue(f.chips.any { it.label == "Songs" && it.params != null })
        assertTrue("other kinds too", f.items.map { it.what }.toSet().containsAll(setOf(What.SONG, What.ARTIST)))
    }

    @Test fun suggestions() {
        val (words, items) = MusicParser.suggestions(answer("m-suggest"))
        assertEquals(6, words.size); assertEquals("arijit singh", words.first()); assertEquals(5, items.size)
    }

    @Test fun queue() {
        val s = MusicParser.song(answer("m-next"))
        assertEquals(50, s.queue.size); assertEquals("O Paalanhaare", s.queue.first().title); assertEquals("5:19", s.queue.first().length); assertTrue(s.queue.first().by.startsWith("Lata Mangeshkar"))
        assertEquals("MPLYt_TeNNqIVw9cn-7", s.lyrics); assertEquals("MPTRt_TeNNqIVw9cn-7", s.related); assertNotNull(s.next)
        assertEquals(listOf("All", "Popular", "Discover", "Deep cuts"), s.tunes.take(4).map { it.label }); assertTrue(s.tunes.all { it.list.isNotEmpty() })
    }

    @Test fun lyrics() {
        val (text, source) = MusicParser.lyrics(answer("m-lyrics"))!!
        assertTrue(text.lines().size > 5); assertEquals("Source: Musixmatch", source)
        assertNull(MusicParser.lyrics(JSONObject("{}")))
    }

    @Test fun artistAlbumAndPlaylist() {
        val a = feed("m-artist")
        assertEquals("Arijit Singh", a.header!!.title); assertNotNull(a.header!!.image)
        assertEquals("Top songs", a.shelves.first().title); assertNotNull(a.shelves.first().more)
        assertTrue(a.shelves.any { s -> s.items.any { it.what == What.ALBUM } })
        val b = feed("m-album")
        assertEquals("OLAK5uy_mH8Np3ROVZBiaWUeaBziiVybndda3jruA", b.header!!.list); assertEquals("NElEoGw2auU", b.items.first().id)
        val p = feed("m-playlist")
        assertEquals("Bollywood Hitlist", p.header!!.title); assertTrue("${p.items.size}", p.items.size >= 50); assertTrue(p.items.first().length.contains(':'))
    }

    @Test fun moodsChartsNewAndRelated() {
        val m = feed("m-moods")
        assertEquals(49, m.items.size); assertTrue(m.items.all { it.what == What.GENRE && it.params != null && it.color != null }); assertEquals(Layout.GRID, m.shelves.first().layout)
        assertTrue(feed("m-charts").items.any { it.what == What.ARTIST }); assertTrue(feed("m-new").items.any { it.what == What.ALBUM })
        assertTrue(feed("m-related").shelves.size > 2)
    }

    @Test fun somethingUnknownLeavesTheRest() {
        val f = MusicParser.feed(JSONObject("""{"contents":[{"strangeRenderer":{"x":[null,1]}},{"musicTwoRowItemRenderer":{}},{"musicResponsiveListItemRenderer":{"flexColumns":[{"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"T"}]}}}],"playlistItemData":{"videoId":"abcdefghijk"}}}]}"""))
        assertEquals(listOf("abcdefghijk"), f.items.map { it.id }); assertTrue(MusicParser.song(JSONObject("{}")).run { queue.isEmpty() && tunes.isEmpty() })
    }
}

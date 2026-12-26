package app.tubenest

import app.tubenest.tube.Layout
import app.tubenest.tube.TubeParser
import app.tubenest.tube.What
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Reads real answers, saved without signing in. */
class TubeParserTest {
    private fun answer(name: String) = JSONObject(javaClass.getResource("/tube/$name.json")!!.readText())
    private fun feed(name: String) = TubeParser.feed(answer(name))

    @Test fun search() {
        val f = feed("yt-search")
        val videos = f.items.filter { it.what == What.VIDEO }
        assertEquals(18, videos.size)
        val v = videos.first { it.id == "O5gwxm3NxFU" }
        assertEquals("ABT Lofi Music", v.by); assertEquals("UCfAI7E7zUUTI1SXrhXy3CMQ", v.byId); assertEquals("83M views · 2 years ago", v.info); assertEquals("1:00:52", v.length)
        assertTrue(v.avatar!!.startsWith("https://")); assertNotNull(f.next)
        val shorts = f.shelves.filter { it.layout == Layout.ROW }
        assertEquals(8, shorts.sumOf { it.items.size }); assertTrue(shorts.all { s -> s.items.all { it.what == What.SHORT && it.title.isNotEmpty() } })
        assertTrue(f.chips.map { it.label }.containsAll(listOf("All", "Channels", "Playlists")))
        assertEquals("All", f.chips.single { it.selected }.label)
    }

    @Test fun searchForChannelsAndPlaylists() {
        val c = feed("yt-search-channels").items.first()
        assertEquals(What.CHANNEL, c.what); assertEquals("Arijit Singh", c.title); assertEquals("6.67M subscribers", c.info); assertEquals("@Official_ArijitSingh", c.by)
        val p = feed("yt-search-lists").items.first { it.what == What.PLAYLIST }
        assertEquals("PLByRsCddYrUk", p.id); assertEquals("Sony Music India", p.by); assertEquals("10 videos", p.info)
    }

    @Test fun video() {
        val a = TubeParser.about(answer("yt-next"))
        assertEquals("Luis Fonsi - Despacito ft. Daddy Yankee", a.title); assertEquals("9.2B views", a.views); assertEquals("9y ago", a.age); assertEquals("56M", a.likes)
        assertEquals("Luis Fonsi", a.channel!!.title); assertTrue(a.channel!!.id.startsWith("UC")); assertNotNull(a.channel!!.image)
        assertTrue(a.description.startsWith("“Despacito” disponible")); assertNotNull(a.comments)
        assertEquals("Despacito 2027 January??? 🫡", a.firstComment!!.text)
        assertEquals(11, a.related.items.count { it.what == What.VIDEO }); assertEquals(1, a.related.items.count { it.what == What.PLAYLIST && it.list != null })
        assertNotNull(a.related.next)
    }

    @Test fun comments() {
        val c = TubeParser.comments(answer("yt-comments"))
        assertEquals(20, c.items.size); assertNotNull(c.next)
        val first = c.items.first()
        assertEquals("90", first.likes); assertEquals("4 hours ago", first.age); assertEquals("6 replies", first.replies); assertNotNull(first.more)
        assertTrue(c.items.all { it.text.isNotEmpty() && it.by.startsWith("@") })
    }

    @Test fun channel() {
        val f = feed("yt-channel")
        assertEquals("LuisFonsiVEVO", f.header!!.title); assertEquals("@LuisFonsiVEVO", f.header!!.by); assertNotNull(f.header!!.image); assertNotNull(f.header!!.banner); assertEquals("733 videos", f.header!!.info)
        assertEquals(listOf("Home", "Videos", "Playlists"), f.chips.map { it.label })
        assertEquals("Videos", f.shelves.first { it.title.isNotEmpty() }.title); assertNotNull(f.shelves.first { it.title == "Videos" }.more)
        val v = feed("yt-channel-videos")
        assertTrue("${v.items.size}", v.items.size >= 25); assertNotNull(v.next); assertEquals("Videos", v.chips.single { it.selected }.label)
        assertEquals(17, feed("yt-channel-lists").items.count { it.what == What.PLAYLIST })
    }

    @Test fun playlist() {
        val f = feed("yt-playlist")
        assertEquals("Popular Music Videos", f.header!!.title); assertEquals("Music", f.header!!.by); assertEquals("PLFgquLnL59alCl_2TQvOiD5Vgm1hCaGSI", f.header!!.list)
        assertEquals(20, f.items.size); assertNotNull(f.next)
        val v = f.items.first()
        assertEquals("fOT0BUpITw8", v.id); assertEquals("Peso Pluma", v.by); assertEquals("3:55", v.length); assertEquals(What.VIDEO, v.what)
    }

    @Test fun furtherPartsOfAPlaylist() {
        val f = TubeParser.feed(JSONObject("""{"contents":{"singleColumnBrowseResultsRenderer":{}},"onResponseReceivedActions":[{"appendContinuationItemsAction":{"continuationItems":[{"compactVideoRenderer":{"videoId":"abcdefghijk","title":{"simpleText":"T"}}},{"continuationItemViewModel":{"continuationCommand":{"innertubeCommand":{"continuationCommand":{"token":"more"}}}}}]}}]}"""))
        assertEquals(listOf("abcdefghijk"), f.items.map { it.id }); assertEquals("more", f.next)
    }

    @Test fun mix() {
        val v = { id: String -> "{\"playlistPanelVideoRenderer\":{\"videoId\":\"$id\",\"title\":{\"runs\":[{\"text\":\"T $id\"}]},\"lengthText\":{\"runs\":[{\"text\":\"3:34\"}]}}}" }
        val items = TubeParser.mix(JSONObject("{\"contents\":{\"singleColumnWatchNextResults\":{\"playlist\":{\"playlist\":{\"contents\":[${v("abcdefghijk")},{\"other\":{}},${v("bbcdefghijk")}]}}}}}"))
        assertEquals(listOf("abcdefghijk", "bbcdefghijk"), items.map { it.id }); assertEquals("3:34", items.first().length); assertTrue(TubeParser.mix(JSONObject("{}")).isEmpty())
    }

    @Test fun somethingUnknownLeavesTheRest() {
        val f = TubeParser.feed(JSONObject("""{"contents":{"new":[{"brandNewRenderer":{"x":[1,null,"a"]}},{"videoRenderer":{"title":{}}},{"compactVideoRenderer":{"videoId":"abcdefghijk","title":{"simpleText":"T"}}}]}}"""))
        assertEquals(listOf("abcdefghijk"), f.items.map { it.id })
        assertTrue(TubeParser.feed(JSONObject("{}")).shelves.isEmpty()); assertTrue(TubeParser.comments(JSONObject("{}")).items.isEmpty()); assertEquals("", TubeParser.about(JSONObject("{}")).title)
    }
}

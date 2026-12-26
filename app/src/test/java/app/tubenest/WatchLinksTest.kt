package app.tubenest

import app.tubenest.core.Links
import app.tubenest.core.Playing
import app.tubenest.core.Site
import app.tubenest.core.WatchLinks
import app.tubenest.core.WatchLinks.Where.IGNORE
import app.tubenest.core.WatchLinks.Where.INSIDE
import app.tubenest.core.WatchLinks.Where.OUTSIDE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchLinksTest {
    private fun all(where: WatchLinks.Where, vararg urls: String) = urls.forEach { assertEquals(it, where, WatchLinks.where(it)) }

    @Test fun youtubeAndSignInOpenInside() = all(
        INSIDE, "https://m.youtube.com/watch?v=jNQXAC9IVRw", "https://www.youtube.com/", "https://youtu.be/jNQXAC9IVRw", "https://music.youtube.com/search?q=a+b",
        "https://consent.youtube.com/m?continue=x", "https://accounts.google.com/ServiceLogin", "https://accounts.google.co.in/x", "https://M.YouTube.com/",
        "https://m.youtube.com/results?search_query=a|b", // not a valid address by the book, but browsers use them
    )

    @Test fun everythingElseOnTheWebOpensOutside() = all(
        OUTSIDE, "https://example.com/", "http://m.youtube.com/", "https://youtube.com.evil.com/", "https://evil.com/youtube.com", "https://notyoutube.com/", "https://evil.com#@m.youtube.com/",
        "https://accounts.google.com.evil.com/", "https://www.google.com/search?q=x", "https://www.youtube.com/redirect?q=https%3A%2F%2Fshop.com", "https://m.youtube.com@evil.com/",
    )

    @Test fun otherAppsAreIgnored() = all(IGNORE, "intent://www.youtube.com/#Intent;package=com.google.android.youtube;end", "vnd.youtube:jNQXAC9IVRw", "market://details?id=x", "javascript:alert(1)", "file:///data/x", "", "about:blank")

    @Test fun onlyTheTwoSitesGetScripts() {
        assertTrue(Site.YOUTUBE.engine.startsWith("https://m.youtube.com"))
        assertEquals(setOf("https://m.youtube.com", "https://www.youtube.com", "https://music.youtube.com"), WatchLinks.ORIGINS)
    }

    private val json = """{"id":"7BRb4x9SWKk","list":"","title":"O Paalanhaare","author":"Lata Mangeshkar","playing":true,"position":5.5,"duration":319.2,"wide":true}"""

    @Test fun readsWhatThePageSays() {
        val p = Playing.parse(Site.MUSIC, json)!!
        assertEquals("O Paalanhaare", p.title)
        assertEquals(5_500, p.positionMs)
        assertEquals(319_200, p.durationMs)
        assertNull(p.list)
        assertTrue(p.playing)
        assertTrue(p.wide)
    }

    @Test fun nothingPlayingOrNonsenseIsNull() {
        assertNull(Playing.parse(Site.YOUTUBE, """{"id":""}"""))
        assertNull(Playing.parse(Site.YOUTUBE, """{"id":"../../etc/pw"}"""))
        assertNull(Playing.parse(Site.YOUTUBE, "nonsense"))
        assertNull(Playing.parse(Site.YOUTUBE, null))
    }

    @Test fun liveVideosHaveNoLength() = assertEquals(0L, Playing.parse(Site.YOUTUBE, """{"id":"7BRb4x9SWKk","duration":null,"position":3}""")!!.durationMs)

    /** The download sheet must understand the link of whatever plays. */
    @Test fun theLinkWorksInTheDownloadSheet() {
        val song = Links.shared(Playing.parse(Site.MUSIC, json)!!.link)!!
        assertEquals("7BRb4x9SWKk", song.videoId)
        assertTrue(song.music)
        assertNull(song.playlistId)
        val listed = Links.shared(Playing.parse(Site.YOUTUBE, json.replace("\"list\":\"\"", "\"list\":\"PLabc_123\""))!!.link)!!
        assertEquals("PLabc_123", listed.playlistId)
        assertFalse(listed.music)
        assertNull("a mix never ends", Links.shared(Playing.parse(Site.YOUTUBE, json.replace("\"list\":\"\"", "\"list\":\"RD7BRb4x9SWKk\""))!!.link)!!.playlistId)
        assertNull(Playing.parse(Site.YOUTUBE, json.replace("\"list\":\"\"", "\"list\":\"a&b c\""))!!.list)
    }
}

package app.tubenest

import app.tubenest.tube.Target
import app.tubenest.tube.at
import app.tubenest.tube.find
import app.tubenest.tube.list
import app.tubenest.tube.page
import app.tubenest.tube.picture
import app.tubenest.tube.str
import app.tubenest.tube.text
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JsonTest {
    private val o = JSONObject("""{"a":{"b":[{"c":"one"},{"c":"two"}],"none":null,"empty":""}}""")

    @Test fun stepsInsideByNameAndPosition() {
        assertEquals("one", o.str("a", "b", 0, "c"))
        assertEquals("two", o.str("a", "b", -1, "c"))
        assertEquals(2, o.list("a", "b").size)
    }

    @Test fun whatIsNotThereIsNullInsteadOfAnError() {
        assertNull(o.at("a", "b", 7, "c"))
        assertNull(o.at("x", 0, "y"))
        assertNull(o.at("a", "none"))
        assertNull(o.str("a", "empty"))
        assertTrue(o.list("a", "c").isEmpty())
        assertNull((null as Any?).at("a"))
    }

    @Test fun readsEveryKindOfText() {
        assertEquals("plain", JSONObject("""{"t":"plain"}""").text("t"))
        assertEquals("simple", JSONObject("""{"t":{"simpleText":"simple"}}""").text("t"))
        assertEquals("two runs", JSONObject("""{"t":{"runs":[{"text":"two "},{"text":"runs"}]}}""").text("t"))
        assertEquals("content", JSONObject("""{"t":{"content":"content"}}""").text("t"))
        assertEquals("", o.text("nowhere"))
    }

    @Test fun takesTheLargestPictureWithACompleteAddress() {
        val p = JSONObject("""{"thumbnails":[{"url":"//i.example/s","width":60},{"url":"//i.example/l","width":600},{"url":"//i.example/m","width":200}]}""")
        assertEquals("https://i.example/l", p.picture())
        assertNull(o.picture("a"))
    }

    @Test fun findsTheNearestAndReadsPages() {
        assertEquals("near", JSONObject("""{"x":{"y":{"k":"far"}},"z":{"k":"near"}}""").find("k"))
        assertEquals(Target("UC1", "p"), JSONObject("""{"browseEndpoint":{"browseId":"UC1","params":"p"}}""").page())
        assertNull(o.page())
    }
}

package app.tubenest

import android.os.Handler
import android.os.Looper
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.tubenest.core.AdRules
import org.json.JSONObject
import org.json.JSONTokener
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Runs clean.js on a small page of its own with made-up answers like YouTube's. */
@RunWith(AndroidJUnit4::class)
class AdRemovalTest {
    private val test = InstrumentationRegistry.getInstrumentation()

    private fun page(rules: String, script: String): JSONObject {
        val clean = test.targetContext.assets.open("watch/clean.js").bufferedReader().readText()
        val html = "<html><body><ytm-ad-slot-renderer id=ad>ad</ytm-ad-slot-renderer><ytm-reel-shelf-renderer id=shorts>s</ytm-reel-shelf-renderer>" +
            "<script>(() => { const RULES = $rules; const HIDE_SHORTS = true;\n$clean\n})()</script><script>var out = {}; $script</script></body></html>"
        val done = CountDownLatch(1)
        var result = ""
        test.runOnMainSync {
            WebView(test.targetContext).apply {
                settings.javaScriptEnabled = true
                webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView, url: String?) {
                        Handler(Looper.getMainLooper()).postDelayed({ evaluateJavascript("JSON.stringify(out)") { result = it; destroy(); done.countDown() } }, 500)
                    }
                }
                loadDataWithBaseURL("https://m.youtube.com/", html, "text/html", "utf-8", null)
            }
        }
        assertTrue(done.await(15, TimeUnit.SECONDS))
        return JSONObject(JSONTokener(result).nextValue() as String)
    }

    private val answer = """{"adPlacements":[1],"playerAds":[1],"adSlots":[1],"videoDetails":{"videoId":"x"}}"""
    private val builtIn = AdRules.write(AdRules.BUILT_IN)

    @Test fun adsAreCutOutHoweverTheAnswerArrives() {
        val o = page(
            builtIn,
            """
            out.parsed = Object.keys(JSON.parse('$answer'));
            out.nested = Object.keys(JSON.parse('{"playerResponse":$answer}').playerResponse);
            var ytInitialPlayerResponse = $answer; out.global = Object.keys(ytInitialPlayerResponse).filter(k => ytInitialPlayerResponse[k] !== undefined);
            new Response('$answer').json().then(r => { out.fetched = Object.keys(r); });
            out.shorts = JSON.parse('{"entries":[{"command":{"reelWatchEndpoint":{"adClientParams":{"isAd":true}}}},{"command":{"reelWatchEndpoint":{"videoId":"y"}}}]}').entries.length;
            """,
        )
        for (key in listOf("parsed", "nested", "global", "fetched")) assertEquals(key, """["videoDetails"]""", o.getJSONArray(key).toString())
        assertEquals("only the ad between Shorts goes", 1, o.getInt("shorts"))
    }

    @Test fun everythingElseStaysAsItWas() {
        val o = page(builtIn, """out.same = JSON.stringify(JSON.parse('{"a":[1,{"b":null}],"entries":[{"c":1}],"adPlacement":2}')); out.number = JSON.parse('5'); try { JSON.parse('{') } catch (e) { out.error = e.name }""")
        assertEquals("""{"a":[1,{"b":null}],"entries":[{"c":1}],"adPlacement":2}""", o.getString("same"))
        assertEquals(5, o.getInt("number"))
        assertEquals("SyntaxError", o.getString("error"))
    }

    /** Cutting ads out of an answer makes YouTube hold the video back, so it's asked for without them. */
    @Test fun videosAreAskedForWithoutAds() {
        val o = page(
            builtIn,
            """
            const ask = { videoId: 'x', context: { client: {} }, playbackContext: { a: 1 } };
            out.params = JSON.parse(JSON.stringify(ask)).params; out.untouched = !('params' in ask);
            out.kept = JSON.parse(JSON.stringify({ ...ask, params: 'own' })).params;
            out.other = JSON.stringify({ videoId: 'x', context: {} }); out.pretty = JSON.stringify([1], null, 1);
            """,
        )
        assertEquals("eAFgAQ", o.getString("params"))
        assertTrue(o.getBoolean("untouched"))
        assertEquals("own", o.getString("kept"))
        assertEquals("""{"videoId":"x","context":{}}""", o.getString("other"))
        assertEquals("[\n 1\n]", o.getString("pretty"))
    }

    @Test fun adsAndShortsAreHidden() {
        val o = page(builtIn, "const see = (id) => getComputedStyle(document.getElementById(id)).display; out.ad = see('ad'); out.shorts = see('shorts'); document.documentElement.classList.remove('nest-no-shorts'); out.shown = see('shorts');")
        assertEquals("none", o.getString("ad"))
        assertEquals("none", o.getString("shorts"))
        assertFalse(o.getString("shown") == "none")
    }
}

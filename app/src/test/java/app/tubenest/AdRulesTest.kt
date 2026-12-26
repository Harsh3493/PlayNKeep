package app.tubenest

import app.tubenest.core.AdRules
import app.tubenest.core.AdRules.Rule
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AdRulesTest {
    private fun rules(vararg lines: String) = AdRules.parse(lines.joinToString("\n"))

    @Test fun keepsTheLinesForThePhoneSites() = assertEquals(
        listOf(Rule("json-prune", listOf("playerAds adSlots")), Rule("set", listOf("ytInitialPlayerResponse.playerAds", "undefined"))),
        rules(
            "! a comment", "example.com##+js(json-prune, ads)", "www.youtube.com##+js(json-prune, desktopOnly)", "||ads.com^",
            "m.youtube.com,music.youtube.com##+js(json-prune, playerAds adSlots)",
            "youtube.com##+js(set, ytInitialPlayerResponse.playerAds, undefined)",
            "youtube.com##.some-ad", "notyoutube.com##+js(json-prune, x)",
        ),
    )

    @Test fun emptyArgumentsKeepTheirPlace() = assertEquals(
        listOf(Rule("json-prune-fetch-response", listOf("a.[-].isAd b", "", "propsToMatch", "url:/reel_watch_sequence?"))),
        rules("m.youtube.com##+js(json-prune-fetch-response, a.[-].isAd b, , propsToMatch, url:/reel_watch_sequence?)"),
    )

    @Test fun commasInsideAnArgumentAreEscaped() =
        assertEquals(listOf(Rule("json-prune", listOf("a,b", "c"))), rules("""m.youtube.com##+js(json-prune, a\,b, c)"""))

    /** Whatever could run or insert code of its own is left out, and so is what this app doesn't know. */
    @Test fun refusesCodeAndUnknownFunctions() = assertTrue(
        rules(
            "m.youtube.com##+js(trusted-replace-fetch-response, a, <script>)", "m.youtube.com##+js(rpnt, script, a, alert(1))", "m.youtube.com##+js(set, a.b, alert(1))",
            "m.youtube.com##+js(set, a.b, https://evil.com)", "m.youtube.com##+js(set, a b(), true)", "m.youtube.com##+js(json-prune)", "m.youtube.com##+js()", "m.youtube.com##+js(", "m.youtube.com#%#alert(1)",
            "m.youtube.com##+js(set, a.__proto__.b, true)", "m.youtube.com##+js(json-prune, a.constructor.b)",
        ).isEmpty(),
    )

    @Test fun exceptionsTakeRulesAway() {
        val rule = "m.youtube.com,music.youtube.com##+js(json-prune, a)"
        assertTrue(rules(rule, "m.youtube.com#@#+js(json-prune, a)").isEmpty())
        assertTrue(rules("youtube.com#@#+js(json-prune, a)", rule).isEmpty())
        assertTrue(rules(rule, "m.youtube.com#@#+js()").isEmpty())
        assertEquals(1, rules(rule, "example.com#@#+js(json-prune, a)").size)
    }

    @Test fun conditionsAreFollowed() {
        fun line(n: String) = "m.youtube.com##+js(json-prune, $n)"
        assertEquals(
            listOf("mobile", "notSafari", "elseTaken", "both"),
            rules(
                "!#if env_mobile", line("mobile"), "!#endif", "!#if !env_safari", line("notSafari"), "!#endif",
                "!#if env_firefox", line("firefox"), "!#if env_mobile", line("nested"), "!#endif", "!#else", line("elseTaken"), "!#endif",
                "!#if env_chromium && !cap_html_filtering", line("both"), "!#endif", "!#if ext_ubol || env_firefox", line("neither"), "!#endif",
            ).map { it.args[0] },
        )
    }

    @Test fun aBrokenListIsNotAccepted() {
        assertEquals(null, AdRules.update(listOf("<html>Not found</html>")))
        assertEquals(null, AdRules.update(listOf("m.youtube.com##+js(json-prune, onlySomethingElse)")))
        assertEquals(1, AdRules.update(listOf("", "m.youtube.com##+js(json-prune, adPlacements)"))!!.size)
    }

    @Test fun survivesSavingAndReading() {
        val r = listOf(Rule("json-prune", listOf("a \"b\" </script>", "")), Rule("set", listOf("x.y", "undefined")))
        assertEquals(r, AdRules.read(AdRules.write(r)))
        assertEquals(null, AdRules.read("{broken"))
        assertEquals("json-prune", JSONArray(AdRules.write(r)).getJSONArray(0).getString(0))
        assertTrue("saved rules are checked again", AdRules.read("""[["eval","alert(1)"]]""")!!.isEmpty())
    }

    @Test fun theBuiltInRulesPassTheirOwnCheck() = assertEquals(AdRules.BUILT_IN, AdRules.read(AdRules.write(AdRules.BUILT_IN)))
}

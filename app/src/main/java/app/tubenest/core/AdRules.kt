package app.tubenest.core

import org.json.JSONArray
import org.json.JSONException

/**
 * What to cut out of YouTube's answers, read from uBlock Origin's public lists. Rules are only data: each names one of the four functions
 * in assets/watch/clean.js and what it applies to. Lines that would bring code or text of their own are left out.
 */
object AdRules {
    data class Rule(val name: String, val args: List<String>)

    /** Used until the first update, and whenever the saved ones can't be read. */
    val BUILT_IN = listOf(
        Rule("json-prune", listOf("playerResponse.adPlacements playerResponse.playerAds playerResponse.adSlots adPlacements playerAds adSlots")),
        Rule("set", listOf("ytInitialPlayerResponse.adPlacements", "undefined")),
        Rule("set", listOf("ytInitialPlayerResponse.playerAds", "undefined")),
        Rule("set", listOf("ytInitialPlayerResponse.adSlots", "undefined")),
        Rule("json-prune", listOf("entries.[-].command.reelWatchEndpoint.adClientParams.isAd")),
    )

    private val PRUNE = setOf("json-prune", "json-prune-fetch-response", "json-prune-xhr-response")
    private val VALUES = setOf("undefined", "null", "true", "false", "''", "0", "1", "[]", "{}", "noopFunc")
    private val PATH = Regex("""[\w$]+(\.[\w$]+)*""")
    private val LINE = Regex("""([^\s#]+)#(@?)#\+js\((.*)\)""")
    private val PHONE = listOf("m.youtube.com", "music.youtube.com")

    fun parse(list: String): List<Rule> {
        val rules = LinkedHashSet<Rule>()
        val not = HashSet<Rule>()
        var none = false
        for (line in active(list)) {
            val (domains, exception, body) = LINE.matchEntire(line.trim())?.destructured ?: continue
            if (domains.split(',').none { d -> PHONE.any { it == d || it.endsWith(".$d") } }) continue
            val parts = body.split(COMMA).map { it.trim().replace("\\,", ",") }
            val rule = Rule(parts[0], parts.drop(1))
            when {
                exception.isEmpty() -> if (allowed(rule)) rules += rule
                body.isBlank() -> none = true
                else -> not += rule
            }
        }
        return if (none) emptyList() else rules.filter { it !in not }
    }

    /** Null when the lists don't look right, so that the old rules stay. */
    fun update(lists: List<String>): List<Rule>? = lists.flatMap(::parse).distinct().takeIf { all -> all.any { r -> r.args.any { "adPlacements" in it } } }

    fun write(rules: List<Rule>): String = JSONArray(rules.map { JSONArray(listOf(it.name) + it.args) }).toString()

    fun read(json: String): List<Rule>? = try {
        val a = JSONArray(json)
        (0 until a.length()).map { i -> a.getJSONArray(i).let { r -> Rule(r.getString(0), (1 until r.length()).map(r::getString)) } }.filter(::allowed)
    } catch (e: JSONException) { null }

    private fun allowed(r: Rule) = when (r.name) {
        in PRUNE -> r.args.firstOrNull()?.isNotBlank() == true && r.args.none(::unsafe)
        "set" -> r.args.size >= 2 && PATH.matches(r.args[0]) && !unsafe(r.args[0]) && r.args[1] in VALUES
        else -> false
    }

    private fun unsafe(path: String) = path.split('.', ' ').any { it == "__proto__" || it == "constructor" || it == "prototype" }

    private val COMMA = Regex("""(?<!\\),""")

    /** Follows the lists' own "!#if" lines, answering them as a phone with Chrome's engine. */
    private fun active(list: String): Sequence<String> = sequence {
        val open = ArrayDeque<Boolean>()
        for (line in list.lineSequence()) when {
            line.startsWith("!#if ") -> open.addLast(holds(line.substring(5)))
            line.startsWith("!#else") -> open.removeLastOrNull()?.let { open.addLast(!it) }
            line.startsWith("!#endif") -> open.removeLastOrNull()
            open.all { it } && !line.startsWith("!") -> yield(line)
        }
    }

    private fun holds(condition: String) = condition.split("||").any { either ->
        either.split("&&").all { val word = it.trim(); if (word.startsWith("!")) word.drop(1).trim() !in TRUE else word in TRUE }
    }

    private val TRUE = setOf("env_chromium", "env_mobile", "ext_ublock", "true")
}

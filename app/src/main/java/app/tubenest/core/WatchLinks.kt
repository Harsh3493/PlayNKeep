package app.tubenest.core

import org.json.JSONException
import org.json.JSONObject

/** The two sites that open inside the app. */
enum class Site(val label: String, /** A page of it that plays nothing by itself. */ val engine: String) {
    YOUTUBE("YouTube", "https://m.youtube.com/feed/library"),
    MUSIC("YouTube Music", "https://music.youtube.com/"),
}

object WatchLinks {
    /** [IGNORE] is for links into other apps: YouTube's pages keep trying to open YouTube's own. */
    enum class Where { INSIDE, OUTSIDE, IGNORE }

    /** The only pages that get this app's scripts and may talk to it. Sign-in pages never do. */
    val ORIGINS = setOf("https://m.youtube.com", "https://www.youtube.com", "https://music.youtube.com")

    private val WEB = Regex("""(https?)://([^/?#\\]*)([^?#]*).*""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val YOUTUBE = setOf("youtube.com", "www.youtube.com", "m.youtube.com", "music.youtube.com", "youtu.be", "consent.youtube.com", "accounts.youtube.com")
    private val GOOGLE = Regex("""(accounts|consent|gds)\.google\.(com|[a-z]{2}|com?\.[a-z]{2})""")

    fun where(url: String): Where {
        val (scheme, server, path) = WEB.matchEntire(url)?.destructured ?: return Where.IGNORE
        val host = server.lowercase()
        // Anything unusual in the server part, like a user name or a port, fails to match a known name.
        val known = scheme.equals("https", true) && (host in YOUTUBE || GOOGLE.matches(host))
        return if (known && path != "/redirect") Where.INSIDE else Where.OUTSIDE
    }
}

/** What a page is playing, or has paused. */
data class Playing(
    val site: Site, val id: String, val list: String?, val title: String, val author: String,
    val playing: Boolean, val positionMs: Long, val durationMs: Long, val wide: Boolean,
    /** Wants to play, but is still loading. */
    val waiting: Boolean = false,
    val ended: Boolean = false,
    val live: Boolean = false,
    val bufferedMs: Long = 0,
    val rate: Float = 1f,
    /** YouTube's name of the picture quality that is showing, and of those there are, best first, with their labels. */
    val level: String = "",
    val levels: List<Pair<String, String>> = emptyList(),
    /** Language codes and names. */
    val captions: List<Pair<String, String>> = emptyList(),
    /** Why it can't be played. */
    val error: String = "",
) {
    /** What the download sheet gets. */
    val link: String get() = (if (site == Site.MUSIC) "https://music.youtube.com" else "https://www.youtube.com") + "/watch?v=$id" + (list?.let { "&list=$it" } ?: "")

    companion object {
        private val ID = Regex("""[\w-]{11}""")
        private val LIST = Regex("""[\w-]+""")

        /** Null when nothing is playing. The page isn't trusted, so everything is checked. */
        fun parse(site: Site, json: String?): Playing? = try { json?.let { parse(site, JSONObject(it)) } } catch (e: JSONException) { null }

        fun parse(site: Site, o: JSONObject): Playing? {
            fun pairs(key: String) = o.optJSONArray(key)?.let { a -> (0 until minOf(a.length(), 200)).mapNotNull { i -> a.optJSONArray(i)?.let { it.optString(0).take(60) to it.optString(1).take(100) } } }.orEmpty()
            fun ms(key: String) = (o.optDouble(key, 0.0).takeIf { it.isFinite() && it > 0 } ?: 0.0).times(1000).toLong()
            return Playing(
                site, o.optString("id").takeIf(ID::matches) ?: return null, o.optString("list").takeIf(LIST::matches), o.optString("title").take(300), o.optString("author").take(300),
                o.optBoolean("playing"), ms("position"), ms("duration"), o.optBoolean("wide", true),
                o.optBoolean("waiting"), o.optBoolean("ended"), o.optBoolean("live"), ms("buffered"), o.optDouble("rate", 1.0).toFloat().takeIf { it > 0 } ?: 1f,
                o.optString("level").take(60), pairs("levels"), pairs("captions"), o.optString("error").take(300),
            )
        }
    }
}

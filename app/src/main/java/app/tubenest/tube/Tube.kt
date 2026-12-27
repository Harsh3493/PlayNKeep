package app.tubenest.tube

import android.os.SystemClock
import app.tubenest.core.Site
import app.tubenest.watch.Watch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext

/** With this in the coroutine's context, [Tube] asks again instead of giving what it kept. For pulling down to refresh. */
object Fresh : AbstractCoroutineContextElement(FreshKey)
private object FreshKey : CoroutineContext.Key<Fresh>

/** YouTube's and YouTube Music's lists. Everything here may throw an IOException. */
class Tube(private val watch: Watch) {
    private class Kept(val at: Long, val what: Any)

    /** So that going back, or to the same place again, takes no time. */
    private val kept = object : LinkedHashMap<String, Kept>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Kept>) = size > 60
    }

    @Suppress("UNCHECKED_CAST")
    private suspend fun <T : Any> get(site: Site, endpoint: String, body: JSONObject, keep: (T) -> Boolean = { true }, read: (JSONObject) -> T): T {
        val key = "$site $endpoint $body"
        if (currentCoroutineContext()[FreshKey] == null) kept[key]?.let { if (SystemClock.elapsedRealtime() - it.at < KEEP_MS) return it.what as T }
        val answer = watch.ask(site, endpoint, body)
        return withContext(Dispatchers.Default) { read(answer) }.also { if (keep(it)) kept[key] = Kept(SystemClock.elapsedRealtime(), it) }
    }

    fun forget() = kept.clear()
    @get:androidx.annotation.VisibleForTesting val size get() = kept.size

    private fun body(vararg of: Pair<String, String?>) = JSONObject().apply { of.forEach { (k, v) -> if (v != null) put(k, v) } }
    private fun read(site: Site): (JSONObject) -> Feed = if (site == Site.MUSIC) MusicParser::feed else TubeParser::feed

    suspend fun search(site: Site, query: String, params: String? = null) = get(site, "search", body("query" to query, "params" to params), read = read(site))
    /** A channel, an artist, an album or one of the site's own pages. */
    suspend fun page(site: Site, page: String, params: String? = null) = get(site, "browse", body("browseId" to page, "params" to params), read = read(site))
    suspend fun playlist(site: Site, id: String) = page(site, if (id.startsWith("VL")) id else "VL$id")

    /** What comes after a [Feed.next]. [from] is what the first part came from: search, browse or next. */
    suspend fun more(site: Site, from: String, next: String) = get(site, from, body("continuation" to next), read = read(site))

    suspend fun about(id: String) = get(Site.YOUTUBE, "next", body("videoId" to id), read = TubeParser::about)
    /** The videos of a mix, which has no page of its own. */
    suspend fun mix(list: String, first: String?) = get(Site.YOUTUBE, "next", body("videoId" to first, "playlistId" to list), read = TubeParser::mix)
    suspend fun comments(next: String) = get(Site.YOUTUBE, "next", body("continuation" to next), read = TubeParser::comments)

    /** A song, and a list that goes on from it: [list], or songs like it. */
    suspend fun song(id: String?, list: String? = null, params: String? = null) =
        get(Site.MUSIC, "next", body("videoId" to id, "playlistId" to (list ?: "RDAMVM$id"), "params" to params).put("isAudioOnly", true), read = MusicParser::song)
    suspend fun lyrics(page: String): Pair<String, String> = get(Site.MUSIC, "browse", body("browseId" to page)) { MusicParser.lyrics(it) ?: ("" to "") }

    /** What people search for that starts like this. */
    suspend fun suggest(site: Site, input: String): Pair<List<String>, List<Item>> =
        if (site == Site.MUSIC) {
            // Some visitors never get any, so it isn't said who asks. Everybody gets none now and then, so that is tried once more.
            fun some(s: Pair<List<String>, List<Item>>) = s.first.isNotEmpty() || s.second.isNotEmpty()
            suspend fun ask() = get(site, "music/get_search_suggestions", body("input" to input).put("stranger", true), ::some, MusicParser::suggestions)
            ask().let { if (some(it)) it else ask() }
        }
        else withContext(Dispatchers.IO) {
            val c = URL("https://suggestqueries.google.com/complete/search?client=firefox&ds=yt&q=" + URLEncoder.encode(input, "UTF-8")).openConnection() as HttpURLConnection
            try {
                c.connectTimeout = 5_000
                c.readTimeout = 5_000
                val text = c.inputStream.bufferedReader(charset(Regex("charset=([\\w-]+)").find(c.contentType.orEmpty())?.groupValues?.get(1) ?: "UTF-8")).readText()
                JSONArray(text).list(1).filterIsInstance<String>().take(12) to emptyList()
            } catch (e: org.json.JSONException) { emptyList<String>() to emptyList() } finally { c.disconnect() }
        }

    private companion object { const val KEEP_MS = 10 * 60_000L }
}

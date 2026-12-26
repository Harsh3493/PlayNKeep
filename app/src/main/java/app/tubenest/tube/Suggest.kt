package app.tubenest.tube

import app.tubenest.core.Site
import app.tubenest.data.Mine
import app.tubenest.data.MineItem
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import java.io.IOException

/** YouTube's Home without an account: made from what was watched and subscribed to on this phone. */
class Suggest(private val tube: Tube, private val mine: Mine) {
    suspend fun home(): Feed = coroutineScope {
        val all = mine.everything(Site.YOUTUBE).filterNotNull().first()
        val seeds = seeds(all)
        val channels = all.filter { it.list == Mine.SUBSCRIPTIONS }.shuffled().take(4)
        val like = seeds.map { async { quiet { tube.about(it).related.items } } }
        val new = channels.map { c -> async { quiet { latest(c.item) } } }
        // The less is known, the more of everything else.
        val rest = if (seeds.size + channels.size < 4) TOPICS.map { async { quiet { tube.search(Site.YOUTUBE, it).items } } } else emptyList()
        val seen = all.filter { it.list == Mine.HISTORY }.take(60).mapTo(HashSet()) { it.id }
        val items = mix(new.awaitAll() + like.awaitAll() + rest.awaitAll(), seen)
        if (items.isEmpty()) throw IOException("nothing to suggest")
        Feed(listOf(Shelf("", items)))
    }

    /** Short videos, each time on other subjects. */
    suspend fun shorts(): List<Item> = coroutineScope {
        val lists = SHORTS.shuffled().take(3).map { async { quiet { tube.search(Site.YOUTUBE, it).items.filter { i -> i.what == What.SHORT } } } }.awaitAll()
        lists.flatten().distinctBy { it.id }.shuffled()
    }

    /** The newest videos of all subscribed channels. */
    suspend fun subscriptions(): Feed = coroutineScope {
        val channels = mine.everything(Site.YOUTUBE).filterNotNull().first().filter { it.list == Mine.SUBSCRIPTIONS }.take(30)
        val lists = channels.map { c -> async { quiet { latest(c.item) } } }.awaitAll()
        if (channels.isNotEmpty() && lists.all { it.isEmpty() }) throw IOException("no answer")
        val items = lists.flatten()
        Feed(listOf(Shelf("", if (items.all { age(it.info) != null }) items.sortedBy { age(it.info) } else mix(lists, emptySet(), items.size))))
    }

    /** The page of a channel doesn't repeat its name with every video. */
    private suspend fun latest(channel: Item) = tube.page(Site.YOUTUBE, channel.id, VIDEOS).items.filter { it.what == What.VIDEO }.take(8).map { it.copy(by = it.by.ifEmpty { channel.title }, byId = it.byId ?: channel.id, avatar = channel.image) }

    private suspend fun quiet(what: suspend () -> List<Item>) = try { what() } catch (e: IOException) { emptyList() }

    companion object {
        private const val VIDEOS = "EgZ2aWRlb3PyBgQKAjoA"
        private val SHORTS = listOf("funny", "music", "cooking", "cricket", "travel", "science", "animals", "dance", "art", "life hacks").map { "$it #shorts" }
        val TOPICS = listOf("music videos", "news today", "comedy", "movie trailers")

        /** The videos whose neighbours are shown: what was watched and liked last, but never two of one channel. */
        fun seeds(all: List<MineItem>, count: Int = 5): List<String> =
            all.filter { it.what == What.VIDEO && (it.list == Mine.HISTORY || it.list == Mine.LIKES) }.sortedByDescending { it.at }.distinctBy { it.authorId ?: it.id }.take(count).map { it.id }

        /** Takes from each list in turn, so that no subject fills the page. */
        fun mix(lists: List<List<Item>>, seen: Set<String>, limit: Int = 60): List<Item> {
            val had = HashSet(seen)
            val left = lists.map { l -> l.filter { it.what == What.VIDEO }.toMutableList() }
            val out = ArrayList<Item>()
            while (out.size < limit && left.any { it.isNotEmpty() }) for (l in left) {
                while (l.isNotEmpty()) { val i = l.removeAt(0); if (had.add(i.id)) { out += i; break } }
            }
            return out.take(limit)
        }

        private val AGE = Regex("""(\d+) (second|minute|hour|day|week|month|year)s? ago""")

        /** In hours, from "3 days ago"; null in other languages. */
        fun age(info: String): Double? = AGE.find(info)?.let { m ->
            m.groupValues[1].toDouble() * when (m.groupValues[2]) { "second" -> 0.0003; "minute" -> 0.0167; "hour" -> 1.0; "day" -> 24.0; "week" -> 168.0; "month" -> 730.0; else -> 8760.0 }
        }
    }
}

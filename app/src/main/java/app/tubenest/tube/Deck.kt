package app.tubenest.tube

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.tubenest.core.Site
import app.tubenest.watch.Watch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.IOException

enum class Repeat { OFF, ALL, ONE }

/** What plays, and what comes before and after it. YouTube's page only ever knows the one video it plays. Main thread only. */
class Deck(private val watch: Watch, private val tube: Tube, private val scope: CoroutineScope) {
    /** [name] is the playlist's. */
    data class Queue(val site: Site, val items: List<Item>, val at: Int, val list: String? = null, val name: String = "", val next: String? = null) {
        val item get() = items[at]
    }

    var queue by mutableStateOf<Queue?>(null)
        private set
    /** Around the video that plays; null while it loads. */
    var about by mutableStateOf<About?>(null)
        private set
    /** The song's lyrics and related songs. */
    var song by mutableStateOf<SongAbout?>(null)
        private set
    var autoplay by mutableStateOf(true)
    var repeat by mutableStateOf(Repeat.OFF)
    var shuffled by mutableStateOf(false)
        private set
    /** Pauses when it's reached; [Long.MAX_VALUE] is the end of what plays. */
    var sleepAt by mutableStateOf<Long?>(null)
        private set
    /** Seconds until [upNext] starts by itself, while somebody may be looking; null otherwise. */
    var countdown by mutableStateOf<Int?>(null)
        private set
    /** Whether the large player is in sight. Otherwise the next one starts at once. */
    var seen = false
    private var waiting: Job? = null
    private var lost = 0L
    /** Told what starts to play. */
    var onPlay: (Site, Item) -> Unit = { _, _ -> }
    /** Where something goes on that was not watched to its end. */
    var resumeAt: (Site, Item) -> Long = { _, _ -> 0 }

    private var unshuffled: List<Item>? = null
    private var facts: Job? = null
    private var sleep: Job? = null

    init {
        watch.skip = ::skip
        watch.onEnded = { ended() }
        // Goes on where it was, but not again and again.
        watch.onGone = { site -> if (queue?.site == site && System.currentTimeMillis() - lost > 30_000) { lost = System.currentTimeMillis(); start() } }
    }

    /** Plays one of [items], and the others after it. A single one is followed by what YouTube suggests. */
    fun play(site: Site, items: List<Item>, at: Int = 0, list: String? = null, name: String = "") {
        val playable = items.filter { it.playable }.distinctBy { it.id }
        val first = items.getOrNull(at)?.takeIf { it.playable } ?: playable.firstOrNull() ?: return
        unshuffled = null
        shuffled = false
        queue = Queue(site, playable, playable.indexOfFirst { it.id == first.id }.coerceAtLeast(0), list, name)
        start()
    }

    fun play(site: Site, item: Item) = play(site, listOf(item))

    /** A mix or a playlist that is only known by its address. */
    fun playList(site: Site, list: String, first: String? = null, name: String = "", shuffle: Boolean = false) {
        scope.launch {
            val items = try { if (site == Site.MUSIC) tube.song(first, list).queue else tube.playlist(site, list).items } catch (e: IOException) { emptyList() }
            if (items.isEmpty()) return@launch
            play(site, items, items.indexOfFirst { it.id == first }.coerceAtLeast(0), list, name)
            if (shuffle) { shuffle(true); jump(0) }
        }
    }

    fun jump(to: Int) {
        val q = queue ?: return
        if (to !in q.items.indices) return
        queue = q.copy(at = to)
        start()
    }

    fun skip(by: Int) {
        val q = queue ?: return
        val now = watch.playing.value
        when {
            // As everywhere: back to the beginning first.
            by < 0 && (now?.positionMs ?: 0) > 5_000 || q.at + by < 0 -> { watch.seek(0); watch.play() }
            q.at + by < q.items.size -> jump(q.at + by)
            repeat == Repeat.ALL && q.items.size > 1 -> jump(0)
            else -> follow()
        }
    }

    /** What YouTube would play next. */
    val upNext: Item? get() = queue?.let { q -> q.items.getOrNull(q.at + 1) ?: about?.related?.items?.firstOrNull { v -> v.what == What.VIDEO && !v.live && q.items.none { it.id == v.id } } }

    private fun follow() {
        val q = queue ?: return
        val next = upNext ?: return
        queue = q.copy(items = q.items.take(q.at + 1) + next, at = q.at + 1)
        start()
    }

    private fun ended() {
        if (sleepAt == Long.MAX_VALUE) { sleepAt = null; return }
        val q = queue ?: return
        when {
            repeat == Repeat.ONE || q.item.what == What.SHORT -> { watch.seek(0); watch.play() }
            q.at + 1 < q.items.size || repeat == Repeat.ALL && q.items.size > 1 -> skip(1)
            q.site == Site.MUSIC || autoplay && !seen -> follow()
            autoplay && upNext != null -> waiting = scope.launch {
                for (s in 7 downTo 1) { countdown = s; delay(1_000) }
                countdown = null
                follow()
            }
        }
    }

    fun cancelNext() { waiting?.cancel(); countdown = null }

    private fun start() {
        cancelNext()
        val q = queue ?: return
        watch.load(q.site, q.item.id, resumeAt(q.site, q.item))
        onPlay(q.site, q.item)
        about = null
        song = null
        facts?.cancel()
        facts = scope.launch {
            try { if (q.site == Site.MUSIC) learnSong(q) else about = tube.about(q.item.id) } catch (e: IOException) { /* it plays all the same */ }
        }
    }

    private suspend fun learnSong(q: Queue) {
        val s = tube.song(q.item.id)
        song = s
        var now = queue ?: return
        // Search results don't always say who sings. The queue does.
        val full = s.queue.firstOrNull { it.id == q.item.id }
        if (full != null && now.item.id == full.id && full.by.isNotEmpty() && (now.item.by != full.by || now.item.byId == null)) {
            now = now.copy(items = now.items.toMutableList().apply { set(now.at, now.item.copy(title = full.title, by = full.by, byId = full.byId, image = now.item.image ?: full.image)) })
            queue = now
            onPlay(now.site, now.item)
        }
        // Near the end of the list, more songs like this one.
        if (now.item.id == q.item.id && now.at >= now.items.size - 2) {
            val had = now.items.mapTo(HashSet()) { it.id }
            queue = now.copy(items = now.items + s.queue.filter { had.add(it.id) })
        }
    }

    fun shuffle(on: Boolean) {
        val q = queue ?: return
        if (on == shuffled) return
        shuffled = on
        if (on) {
            unshuffled = q.items
            queue = q.copy(items = listOf(q.item) + (q.items - q.item).shuffled(), at = 0)
        } else {
            val before = unshuffled ?: return
            queue = q.copy(items = before, at = before.indexOfFirst { it.id == q.item.id }.coerceAtLeast(0))
            unshuffled = null
        }
    }

    fun move(from: Int, to: Int) {
        val q = queue ?: return
        if (from !in q.items.indices || to !in q.items.indices) return
        val items = q.items.toMutableList().apply { add(to, removeAt(from)) }
        val at = when (q.at) { from -> to; in minOf(from, to)..maxOf(from, to) -> if (from < to) q.at - 1 else q.at + 1; else -> q.at }
        queue = q.copy(items = items, at = at)
    }

    fun remove(at: Int) {
        val q = queue ?: return
        if (at == q.at || at !in q.items.indices) return
        queue = q.copy(items = q.items.filterIndexed { i, _ -> i != at }, at = if (at < q.at) q.at - 1 else q.at)
    }

    /** Plays next, or last. */
    fun add(site: Site, item: Item, next: Boolean) {
        val q = queue
        if (q == null || q.site != site) return play(site, item)
        if (item.id == q.item.id) return
        // Nothing is in it twice.
        val rest = q.items.filter { it.id != item.id }
        val at = rest.indexOf(q.item)
        queue = q.copy(items = rest.toMutableList().apply { add(if (next) at + 1 else size, item) }, at = at)
    }

    /** More of the same after the last one. */
    fun extend(items: List<Item>) {
        val q = queue ?: return
        val had = q.items.mapTo(HashSet()) { it.id }
        queue = q.copy(items = q.items + items.filter { it.playable && had.add(it.id) })
    }

    /** In so many minutes; 0 at the end of what plays, null never. */
    fun sleepIn(minutes: Int?) {
        sleep?.cancel()
        sleepAt = when (minutes) { null -> null; 0 -> Long.MAX_VALUE; else -> System.currentTimeMillis() + minutes * 60_000L }
        if (minutes != null && minutes > 0) sleep = scope.launch { delay(minutes * 60_000L); watch.pause(); sleepAt = null }
    }

    /** Closes the player. */
    fun close() {
        facts?.cancel()
        cancelNext()
        queue = null
        about = null
        song = null
        sleepIn(null)
        watch.stop()
    }
}

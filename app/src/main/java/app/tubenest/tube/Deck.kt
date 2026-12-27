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
    data class Queue(val site: Site, val items: List<Item>, val at: Int, val list: String? = null, val name: String = "") {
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
    /** Flavours of the mix that plays; the first is all of them together. Empty for albums and playlists. */
    var tunes by mutableStateOf<List<Tune>>(emptyList())
        private set
    var tune by mutableStateOf<Tune?>(null)
        private set
    private var tuning: Job? = null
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
    /** Gets the rest of a long list. */
    private var growing: Job? = null
    /** How many in a row couldn't be played. */
    private var misses = 0
    /** Told what starts to play. */
    var onPlay: (Site, Item) -> Unit = { _, _ -> }
    /** Where something goes on that was not watched to its end. */
    var resumeAt: (Site, Item) -> Long = { _, _ -> 0 }

    private var unshuffled: List<Item>? = null
    private var facts: Job? = null
    private var sleep: Job? = null

    init {
        watch.skip = ::skip
        watch.onEnded = { if (it.site == queue?.site) { misses = 0; ended() } }
        watch.onError = { if (it.site == queue?.site) failed() }
        watch.onTurn = ::turn
        watch.onStop = ::drop
        // Goes on where it was, but not again and again.
        watch.onGone = { site -> if (queue?.site == site && System.currentTimeMillis() - lost > 30_000) { lost = System.currentTimeMillis(); if (!watch.revive()) start() } }
    }

    /**
     * Plays one of [items], and the others after it. A single one is followed by what YouTube suggests. [next] gets the rest of a list
     * that is only partly known; [mixed] puts them between the others.
     */
    fun play(site: Site, items: List<Item>, at: Int = 0, list: String? = null, name: String = "", next: String? = null, mixed: Boolean = false) {
        val playable = items.filter { it.playable }.distinctBy { it.id }
        val first = items.getOrNull(at)?.takeIf { it.playable } ?: playable.firstOrNull() ?: return
        if (queue?.site != site) park()
        growing?.cancel()
        untune()
        misses = 0
        unshuffled = null
        shuffled = false
        queue = Queue(site, playable, playable.indexOfFirst { it.id == first.id }.coerceAtLeast(0), list, name)
        if (next != null) growing = scope.launch { grow(site, next, mixed) }
        start()
    }

    private suspend fun grow(site: Site, from: String, mixed: Boolean) {
        var next = from
        repeat(30) {
            val more = try { tube.more(site, "browse", next) } catch (e: IOException) { return }
            val q = queue ?: return
            val had = q.items.mapTo(HashSet()) { it.id }
            val new = more.items.filter { it.playable && had.add(it.id) }
            queue = q.copy(items = if (mixed || shuffled) q.items.take(q.at + 1) + (q.items.drop(q.at + 1) + new).shuffled() else q.items + new)
            next = more.next ?: return
        }
    }

    fun play(site: Site, item: Item) = play(site, listOf(item))

    /** A mix, which is only known by its address. [then] is told whether it plays. */
    fun playList(site: Site, list: String, first: String? = null, name: String = "", then: (Boolean) -> Unit) {
        scope.launch {
            var flavours = emptyList<Tune>()
            val items = try { if (site == Site.MUSIC) tube.song(first, list).let { flavours = it.tunes; it.queue } else tube.mix(list, first) } catch (e: IOException) { emptyList() }
            if (items.isEmpty()) return@launch then(false)
            play(site, items, items.indexOfFirst { it.id == first }.coerceAtLeast(0), list, name)
            tunes = flavours
            then(true)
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

    /** The person left, and videos don't go on in the background. Songs do. */
    fun hold() {
        if (queue?.site != Site.YOUTUBE) return
        waiting?.cancel()
        countdown = null
        watch.hold()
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
            repeat == Repeat.ONE || repeat == Repeat.ALL && q.items.size == 1 || q.item.what == What.SHORT -> { watch.seek(0); watch.play() }
            q.at + 1 < q.items.size || repeat == Repeat.ALL && q.items.size > 1 -> skip(1)
            q.site == Site.MUSIC || autoplay && !seen -> follow()
            autoplay && upNext != null -> waiting = scope.launch {
                for (s in 7 downTo 1) { countdown = s; delay(1_000) }
                countdown = null
                follow()
            }
        }
    }

    /** Goes past what can't be played, but not through a whole list when nothing can. */
    private fun failed() {
        val q = queue ?: return
        if (++misses > 3 || q.at + 1 >= q.items.size && q.site != Site.MUSIC) return
        waiting = scope.launch { delay(if (seen) 4_000 else 1_000); skip(1) }
    }

    fun cancelNext() { waiting?.cancel(); countdown = null }

    private fun start() {
        cancelNext()
        val q = queue ?: return
        watch.load(q.site, q.item.id, resumeAt(q.site, q.item))
        onPlay(q.site, q.item)
        learn(q)
    }

    private fun learn(q: Queue) {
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
        if (now.list == null && tunes.isEmpty()) tunes = s.tunes
        // Search results don't always say who sings. The queue does.
        val full = s.queue.firstOrNull { it.id == q.item.id }
        if (full != null && now.item.id == full.id && full.by.isNotEmpty() && (now.item.by != full.by || now.item.byId == null)) {
            now = now.copy(items = now.items.toMutableList().apply { set(now.at, now.item.copy(title = full.title, by = full.by, byId = full.byId, image = now.item.image ?: full.image)) })
            queue = now
            onPlay(now.site, now.item)
        }
        // Near the end of the list, more songs like this one.
        if (now.item.id == q.item.id && now.at >= now.items.size - 2 && repeat != Repeat.ALL && growing?.isActive != true) {
            val had = now.items.mapTo(HashSet()) { it.id }
            queue = now.copy(items = now.items + s.queue.filter { had.add(it.id) })
        }
    }

    private fun untune() { tuning?.cancel(); tunes = emptyList(); tune = null }

    /** What comes after this song is of that flavour from now on; the same one again brings back all of them. */
    fun tune(to: Tune) {
        val want = if (to == tune) tunes.first() else to
        val before = tune
        tune = to.takeIf { it != tune }
        tuning?.cancel()
        tuning = scope.launch {
            val new = try { tube.song(null, want.list, want.params).queue } catch (e: IOException) { emptyList() }
            val q = queue ?: return@launch
            val had = q.items.take(q.at + 1)
            val ids = had.mapTo(HashSet()) { it.id }
            val fresh = new.filter { it.playable && ids.add(it.id) }
            if (fresh.isEmpty()) { tune = before; return@launch }
            unshuffled = null
            shuffled = false
            queue = q.copy(items = had + fresh)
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
            // Songs that came or went meanwhile stay so.
            val now = q.items.associateBy { it.id }
            val known = before.mapTo(HashSet()) { it.id }
            val items = before.mapNotNull { now[it.id] } + q.items.filter { it.id !in known }
            queue = q.copy(items = items, at = items.indexOfFirst { it.id == q.item.id })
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

    /** What a site played last, while the other one is used. */
    private class Parked(val queue: Queue, val about: About?, val song: SongAbout?, val tunes: List<Tune>, val tune: Tune?, val unshuffled: List<Item>?, val shuffled: Boolean)
    private val parked = HashMap<Site, Parked>()

    private fun park() {
        val q = queue ?: return
        parked[q.site] = Parked(q, about, song, tunes, tune, unshuffled, shuffled)
        clear()
    }

    /** Each site has its own player, as if they were two apps: this one waits, and what the other played last is there again. */
    private fun turn(to: Site) {
        if (queue?.site != to) {
            park()
            parked.remove(to)?.let { p ->
                queue = p.queue
                about = p.about
                song = p.song
                tunes = p.tunes
                tune = p.tune
                unshuffled = p.unshuffled
                shuffled = p.shuffled
                if (if (to == Site.MUSIC) song == null else about == null) learn(p.queue)
            }
        }
        watch.turn(to)
    }

    /** Closes the player. */
    fun close() = watch.stop(queue?.site)

    private fun drop(site: Site?) {
        if (site == null) parked.clear() else parked.remove(site)
        if (site != null && site != queue?.site) return
        clear()
        sleepIn(null)
    }

    private fun clear() {
        facts?.cancel()
        growing?.cancel()
        untune()
        cancelNext()
        queue = null
        about = null
        song = null
        unshuffled = null
        shuffled = false
    }
}

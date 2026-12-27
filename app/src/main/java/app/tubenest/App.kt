package app.tubenest

import android.app.Application
import android.content.Context
import app.tubenest.core.Site
import app.tubenest.data.Db
import app.tubenest.data.Mine
import app.tubenest.data.Settings
import app.tubenest.download.DownloadQueue
import app.tubenest.download.Engine
import app.tubenest.download.Publisher
import app.tubenest.download.WarmUpJob
import app.tubenest.tube.Deck
import app.tubenest.tube.Suggest
import app.tubenest.tube.Tube
import app.tubenest.update.Updater
import app.tubenest.watch.RuleStore
import app.tubenest.watch.Watch
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.request.crossfade
import app.tubenest.data.Status
import app.tubenest.download.Notices
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class App : Application(), SingletonImageLoader.Factory {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val db by lazy { Db.open(this) }
    val settings by lazy { Settings(this) }
    val engine by lazy { Engine(this, settings, scope) }
    val rules by lazy { RuleStore(this, settings) }
    val watch by lazy { Watch(this, rules) }
    val tube by lazy { Tube(watch) }
    val mine by lazy { Mine(db.mine(), scope).also { m -> scope.launch { settings.flow.collect { m.paused = it.paused } } } }
    /** Whether the page that was chosen to come first has been opened. */
    var started = false
    val suggest by lazy { Suggest(tube, mine) }
    /** Used from the main thread only. */
    val deck by lazy {
        val main = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        Deck(watch, tube, main).also { d ->
            d.onPlay = mine::watched
            d.resumeAt = { site, item -> if (site == Site.YOUTUBE) mine.resumeAt(site, item.id) else 0 }
            main.launch {
                var saved = 0L
                watch.playing.collect { p -> if (p != null && p.durationMs > 0 && kotlin.math.abs(p.positionMs - saved) > 5_000) { saved = p.positionMs; mine.position(p.site, p.id, p.positionMs, p.durationMs) } }
            }
        }
    }
    val notices by lazy { Notices(this) }
    val updater by lazy { Updater(this, settings, notices, scope) }
    val publisher by lazy { Publisher(this) }
    val queue by lazy { DownloadQueue(this, db.downloads(), settings, engine, publisher, scope, notices) }

    override fun onCreate() {
        super.onCreate()
        WarmUpJob.schedule(this)
        // A new process: whatever progress is still showing belongs to one that Android ended.
        notices.clearStale()
        scope.launch {
            delay(5_000) // enough for the app's own screen to open and continue by itself
            if (!queue.armed) db.downloads().unfinished().count { it.status == Status.RUNNING || it.status == Status.QUEUED }.let { if (it > 0 && !queue.armed) notices.interrupted(it) }
        }
    }

    /** Pictures fade in instead of popping up. */
    override fun newImageLoader(context: PlatformContext) = ImageLoader.Builder(context).crossfade(180).build()

    companion object { fun of(context: Context) = context.applicationContext as App }
}

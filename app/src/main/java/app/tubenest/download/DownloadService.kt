package app.tubenest.download

import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import app.tubenest.App
import app.tubenest.core.LiveProgress
import app.tubenest.data.DownloadItem
import app.tubenest.data.Status
import app.tubenest.download.Notices.Companion.progressId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch

/** Keeps downloads alive in the background and shows their progress. Ends itself as soon as nothing is left to do. */
class DownloadService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val queue get() = App.of(this).queue
    private val notices get() = App.of(this).notices
    private val nm by lazy { getSystemService(NotificationManager::class.java) }

    /** Every start is looked at, even when the list of downloads doesn't change, or a needless start would never end. */
    private val starts = MutableStateFlow(0)
    private val lock = Any()
    private var shown = emptySet<Long>()
    private var ended = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        goForeground()
        scope.launch {
            combine(queue.items.filterNotNull(), queue.live, starts) { items, live, start -> Triple(items, live, start) }.conflate().collect { (items, live, start) ->
                render(items.filter { it.status == Status.RUNNING }, live, items.count { it.status == Status.QUEUED })
                if (start > 0 && !queue.busy()) {
                    delay(300) // let a new item arrive
                    if (!queue.busy()) finish(start)
                }
                delay(700) // Android drops notifications that update too often
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        synchronized(lock) { ended = false }
        goForeground()
        if (intent?.action == Notices.RESUME) scope.launch {
            queue.resume(intent.getLongExtra(Notices.ID, -1)).join()
            starts.value = startId
        } else starts.value = startId
        return START_NOT_STICKY
    }

    /** Android 15+ limits this service type to six hours a day; keep the partial files. */
    override fun onTimeout(startId: Int, fgsType: Int) {
        queue.pauseAll()
        close()
        stopSelf()
    }

    override fun onDestroy() {
        close()
        scope.cancel()
        super.onDestroy()
    }

    /** Does nothing when a newer start is on its way; that one is looked at next. */
    private fun finish(start: Int) { if (stopSelfResult(start)) close() }

    /** Takes down all progress. The lock and [ended] keep a late update from putting it back. */
    private fun close() = synchronized(lock) {
        ended = true
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        nm.cancel(Notices.SUMMARY)
        shown.forEach { nm.cancel(it.progressId) }
        shown = emptySet()
    }

    private fun goForeground() {
        val items = queue.items.value.orEmpty()
        val type = if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0
        val summary = notices.summary(items.count { it.status == Status.RUNNING }, items.count { it.status == Status.QUEUED })
        ServiceCompat.startForeground(this, Notices.SUMMARY, summary, type)
    }

    private fun render(running: List<DownloadItem>, live: Map<Long, LiveProgress>, waiting: Int): Unit = synchronized(lock) {
        if (ended) return
        val now = running.map { it.id }.toSet()
        if (running.isNotEmpty() || waiting > 0) nm.notify(Notices.SUMMARY, notices.summary(running.size, waiting))
        (shown - now).forEach { nm.cancel(it.progressId) }
        running.forEach { nm.notify(it.id.progressId, notices.progress(it, live[it.id] ?: LiveProgress())) }
        shown = now
    }
}

package app.tubenest.download

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.ContextCompat
import app.tubenest.core.Clip
import app.tubenest.core.LiveProgress
import app.tubenest.core.friendlyError
import app.tubenest.data.DownloadDao
import app.tubenest.data.DownloadItem
import app.tubenest.data.Settings
import app.tubenest.data.Status
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Runs at most [AppSettings.maxParallel] downloads at once. The database holds the state;
 * [pump] can be called at any time and only ever starts what is allowed to start.
 */
class DownloadQueue(
    private val context: Context,
    private val dao: DownloadDao,
    private val settings: Settings,
    private val engine: Engine,
    private val publisher: Publisher,
    private val scope: CoroutineScope,
    private val notices: Notices,
) {
    /** Null until the first read from the database. */
    val items: StateFlow<List<DownloadItem>?> = dao.observeAll().stateIn(scope, SharingStarted.Eagerly, null)
    val live = MutableStateFlow<Map<Long, LiveProgress>>(emptyMap())

    private val lock = Mutex()
    private val jobs = HashMap<Long, Job>()
    /** Set once the user has opened the app or asked for something; until then nothing may start. */
    @Volatile var armed = false
        private set

    private val recovered = scope.launch { dao.requeueInterrupted() }

    init {
        scope.launch { settings.flow.map { it.maxParallel }.distinctUntilChanged().collect { pump() } }
    }

    /** Called while the app is on screen, when Android lets us start the download service. */
    fun onAppVisible() {
        armed = true
        scope.launch {
            recovered.join()
            notices.continued()
            refresh()
            if (dao.queued().isNotEmpty()) startService()
            pump()
        }
    }

    /** Asked straight from the database, because [items] runs a moment behind. */
    suspend fun busy(): Boolean = dao.unfinished().any { it.status == Status.RUNNING || it.status == Status.QUEUED }

    private suspend fun tell(o: Outcome) {
        val item = when (o) { is Outcome.Done -> o.item; is Outcome.Failed -> o.item; else -> null }
        val rest = if (item?.folder == null) emptyList() else dao.unfinished().filter { it.folder == item.folder && it.kind == item.kind }
        notices.show(o, left = rest.count { it.status == Status.RUNNING || it.status == Status.QUEUED }, failed = rest.count { it.status == Status.FAILED })
    }

    private val checking = Mutex()

    /** Compares the list with the files that are really there. People also delete downloads in other apps. */
    fun refresh(): Job = scope.launch(Dispatchers.IO) {
        checking.withLock {
            for (item in dao.finished()) {
                val missing = item.fileUri == null || !publisher.exists(item.fileUri)
                if (missing == item.missing) continue
                dao.setMissing(item.id, missing)
                if (missing) notices.forget(item.id)
            }
        }
    }

    fun enqueue(items: List<DownloadItem>) {
        armed = true
        scope.launch {
            recovered.join()
            dao.insertAll(items)
            startService()
            pump()
        }
    }

    fun resume(id: Long): Job {
        armed = true
        return scope.launch {
            notices.show(Outcome.Cleared(listOf(id)))
            // Only what is stopped: the notification may be older than the download's present state.
            if (dao.move(id, Status.PAUSED, Status.QUEUED) + dao.move(id, Status.FAILED, Status.QUEUED) == 0) return@launch
            startService()
            pump()
        }
    }

    fun pause(id: Long) = scope.launch { stop(id)?.let { tell(Outcome.Paused(listOf(it))) } }

    fun pauseAll() = scope.launch {
        // Waiting ones first, or they would start in the places that come free.
        tell(Outcome.Paused(dao.unfinished().sortedBy { it.status != Status.QUEUED }.mapNotNull { stop(it.id) }))
    }

    fun resumeAll() {
        armed = true
        scope.launch {
            notices.show(Outcome.Cleared(dao.unfinished().map { it.id }))
            dao.requeueStopped()
            startService()
            pump()
        }
    }

    /** Cancels everything unfinished in one go, so no waiting item gets a chance to start in between. */
    fun cancelAll() = scope.launch {
        val (gone, running) = lock.withLock {
            val all = dao.unfinished()
            dao.deleteUnfinished()
            all to all.mapNotNull { jobs[it.id] }
        }
        tell(Outcome.Cancelled(gone))
        running.forEach { it.cancel() }
        gone.forEach { engine.stop(it.id) }
        running.forEach { it.join() }
        withContext(Dispatchers.IO) {
            gone.forEach { engine.workDir(it.id).deleteRecursively(); thumbFile(context, it.id).delete() }
        }
    }

    /** Pauses it. Returns the item, or null when it wasn't running or waiting. */
    private suspend fun stop(id: Long): DownloadItem? {
        val job = lock.withLock {
            val item = dao.get(id) ?: return null
            if (item.status != Status.RUNNING && item.status != Status.QUEUED) return null
            live.value[id]?.let { dao.setFraction(id, it.fraction) }
            dao.setStatus(id, Status.PAUSED)
            jobs[id]
        }
        job?.cancel()
        engine.stop(id)
        return dao.get(id)
    }

    /** Removes the entry. Unfinished data always goes; a finished file only when [deleteFile] is set. */
    fun remove(id: Long, deleteFile: Boolean) = scope.launch {
        val item = dao.get(id) ?: return@launch
        val job = lock.withLock {
            dao.delete(id)
            jobs[id]
        }
        tell(if (item.status == Status.DONE || item.status == Status.FAILED) Outcome.Cleared(listOf(id)) else Outcome.Cancelled(listOf(item)))
        job?.cancel()
        engine.stop(id)
        job?.join()
        withContext(Dispatchers.IO) {
            engine.workDir(id).deleteRecursively()
            thumbFile(context, id).delete()
            if (deleteFile) item.fileUri?.let(publisher::delete)
        }
    }

    private suspend fun pump() {
        if (!armed) return
        recovered.join() // interrupted downloads go back in line first, so they continue before newer ones
        lock.withLock {
            val max = settings.flow.first().maxParallel
            for (item in dao.queued()) {
                if (jobs.size >= max) break
                if (item.id in jobs) continue // paused and resumed before the old run ended
                if (dao.move(item.id, Status.QUEUED, Status.RUNNING) == 0) continue
                val job = scope.launch(Dispatchers.IO, CoroutineStart.LAZY) { runOne(item) }
                jobs[item.id] = job
                job.start()
            }
        }
    }

    /** Settles what was left open when the item was added before YouTube had answered. */
    private suspend fun resolve(item: DownloadItem): DownloadItem {
        if (item.format.isNotEmpty()) return item
        val v = engine.details(item.videoId)
        if (v.live) error("live stream")
        val c = v.choose(item.kind, item.quality, item.withSound) ?: error("requested format is not available")
        val clip = Clip.of(item.startSec, item.endSec, v.durationSec)
        if (Clip.problem(item.startSec, item.endSec, v.durationSec) != null) error("part starts after the video ends")
        val seconds = clip?.length(v.durationSec) ?: v.durationSec
        val bytes = if (clip == null) c.bytes else c.bytes * seconds / v.durationSec.coerceAtLeast(1)
        dao.resolve(item.id, v.title, v.author, item.thumbnail ?: v.thumbnail, seconds, c.quality, c.withSound, c.format, bytes)
        return dao.get(item.id) ?: throw CancellationException("cancelled")
    }

    private suspend fun runOne(added: DownloadItem) {
        val id = added.id
        try {
            live.update { it + (id to LiveProgress(0, added.expectedBytes)) }
            val item = resolve(added)
            live.update { it + (id to LiveProgress((item.savedFraction * item.expectedBytes).toLong(), item.expectedBytes)) }
            val out = engine.download(item) { p -> live.update { it + (id to p) } }
            currentCoroutineContext().ensureActive()
            live.update { it + (id to (it[id] ?: LiveProgress()).copy(finishing = true, speed = 0)) }
            // From here the file is complete, so finish even if a pause arrives now.
            withContext(NonCancellable) {
                val saved = publisher.publish(item, out.media, settings.flow.first().saveTo)
                out.thumbnail?.copyTo(thumbFile(context, id), overwrite = true)
                dao.finish(id, saved.uri.toString(), saved.name, saved.bytes, System.currentTimeMillis())
                val done = dao.get(id)
                if (done == null) publisher.delete(saved.uri.toString()) // cancelled while saving
                else tell(Outcome.Done(done))
                engine.workDir(id).deleteRecursively()
            }
        } catch (e: Throwable) {
            withContext(NonCancellable) {
                // When the user paused or cancelled, the row already says so and this changes nothing.
                if (dao.move(id, Status.RUNNING, Status.FAILED, friendlyError(e.message)) > 0) {
                    Log.w("DownloadQueue", "download failed", e)
                    dao.get(id)?.let { tell(Outcome.Failed(it)) }
                }
            }
        } finally {
            withContext(NonCancellable) {
                lock.withLock { jobs.remove(id) }
                live.update { it - id }
                pump()
            }
        }
    }

    private fun startService() {
        runCatching { ContextCompat.startForegroundService(context, Intent(context, DownloadService::class.java)) }
            .onFailure { Log.w("DownloadQueue", "service not started", it) }
    }

    companion object {
        fun thumbFile(context: Context, id: Long) = File(File(context.filesDir, "thumbs").apply { mkdirs() }, "$id.jpg")
    }
}

package app.tubenest.download

import app.tubenest.core.Lock
import android.content.Context
import android.media.MediaMetadataRetriever
import android.util.Log
import app.tubenest.core.Clip
import app.tubenest.core.EnginePack
import app.tubenest.core.Formats
import app.tubenest.core.Links
import app.tubenest.core.LiveProgress
import app.tubenest.core.PlaylistDetails
import app.tubenest.core.Playlists
import app.tubenest.core.ProgressTracker
import app.tubenest.core.VideoDetails
import app.tubenest.data.DownloadItem
import app.tubenest.data.Kind
import app.tubenest.data.Settings
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLException
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import java.util.concurrent.locks.ReentrantReadWriteLock

/** Everything that talks to yt-dlp. */
class Engine(private val context: Context, private val settings: Settings, private val scope: CoroutineScope) {
    enum class UpdateResult { UPDATED, CURRENT, BUSY, FAILED }

    /** Replacing the engine file while a download reads it would break that download. */
    private val fileLock = ReentrantReadWriteLock()
    private val work = File(context.filesDir, "work")
    private val target = File(context.noBackupFilesDir, "${YoutubeDL.baseName}/${YoutubeDL.ytdlpDirName}/${YoutubeDL.ytdlpBin}")
    private val plugins = File(context.noBackupFilesDir, "plugins")
    private val ytdlpCache = File(context.cacheDir, "ytdlp")
    private val infoDir = File(context.cacheDir, "info").apply { mkdirs() }

    @Volatile private var start: Deferred<Unit>? = null

    /** Unpacks the engine once per process and refreshes it every few days. A failed start is retried. */
    @OptIn(ExperimentalCoroutinesApi::class)
    suspend fun ready() {
        val d = synchronized(this) {
            start?.takeUnless { it.isCompleted && it.getCompletionExceptionOrNull() != null }
                ?: scope.async(Dispatchers.IO, CoroutineStart.LAZY) {
                    BundledEngine.install(context)
                    YoutubeDL.init(context)
                    FFmpeg.init(context)
                    writePlugin()
                    // Only a fresh install waits for an update. Later ones happen in warm(), never while someone waits.
                    if (settings.flow.first().engineCheckedAt == 0L) update()
                    if (target.isFile) runCatching { install(target) }.onFailure { Log.w(TAG, "engine stays packed", it) }
                    Unit
                }.also { start = it }
        }
        d.await()
    }

    fun version(): String = EnginePack.version(target) ?: "built-in"

    /** Unpacks [zip] next to the current engine, then swaps it in. Returns false while a download is using the engine. */
    private fun install(zip: File): Boolean {
        val fresh = File(target.parentFile, "unpacked")
        EnginePack.unpack(zip.inputStream(), fresh)
        if (!fileLock.writeLock().tryLock()) return false
        try {
            val old = File(target.parentFile, "old").apply { deleteRecursively() }
            if (!target.renameTo(old) || !fresh.renameTo(target)) throw IOException("could not replace the engine")
            old.deleteRecursively()
            ytdlpCache.deleteRecursively() // solved scripts belong to the engine that made them
            lastWarm = 0
        } finally { fileLock.writeLock().unlock() }
        return true
    }

    /**
     * Solving YouTube's player script takes this phone's CPU 15-20 seconds. yt-dlp can remember the result but
     * leaves that off because it never removes old ones; [warm] does the removing here.
     */
    private fun writePlugin() {
        val file = File(plugins, "tubenest/yt_dlp_plugins/extractor/tubenest.py")
        file.parentFile!!.mkdirs()
        file.writeText("from yt_dlp.extractor.youtube.jsc._builtin.ejs import EJSBaseJCP\n\nEJSBaseJCP._ENABLE_PREPROCESSED_PLAYER_CACHE = True\n")
    }

    private val warmLock = Mutex()
    @Volatile private var lastWarm: Long? = null // null: ask the settings
    private fun solved() = File(ytdlpCache, "challenge-solver").listFiles().orEmpty()

    /** Prepares the slow part ahead of time, so the next shared video opens quickly. */
    suspend fun warm() {
        ready()
        if (System.currentTimeMillis() - settings.flow.first().engineCheckedAt > REFRESH_MS) update()
        warmLock.withLock {
            withContext(Dispatchers.IO) {
                solved().sortedByDescending { it.lastModified() }.drop(3).forEach { it.delete() }
                infoDir.listFiles().orEmpty().filterNot { it.isFresh() }.forEach { it.delete() }
            }
            if (System.currentTimeMillis() - (lastWarm ?: settings.flow.first().warmedAt) < WARM_MS && solved().isNotEmpty()) return
            try {
                lookup(WARM_VIDEO)
                lastWarm = null
                settings.setWarmedAt(System.currentTimeMillis())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "warm-up failed", e)
            }
        }
    }

    /** The app prefers plain files, so the extra request for streaming lists is only made when there are none. */
    private suspend fun lookup(videoId: String, streams: Boolean = false): String {
        val request = YoutubeDLRequest(Links.watchUrl(videoId))
            .addOption("-J").addOption("--no-playlist").addOption("--no-warnings").addOption("--socket-timeout", 20)
        if (!streams) request.addOption("--extractor-args", "youtube:skip=hls")
        return run(request, "info-${UUID.randomUUID()}") {}
    }

    class Headline(val title: String, val author: String)

    /** Title and channel from YouTube's public embed address: a fraction of a second, no engine needed. */
    suspend fun headline(videoId: String): Headline? = withContext(Dispatchers.IO) {
        runCatching {
            (URL("https://www.youtube.com/oembed?format=json&url=https%3A%2F%2Fwww.youtube.com%2Fwatch%3Fv%3D$videoId").openConnection() as HttpURLConnection).run {
                connectTimeout = 5_000; readTimeout = 5_000
                try {
                    val o = JSONObject(inputStream.bufferedReader().readText())
                    Headline(o.getString("title"), o.optString("author_name"))
                } finally { disconnect() }
            }
        }.getOrNull()
    }

    /**
     * Whether the video is private, for members or paid, from its ordinary web page: about half a second, long before the engine
     * knows. Null when it isn't, or when the page can't tell.
     */
    suspend fun lock(videoId: String): Lock? = withContext(Dispatchers.IO) {
        runCatching {
            (URL(Links.watchUrl(videoId)).openConnection() as HttpURLConnection).run {
                connectTimeout = 5_000; readTimeout = 5_000
                setRequestProperty("Accept-Language", "en") // the reason comes in this language
                setRequestProperty("User-Agent", "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Safari/537.36")
                try { Lock.inPage(inputStream.bufferedReader().readText()) } finally { disconnect() }
            }
        }.getOrNull()
    }

    suspend fun playlist(playlistId: String): PlaylistDetails {
        ready()
        val json = run(
            YoutubeDLRequest(Links.playlistUrl(playlistId))
                .addOption("-J").addOption("--flat-playlist").addOption("--no-warnings").addOption("--socket-timeout", 20),
            "list-${UUID.randomUUID()}",
        ) {}
        return withContext(Dispatchers.IO) { Playlists.parse(json) }
    }

    /** Fetches the newest yt-dlp. The library's own updater has no connection timeout and can hang, so this doesn't use it. */
    suspend fun update(): UpdateResult = withContext(Dispatchers.IO) {
        try {
            val latest = (URL("$RELEASES/latest").openConnection() as HttpURLConnection).run {
                connectTimeout = 10_000; readTimeout = 10_000
                requestMethod = "HEAD"
                try { responseCode; url.path.substringAfterLast("/tag/", "") } finally { disconnect() }
            }
            if (latest.isEmpty()) return@withContext UpdateResult.FAILED
            if (latest == EnginePack.version(target)) {
                settings.setEngineCheckedAt(System.currentTimeMillis())
                return@withContext UpdateResult.CURRENT
            }
            val fresh = File(target.parentFile, "yt-dlp.new")
            (URL("$RELEASES/download/$latest/yt-dlp").openConnection() as HttpURLConnection).run {
                connectTimeout = 10_000; readTimeout = 15_000
                try {
                    val size = contentLengthLong
                    inputStream.use { input -> fresh.outputStream().use { input.copyTo(it) } }
                    if (fresh.length() < 1_000_000 || (size > 0 && fresh.length() != size)) throw IOException("incomplete engine download")
                } finally { disconnect() }
            }
            val installed = try { install(fresh) } finally { fresh.delete() }
            if (!installed) return@withContext UpdateResult.BUSY
            settings.setEngineCheckedAt(System.currentTimeMillis())
            UpdateResult.UPDATED
        } catch (e: IOException) {
            Log.w(TAG, "engine update failed", e)
            UpdateResult.FAILED
        }
    }

    private val lookups = HashMap<String, Deferred<VideoDetails>>()

    /**
     * One lookup per video at a time: the sheet and a download started from it early share the same one.
     * It runs in the app's scope, so closing the sheet doesn't throw the work away.
     */
    suspend fun details(videoId: String): VideoDetails = synchronized(lookups) {
        lookups.getOrPut(videoId) { scope.async(start = CoroutineStart.LAZY) { try { load(videoId) } finally { synchronized(lookups) { lookups.remove(videoId) } } } }
    }.await()

    private suspend fun load(videoId: String): VideoDetails {
        ready()
        val cached = infoFile(videoId)
        if (cached.isFresh()) runCatching { return withContext(Dispatchers.IO) { Formats.parse(cached.readText()) } }
        // A first warm-up in progress is doing the same slow work; its result is sooner than starting over.
        if (warmLock.isLocked && solved().isEmpty()) withTimeoutOrNull(25_000) { warmLock.withLock { } }
        var json = lookup(videoId)
        var details = withContext(Dispatchers.IO) { Formats.parse(json) }
        if (!details.live && (details.videos.isEmpty() || details.videos.all { it.muxed })) {
            json = lookup(videoId, streams = true)
            details = withContext(Dispatchers.IO) { Formats.parse(json) }
        }
        if (!details.live) withContext(Dispatchers.IO) {
            // Swapped in whole, because a download may be reading the old one.
            val part = File(infoDir, "$videoId.part").apply { writeText(json) }
            part.renameTo(cached)
        }
        return details
    }

    class Output(val media: File, val thumbnail: File?)

    suspend fun download(item: DownloadItem, onProgress: (LiveProgress) -> Unit): Output {
        ready()
        val dir = workDir(item.id).apply { mkdirs() }
        // If the app was killed while converting, a half-written MP3 is left behind and yt-dlp would
        // take it for the finished file. The downloaded source is kept, so only the conversion repeats.
        dir.listFiles { f -> f.extension == "mp3" }?.forEach { it.delete() }
        val info = infoFile(item.videoId)
        // Reusing the details skips a second lookup; yt-dlp falls back to the link if they went stale.
        val request = if (info.isFresh()) {
            YoutubeDLRequest(emptyList()).addOption("--load-info-json", info.absolutePath)
        } else {
            YoutubeDLRequest(Links.watchUrl(item.videoId))
        }
        val clip = item.clip
        if (clip != null) {
            // ffmpeg can't continue a part, so a leftover is of no use.
            dir.listFiles { f -> f.name.startsWith("media.") }?.forEach { it.delete() }
            request.addOption("--download-sections", clip.section)
        }
        // YouTube's Opus files can only be cut to within several seconds; the AAC ones are exact.
        request.addOption("-f", if (clip != null && item.kind == Kind.AUDIO) "ba[ext=m4a]/${item.format}" else item.format)
            .addOption("-o", File(dir, "media.%(ext)s").absolutePath)
            .addOption("--no-playlist").addOption("--continue").addOption("--newline").addOption("--no-mtime")
            .addOption("--retries", 10).addOption("--fragment-retries", 10).addOption("--socket-timeout", 20)
            .addOption("--concurrent-fragments", 4)
            .addOption("--progress-template", ProgressTracker.DOWNLOAD_TEMPLATE)
            .addOption("--progress-template", ProgressTracker.POST_TEMPLATE)
            .addOption("--write-thumbnail").addOption("--convert-thumbnails", "jpg")
            .addOption("--embed-metadata")
        if (item.kind == Kind.AUDIO) {
            request.addOption("-x").addOption("--audio-format", "mp3")
                .addOption("--audio-quality", "${item.quality}K").addOption("--embed-thumbnail")
        } else {
            request.addOption("-S", "res:${item.quality},vcodec:h264,acodec:aac")
                .addOption("--merge-output-format", "mp4").addOption("--remux-video", "mp4")
        }
        val tracker = ProgressTracker(item.expectedBytes, if (clip != null) item.durationSec.coerceAtLeast(1) else 0)
        var error: String? = null
        try {
            // ffmpeg reports on the error stream, which is only passed on when both are joined.
            run(request, processId(item.id), joined = clip != null) { line ->
                if (line.startsWith("ERROR:")) error = line
                tracker.accept(line)?.let(onProgress)
            }
        } catch (e: YoutubeDLException) {
            throw error?.let { IOException(it, e) } ?: e
        } finally {
            if (clip != null) endStrays(dir)
        }

        val ext = if (item.kind == Kind.AUDIO) "mp3" else "mp4"
        val media = File(dir, "media.$ext")
        check(media.length() > 0) { "no output file" }
        // Without internet ffmpeg simply stops and calls it done, leaving a file that is too short.
        if (clip != null && Clip.cutShort(seconds(media), item.durationSec)) throw IOException("connection reset: the part is incomplete")
        return Output(media, File(dir, "media.jpg").takeIf { it.exists() })
    }

    fun stop(id: Long) { YoutubeDL.destroyProcessById(processId(id)) }

    private fun seconds(media: File): Double {
        val m = MediaMetadataRetriever()
        return try {
            m.setDataSource(media.absolutePath)
            (m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0) / 1000.0
        } catch (e: RuntimeException) { 0.0 } finally { m.release() }
    }

    /** Stopping yt-dlp leaves the ffmpeg it started running, and still downloading. */
    private fun endStrays(dir: File) {
        val me = android.os.Process.myPid()
        File("/proc").listFiles().orEmpty().forEach { p ->
            val pid = p.name.toIntOrNull()?.takeIf { it != me } ?: return@forEach
            val command = runCatching { File(p, "cmdline").readText() }.getOrNull() ?: return@forEach
            if ("${dir.absolutePath}/" in command) android.os.Process.killProcess(pid)
        }
    }

    fun workDir(id: Long) = File(work, id.toString())

    /** Runs yt-dlp and kills it when the calling coroutine is cancelled. */
    private suspend fun run(request: YoutubeDLRequest, processId: String, joined: Boolean = false, onLine: (String) -> Unit): String =
        withContext(Dispatchers.IO) {
            request.addOption("--cache-dir", ytdlpCache.absolutePath).addOption("--plugin-dirs", plugins.absolutePath)
            val job = coroutineContext.job
            val killer = launch {
                try { awaitCancellation() } finally { YoutubeDL.destroyProcessById(processId) }
            }
            fileLock.readLock().lock()
            try {
                ensureActive()
                YoutubeDL.execute(request, processId, joined) { _, _, line ->
                    if (job.isActive) onLine(line) else YoutubeDL.destroyProcessById(processId)
                }.out
            } finally {
                fileLock.readLock().unlock()
                killer.cancel()
            }
        }

    private fun infoFile(videoId: String) = File(infoDir, "$videoId.json")
    private fun File.isFresh() = exists() && System.currentTimeMillis() - lastModified() < INFO_MS
    private fun processId(id: Long) = "download-$id"

    private companion object {
        const val TAG = "Engine"
        const val RELEASES = "https://github.com/yt-dlp/yt-dlp/releases"
        const val REFRESH_MS = 3 * 24 * 3600_000L
        const val WARM_MS = 10 * 3600_000L
        const val WARM_VIDEO = "jNQXAC9IVRw" // YouTube's first video: 19 seconds, always there
        const val INFO_MS = 3 * 3600_000L // stream links expire after about 6 hours
    }
}

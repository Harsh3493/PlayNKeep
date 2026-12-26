package app.tubenest.core

import java.util.Locale

data class LiveProgress(
    val doneBytes: Long = 0,
    val totalBytes: Long = 0,
    val speed: Long = 0,
    /** Merging, converting to MP3 or saving. */
    val finishing: Boolean = false,
    /** Known directly for a part of a video, where the final size is only a guess. */
    val share: Float? = null,
) {
    val fraction: Float get() = share ?: if (totalBytes <= 0) 0f else (doneBytes.toFloat() / totalBytes).coerceIn(0f, 1f)
    val etaSec: Long get() = if (speed <= 0) -1 else (totalBytes - doneBytes).coerceAtLeast(0) / speed
}

/**
 * Turns yt-dlp's per-stream progress lines (picture, then sound) into one overall figure.
 * Parts of a video ([clipSec] > 0) are fetched by ffmpeg, which reports how many seconds it has.
 */
class ProgressTracker(private val expectedBytes: Long, private val clipSec: Long = 0, private val now: () -> Long = System::currentTimeMillis) {
    private var began = -1L
    private var stream: String? = null
    private var finishedBytes = 0L
    private var streamBytes = 0L
    var current = LiveProgress(totalBytes = expectedBytes)
        private set

    /** Returns the new progress, or null when the line carries none. */
    fun accept(line: String): LiveProgress? {
        if (line.startsWith(POST)) {
            if (current.doneBytes == 0L) return null // the cover picture is converted before the download starts
            current = current.copy(finishing = true, speed = 0)
            return current
        }
        if (clipSec > 0) return part(line)
        if (!line.startsWith(DOWNLOAD)) return null
        val p = line.removePrefix(DOWNLOAD).trim().split('|')
        if (p.size < 5) return null
        if (p[0] != stream) {
            finishedBytes += streamBytes
            streamBytes = 0
            stream = p[0]
        }
        val done = p[1].num()
        val streamTotal = maxOf(p[2].num(), p[3].num())
        streamBytes = maxOf(done, streamBytes)
        val overall = finishedBytes + streamBytes
        current = LiveProgress(
            doneBytes = overall,
            totalBytes = maxOf(expectedBytes, finishedBytes + streamTotal, overall),
            speed = p[4].num(),
        )
        return current
    }

    private fun part(line: String): LiveProgress? {
        val (kib, h, m, s) = FFMPEG.find(line)?.destructured ?: return null
        if (began < 0) began = now()
        val done = kib.toLong() * 1024
        val share = ((h.toLong() * 3600 + m.toLong() * 60 + s.toDouble()) / clipSec).toFloat().coerceIn(0f, 1f)
        current = LiveProgress(
            doneBytes = done,
            totalBytes = if (share > 0.1f) (done / share).toLong() else maxOf(expectedBytes, done),
            speed = done * 1000 / (now() - began).coerceAtLeast(500),
            share = share,
        )
        return current
    }

    private fun String.num(): Long = trim().toDoubleOrNull()?.toLong() ?: 0

    companion object {
        const val DOWNLOAD = "TNDL|"
        const val POST = "TNPP|"
        private val FFMPEG = Regex("""size=\s*(\d+)(?:KiB|kB)\s+time=(\d+):(\d+):([\d.]+)""")
        const val DOWNLOAD_TEMPLATE =
            "download:$DOWNLOAD%(info.format_id)s|%(progress.downloaded_bytes)s|%(progress.total_bytes)s|" +
                "%(progress.total_bytes_estimate)s|%(progress.speed)s"
        const val POST_TEMPLATE = "postprocess:$POST%(progress.postprocessor)s"
    }
}

fun formatBytes(bytes: Long): String = when {
    bytes <= 0 -> "Size unknown"
    bytes < 1_000_000 -> "${(bytes / 1000).coerceAtLeast(1)} KB"
    bytes < 100_000_000 -> String.format(Locale.US, "%.1f MB", bytes / 1e6)
    bytes < 1_000_000_000 -> "${bytes / 1_000_000} MB"
    else -> String.format(Locale.US, "%.2f GB", bytes / 1e9)
}

fun formatDuration(sec: Long): String {
    val h = sec / 3600
    val m = sec / 60 % 60
    val s = sec % 60
    return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s) else String.format(Locale.US, "%d:%02d", m, s)
}

fun formatEta(sec: Long): String = when {
    sec < 0 -> ""
    sec < 60 -> "$sec s left"
    sec < 3600 -> "${sec / 60} min left"
    else -> "${sec / 3600} h ${sec / 60 % 60} min left"
}

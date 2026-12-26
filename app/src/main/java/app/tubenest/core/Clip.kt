package app.tubenest.core

/** A part of a video, in seconds. No [end] means until the video ends. */
data class Clip(val start: Long, val end: Long?) {
    fun length(durationSec: Long): Long = ((end ?: durationSec) - start).coerceAtLeast(0)

    val label: String get() = if (end == null) "from ${formatDuration(start)}" else "${formatDuration(start)} to ${formatDuration(end)}"

    /** For yt-dlp's --download-sections. */
    val section: String get() = "*$start-${end ?: "inf"}"

    companion object {
        /** Null when it comes down to the whole video. [durationSec] is 0 while it isn't known yet. */
        fun of(start: Long?, end: Long?, durationSec: Long): Clip? {
            val from = start ?: 0
            val to = if (end != null && durationSec > 0) minOf(end, durationSec) else end
            return if (from == 0L && (to == null || (durationSec > 0 && to >= durationSec))) null else Clip(from, to)
        }

        /** Allows for lengths that YouTube rounds, and for cuts that fall between two frames. */
        fun cutShort(gotSec: Double, wantedSec: Long): Boolean = gotSec < wantedSec - maxOf(1.5, wantedSec * 0.02)

        /** What is wrong with these times, or null. */
        fun problem(start: Long?, end: Long?, durationSec: Long): String? = when {
            durationSec > 0 && (start ?: 0) >= durationSec -> "The start must be before ${formatDuration(durationSec)}, where the video ends."
            end != null && end <= (start ?: 0) -> "The end must be after the start."
            else -> null
        }
    }
}

/** Number keyboards have no colon, so digits fill in from the right like on a microwave: 130 is 1:30. */
fun typedTime(text: String): String {
    val d = text.filter { it in '0'..'9' }.takeLast(6).trimStart('0')
    if (d.isEmpty()) return ""
    val p = d.padStart(6, '0')
    val h = p.substring(0, 2).toInt()
    val m = p.substring(2, 4).toInt()
    return if (h > 0) "$h:${p.substring(2, 4)}:${p.substring(4)}" else "$m:${p.substring(4)}"
}

fun parseTime(text: String): Long? = if (text.isBlank()) null else text.split(':').fold(0L) { sum, part -> sum * 60 + (part.toLongOrNull() ?: 0) }

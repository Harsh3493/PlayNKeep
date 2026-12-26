package app.tubenest.core

import app.tubenest.data.Kind
import org.json.JSONObject

data class VideoOption(
    val formatId: String,
    /** The "p" number: 2160, 1080, 144... */
    val quality: Int,
    val fps: Int,
    val bytes: Long,
    /** True when picture and sound only exist as one stream. */
    val muxed: Boolean,
)

/** A 5.1 sound track, as "ac-3" (Dolby Digital) or "ec-3" (Dolby Digital Plus). */
data class Surround(val formatId: String, val codec: String, val bytes: Long)

data class VideoDetails(
    val id: String,
    val title: String,
    val author: String,
    val durationSec: Long,
    val thumbnail: String?,
    val live: Boolean,
    val videos: List<VideoOption>,
    val videoAudioId: String?,
    val videoAudioBytes: Long,
    val mp3SourceId: String?,
    val mp3SourceBytes: Long,
    /** Shown while YouTube is still being asked: every common quality, sizes not known yet. */
    val preview: Boolean = false,
    /** Null for most videos, even many that say 5.1 in the title. */
    val surround: Surround? = null,
) {
    fun videoBytes(option: VideoOption, withSound: Boolean, surround: Boolean = false): Long =
        if (option.bytes <= 0) 0 else option.bytes + if (withSound && !option.muxed) this.surround?.bytes?.takeIf { surround } ?: videoAudioBytes else 0

    fun mp3Bytes(kbps: Int): Long = durationSec * kbps * 1000 / 8

    /** The wanted quality, or the closest one below it, or the lowest there is. */
    fun option(wanted: Int): VideoOption? = videos.firstOrNull { it.quality <= wanted } ?: videos.lastOrNull()

    /** Exactly what to ask yt-dlp for. Null when there is no picture to download. */
    fun choose(kind: Kind, quality: Int, sound: Boolean, surround: Boolean = false): Choice? {
        if (kind == Kind.AUDIO) return Choice(quality, true, listOfNotNull(mp3SourceId, "ba", "b").joinToString("/"), mp3SourceBytes)
        val o = option(quality) ?: return null
        val withSound = sound || o.muxed
        val format = when {
            o.muxed -> "${o.formatId}/b"
            // With nothing to fall back on, or a stereo file could end up being called 5.1.
            withSound && surround && this.surround != null -> "${o.formatId}+${this.surround.formatId}"
            withSound -> "${o.formatId}+${videoAudioId ?: "ba"}/bv*+ba/b"
            else -> "${o.formatId}/bv"
        }
        return Choice(o.quality, withSound, format, videoBytes(o, sound, surround))
    }
}

data class Choice(val quality: Int, val withSound: Boolean, val format: String, val bytes: Long)

val VIDEO_QUALITIES = listOf(2160, 1440, 1080, 720, 480, 360, 240, 144)

/** What the sheet can offer before YouTube has answered. */
fun previewDetails(videoId: String, title: String, author: String) = VideoDetails(
    id = videoId, title = title, author = author, durationSec = 0, thumbnail = Links.thumbnail(videoId), live = false,
    videos = VIDEO_QUALITIES.map { VideoOption("bv", it, 0, 0, false) },
    videoAudioId = null, videoAudioBytes = 0, mp3SourceId = null, mp3SourceBytes = 0, preview = true,
)

/** A typical size, for playlists where asking about every video would take minutes. */
fun roughBytes(kind: Kind, quality: Int, durationSec: Long, sound: Boolean): Long {
    val kbps = if (kind == Kind.AUDIO) quality else when {
        quality >= 2160 -> 12_000
        quality >= 1440 -> 6_000
        quality >= 1080 -> 2_500
        quality >= 720 -> 1_300
        quality >= 480 -> 650
        quality >= 360 -> 400
        quality >= 240 -> 200
        else -> 100
    } + if (sound) 128 else 0
    return kbps * 1000L / 8 * durationSec
}

val MP3_BITRATES = listOf(320, 256, 192, 128, 96, 64)

fun qualityName(p: Int): String? = when (p) {
    4320 -> "8K"
    2160 -> "4K"
    1440 -> "2K"
    1080 -> "Full HD"
    720 -> "HD"
    else -> null
}

object Formats {
    private val NOTE = Regex("""(\d{3,4})p""")

    private class Raw(o: JSONObject, durationSec: Long) {
        val id: String = o.optString("format_id")
        val vcodec: String = o.str("vcodec") ?: "none"
        val acodec: String = o.str("acodec") ?: "none"
        val note: String = o.str("format_note") ?: ""
        val abr = o.num("abr")
        val tbr = o.num("tbr")
        val fps = o.num("fps").toInt()
        val lang = if (o.isNull("language_preference")) -1 else o.optInt("language_preference", -1)
        val channels = o.num("audio_channels").toInt()
        val surround = channels > 2
        val hls = (o.str("protocol") ?: "").startsWith("m3u8")
        val hasVideo = vcodec != "none"
        val hasAudio = acodec != "none"
        val hdr = (o.str("dynamic_range") ?: "SDR") != "SDR"
        val quality: Int = NOTE.find(note)?.groupValues?.get(1)?.toInt()
            ?: minOf(o.num("height").toInt(), o.num("width").toInt())
        val bytes: Long = sequenceOf(o.num("filesize"), o.num("filesize_approx"), tbr * 1000 / 8 * durationSec)
            .firstOrNull { it > 0 }?.toLong() ?: 0
        val codecRank = when {
            vcodec.startsWith("avc") -> 0
            vcodec.startsWith("vp") -> 1
            else -> 2
        }
    }

    fun parse(json: String): VideoDetails {
        val o = JSONObject(json)
        val duration = o.num("duration").toLong()
        val array = o.optJSONArray("formats")
        val raw = (0 until (array?.length() ?: 0)).map { Raw(array!!.getJSONObject(it), duration) }
            .filter { "storyboard" !in it.note && (it.hasVideo || it.hasAudio) }

        val videoOnly = raw.filter { it.hasVideo && !it.hasAudio && it.quality > 0 }
        val muxed = videoOnly.isEmpty()
        val videos = (if (muxed) raw.filter { it.hasVideo && it.quality > 0 } else videoOnly)
            .groupBy { it.quality }
            .map { (quality, same) ->
                // Plain files over HLS, SDR over HDR, then the most compatible codec, then smoothness.
                val best = same.sortedWith(
                    compareBy<Raw> { it.hls }.thenBy { it.hdr }.thenBy { it.codecRank }
                        .thenByDescending { it.fps }.thenByDescending { it.tbr },
                ).first()
                VideoOption(best.id, quality, best.fps, best.bytes, muxed)
            }
            .sortedByDescending { it.quality }

        val audio = raw.filter { it.hasAudio && !it.hasVideo }
        // Original language first (dubbed tracks rank lower), stereo over surround (three times the size,
        // and phones play stereo), and never the "drc" flattened version if avoidable.
        val order = compareBy<Raw> { it.hls }.thenByDescending { it.lang }.thenBy { it.surround }.thenBy { "drc" in it.id }
        val forVideo = audio.sortedWith(order.thenByDescending { it.acodec.startsWith("mp4a") }.thenByDescending { it.abr }).firstOrNull()
        val forMp3 = audio.sortedWith(order.thenByDescending { it.abr }).firstOrNull()

        val sixChannels = audio.filter { it.channels >= 6 }
            .minWithOrNull(compareBy<Raw> { it.hls }.thenByDescending { it.lang }.thenBy { when { it.acodec.startsWith("ac-3") -> 0; it.acodec.startsWith("ec-3") -> 1; else -> 2 } })

        return VideoDetails(
            id = o.optString("id"),
            title = o.str("title") ?: "YouTube video",
            author = o.str("channel") ?: o.str("uploader") ?: "",
            durationSec = duration,
            thumbnail = o.str("thumbnail"),
            live = o.optBoolean("is_live", false) || o.str("live_status") == "is_upcoming",
            videos = videos,
            videoAudioId = forVideo?.id,
            videoAudioBytes = forVideo?.bytes ?: 0,
            mp3SourceId = forMp3?.id,
            mp3SourceBytes = forMp3?.bytes ?: 0,
            surround = sixChannels?.let { Surround(it.id, it.acodec, it.bytes) },
        )
    }

}

internal fun JSONObject.str(key: String): String? = if (isNull(key)) null else optString(key).ifEmpty { null }
internal fun JSONObject.num(key: String): Double =
    if (isNull(key)) 0.0 else optDouble(key, 0.0).let { if (it.isNaN()) 0.0 else it }

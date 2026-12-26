package app.tubenest.core

import org.json.JSONObject

data class PlaylistEntry(val videoId: String, val title: String, val author: String, val durationSec: Long)
data class PlaylistDetails(val title: String, val author: String, val entries: List<PlaylistEntry>)

object Playlists {
    private val GONE = setOf("[Private video]", "[Deleted video]", "[Unavailable video]")

    /** Reads yt-dlp's flat playlist. Entries that can't be played and repeats are left out. */
    fun parse(json: String): PlaylistDetails {
        val o = JSONObject(json)
        val array = o.optJSONArray("entries")
        val entries = (0 until (array?.length() ?: 0)).mapNotNull { array!!.optJSONObject(it) }.mapNotNull { e ->
            val id = e.str("id") ?: return@mapNotNull null
            val title = e.str("title")?.takeUnless { it in GONE } ?: return@mapNotNull null
            PlaylistEntry(id, title, (e.str("channel") ?: e.str("uploader") ?: "").removeSuffix(" - Topic"), e.num("duration").toLong())
        }.distinctBy { it.videoId }
        return PlaylistDetails((o.str("title") ?: "Playlist").removePrefix("Album - "), o.str("channel") ?: o.str("uploader") ?: "", entries)
    }
}

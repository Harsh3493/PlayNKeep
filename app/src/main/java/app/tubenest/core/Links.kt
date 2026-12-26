package app.tubenest.core

/** What a shared text points to. With both ids, the video was opened from inside that playlist. */
data class Shared(val videoId: String?, val playlistId: String?, val music: Boolean)

object Links {
    private val VIDEO = Regex(
        """(?:^|[/.\s])(?:youtu\.be/|youtube(?:-nocookie)?\.com/(?:watch\?(?:[^\s#]*&)?v=|shorts/|live/|embed/|v/))([\w-]{11})(?![\w-])""",
        RegexOption.IGNORE_CASE,
    )
    private val PLAYLIST = Regex("""youtube\.com/playlist\?""", RegexOption.IGNORE_CASE)
    private val LIST = Regex("""(?:^|[/.\s])(?:youtu\.be/|youtube\.com/)[^\s#]*[?&]list=([\w-]+)""", RegexOption.IGNORE_CASE)
    private val MUSIC = Regex("""(?:^|[/\s])music\.youtube\.com/""", RegexOption.IGNORE_CASE)

    /** The video id inside any shared text, or null when there is no YouTube video link. */
    fun videoId(text: String?): String? = text?.let { VIDEO.find(it)?.groupValues?.get(1) }

    fun isPlaylist(text: String?): Boolean = text != null && videoId(text) == null && PLAYLIST.containsMatchIn(text)

    /** Null when the text has nothing that can be downloaded. */
    fun shared(text: String?): Shared? {
        if (text == null) return null
        val video = videoId(text)
        val list = LIST.find(text)?.groupValues?.get(1)?.takeUnless(::personalOrEndless)
        return if (video == null && list == null) null else Shared(video, list, MUSIC.containsMatchIn(text))
    }

    /** Watch later and Liked need a sign-in, and mixes ("RD") never end. RDCLAK are YouTube Music's own playlists. */
    private fun personalOrEndless(list: String) =
        list in setOf("WL", "LL", "LM") || (list.startsWith("RD") && !list.startsWith("RDCLAK"))

    fun watchUrl(id: String) = "https://www.youtube.com/watch?v=$id"
    fun playlistUrl(id: String) = "https://www.youtube.com/playlist?list=$id"
    fun thumbnail(id: String) = "https://i.ytimg.com/vi/$id/mqdefault.jpg"
}

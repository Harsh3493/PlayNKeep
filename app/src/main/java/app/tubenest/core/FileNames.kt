package app.tubenest.core

object FileNames {
    private val ILLEGAL = Regex("""[\\/:*?"<>|\p{Cntrl}]""")
    private val SPACES = Regex("""\s+""")
    private const val MAX_BYTES = 200 // file systems allow 255; leaves room for " (1)" and the extension

    fun build(title: String, tag: String, ext: String, track: String? = null): String {
        val prefix = if (track == null) "" else "$track "
        val suffix = " [$tag]"
        val base = truncate(clean(title).ifEmpty { "YouTube" }, MAX_BYTES - (prefix + suffix).toByteArray().size).trim().trimEnd('.')
        return "$prefix$base$suffix.$ext"
    }

    /** Folder for a playlist's files. */
    fun folder(title: String): String = truncate(clean(title).ifEmpty { "Playlist" }, 120).trim().trimEnd('.')

    /** Position with leading zeros, so file managers and car players keep the playlist's order. */
    fun track(position: Int, total: Int): String = position.toString().padStart(maxOf(2, total.toString().length), '0')

    private fun clean(s: String) = s.replace(ILLEGAL, " ").replace(SPACES, " ").trim().trim('.', ' ')

    /** Cuts by UTF-8 size (Hindi letters take 3 bytes, emoji 4) without splitting a character. */
    private fun truncate(s: String, maxBytes: Int): String {
        var bytes = 0
        var i = 0
        while (i < s.length) {
            val cp = s.codePointAt(i)
            bytes += when {
                cp < 0x80 -> 1
                cp < 0x800 -> 2
                cp < 0x10000 -> 3
                else -> 4
            }
            if (bytes > maxBytes) return s.substring(0, i)
            i += Character.charCount(cp)
        }
        return s
    }
}

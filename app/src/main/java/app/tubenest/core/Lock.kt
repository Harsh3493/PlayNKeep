package app.tubenest.core

/** Videos that YouTube only shows to some people, so they can't be downloaded. */
enum class Lock(val title: String, val text: String) {
    PRIVATE("This video is private", "Only people its owner has invited can watch it, so it can't be downloaded."),
    MEMBERS("This video is for channel members only", "It needs a paid membership of the channel, so it can't be downloaded."),
    PAID("This video has to be bought or rented", "Films and other paid videos can't be downloaded.");

    companion object {
        private val STATUS = Regex(""""playabilityStatus":\{"status":"(\w+)","reason":"((?:\\.|[^"\\])*)"""")

        /** Reads what a watch page, asked for in English, says about playing the video. */
        fun inPage(page: String): Lock? = STATUS.find(page)?.takeIf { it.groupValues[1] != "OK" }?.let { of(it.groupValues[2]) }

        /** [reason] in YouTube's or the engine's words. */
        fun of(reason: String?): Lock? {
            val r = reason.orEmpty().lowercase()
            return when {
                "private video" in r -> PRIVATE
                "members-only" in r || "join this channel" in r || "channel's members" in r -> MEMBERS
                "requires payment" in r -> PAID
                else -> null
            }
        }
    }
}

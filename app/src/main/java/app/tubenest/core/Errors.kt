package app.tubenest.core

/** Turns yt-dlp's output into a sentence that says what to do. */
fun friendlyError(raw: String?): String {
    val e = raw.orEmpty().lowercase()
    fun has(vararg s: String) = s.any { it in e }
    return when {
        has("no space left", "enospc") -> "Your storage is full. Free some space, then try again."
        has("not a bot") -> "YouTube is asking for a sign-in check on this network. Switch between Wi-Fi and mobile data, or try later."
        Lock.of(raw) != null -> Lock.of(raw)!!.run { "$title. $text" }
        has("confirm your age", "age-restricted", "inappropriate for some users") -> "This video is age-restricted and needs a YouTube sign-in."
        has("not available in your country", "geo restrict") -> "This video isn't available in your country."
        has("part starts after") -> "The part you chose starts after the video ends. Pick an earlier start."
        has("live stream") -> "This is a live stream or hasn't started yet. Try again after it ends."
        has("live event will begin", "premieres in") -> "This video hasn't started yet."
        has("playlist does not exist", "playlist is private", "this playlist") -> "This playlist is private or no longer exists. Make it public or unlisted in YouTube, then share it again."
        has("video unavailable", "has been removed", "no longer available") -> "This video isn't available on YouTube any more."
        has("unable to resolve host", "failed to resolve", "no address associated", "network is unreachable",
            "timed out", "connection reset", "connection refused", "unable to connect") -> "No internet connection. Check your network, then try again."
        has("requested format is not available") -> "This quality isn't available right now. Pick another one."
        has("403", "unable to extract", "nsig", "signature") -> "YouTube changed something. Update the download engine in Settings, then try again."
        else -> "The download didn't work. Try again, or update the download engine in Settings."
    }
}

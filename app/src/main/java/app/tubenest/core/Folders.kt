package app.tubenest.core

/** What people call a folder, from the id Android's folder picker gives it: "primary:Music/Clips" is "Music/Clips". */
fun folderLabel(documentId: String): String {
    val volume = documentId.substringBefore(':', "")
    val path = documentId.substringAfter(':').trim('/')
    fun under(root: String) = if (path.isEmpty()) root else "$root/$path"
    return when {
        volume == "primary" -> path.ifEmpty { "Internal storage" }
        volume == "home" -> under("Documents")
        volume == "raw" -> path.removePrefix("storage/emulated/0/")
        Regex("[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}").matches(volume) -> under("SD card")
        else -> documentId
    }
}

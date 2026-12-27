package app.tubenest.download

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.core.content.FileProvider
import app.tubenest.core.FileNames
import app.tubenest.data.DownloadItem
import app.tubenest.data.Kind
import java.io.File
import java.io.IOException

/** Puts finished files in the Video or Audio folder of Download/PlayNKeep, or of the folder the user chose. */
class Publisher(private val context: Context) {
    class Published(val uri: Uri, val name: String, val bytes: Long)

    /** [chosen] is a folder from Android's folder picker. If it can't be written, the file goes to Download/PlayNKeep instead. */
    fun publish(item: DownloadItem, file: File, chosen: String? = null): Published {
        val audio = item.kind == Kind.AUDIO
        val name = FileNames.build(item.title, item.tag.replace(':', '.'), if (audio) "mp3" else "mp4", item.track)
        val path = listOfNotNull(if (audio) "Audio" else "Video", item.folder)
        val folder = (listOf(ROOT) + path).joinToString("/")
        val mime = if (audio) "audio/mpeg" else "video/mp4"
        // A note of where the copy goes: if the app is killed before the download is marked done,
        // the next run removes that copy instead of leaving a duplicate behind.
        val note = File(file.parentFile, "saved-to")
        if (note.exists()) delete(note.readText())
        if (chosen != null) try {
            return viaChosen(Uri.parse(chosen), file, name, path, mime, note)
        } catch (e: Exception) {
            Log.w("Publisher", "chosen folder not writable, using Download/$ROOT", e)
        }
        return if (Build.VERSION.SDK_INT >= 29) viaMediaStore(file, name, folder, mime, note) else viaFile(file, name, folder, mime, note)
    }

    private fun viaChosen(tree: Uri, file: File, name: String, path: List<String>, mime: String, note: File): Published {
        val resolver = context.contentResolver
        // One at a time, so downloads that finish together don't each create the folder.
        val dir = synchronized(this) {
            path.fold(DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))) { parent, child ->
                findFolder(tree, parent, child) ?: DocumentsContract.createDocument(resolver, parent, DocumentsContract.Document.MIME_TYPE_DIR, child)
                    ?: throw IOException("folder not created")
            }
        }
        val uri = DocumentsContract.createDocument(resolver, dir, mime, name) ?: throw IOException("file not created")
        note.writeText(uri.toString())
        try {
            resolver.openOutputStream(uri)!!.use { out -> file.inputStream().use { it.copyTo(out, 1 shl 20) } }
        } catch (e: Exception) {
            delete(uri.toString())
            throw e
        }
        return Published(uri, nameOf(uri) ?: name, file.length())
    }

    private fun findFolder(tree: Uri, parent: Uri, name: String): Uri? {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getDocumentId(parent))
        val columns = arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_MIME_TYPE)
        context.contentResolver.query(children, columns, null, null, null)?.use {
            while (it.moveToNext()) {
                if (it.getString(2) == DocumentsContract.Document.MIME_TYPE_DIR && it.getString(1).equals(name, ignoreCase = true)) {
                    return DocumentsContract.buildDocumentUriUsingTree(tree, it.getString(0))
                }
            }
        }
        return null
    }

    /** False when the folder was deleted, its card was taken out, or access was withdrawn. */
    fun usable(chosen: String): Boolean = runCatching {
        val tree = Uri.parse(chosen)
        context.contentResolver.persistedUriPermissions.any { it.uri == tree && it.isWritePermission } &&
            nameOf(DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))) != null
    }.getOrDefault(false)

    private fun nameOf(uri: Uri): String? =
        context.contentResolver.query(uri, arrayOf(MediaStore.MediaColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }

    @RequiresApi(29)
    private fun viaMediaStore(file: File, name: String, folder: String, mime: String, note: File): Published {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/$folder")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: throw IOException("MediaStore refused the file")
        note.writeText(uri.toString())
        try {
            resolver.openOutputStream(uri)!!.use { out -> file.inputStream().use { it.copyTo(out, 1 shl 20) } }
            resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw e
        }
        // The system may have added " (1)".
        return Published(uri, nameOf(uri) ?: name, file.length())
    }

    private fun viaFile(file: File, name: String, folder: String, mime: String, note: File): Published {
        @Suppress("DEPRECATION")
        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), folder).apply { mkdirs() }
        val base = name.substringBeforeLast('.')
        val ext = name.substringAfterLast('.')
        val target = generateSequence(0) { it + 1 }
            .map { File(dir, if (it == 0) name else "$base ($it).$ext") }.first { !it.exists() }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", target)
        note.writeText(uri.toString())
        file.copyTo(target)
        MediaScannerConnection.scanFile(context, arrayOf(target.path), arrayOf(mime), null)
        return Published(uri, target.name, target.length())
    }

    fun delete(uri: String) {
        val u = Uri.parse(uri)
        runCatching { if (DocumentsContract.isTreeUri(u)) DocumentsContract.deleteDocument(context.contentResolver, u) else context.contentResolver.delete(u, null, null) }
    }

    /** False once the file was deleted or moved to a trash folder, by any app. */
    fun exists(uri: String): Boolean {
        val u = Uri.parse(uri)
        return !(u.authority == MediaStore.AUTHORITY && trashed(u)) &&
            runCatching { context.contentResolver.openFileDescriptor(u, "r")?.use { true } }.getOrNull() ?: false
    }

    /** Android keeps trashed files readable. Some file managers instead move them to a hidden folder. */
    private fun trashed(uri: Uri): Boolean = runCatching {
        val flag = if (Build.VERSION.SDK_INT >= 30) MediaStore.MediaColumns.IS_TRASHED else "0"
        context.contentResolver.query(uri, arrayOf(MediaStore.MediaColumns.DATA, flag), null, null, null)
            ?.use { it.moveToFirst() && (it.getInt(1) == 1 || "/." in it.getString(0).orEmpty()) }
    }.getOrNull() ?: false

    companion object { const val ROOT = "PlayNKeep" }
}

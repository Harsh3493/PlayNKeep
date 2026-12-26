package app.tubenest.playback

import android.content.ContentProvider
import android.content.ContentValues
import android.net.Uri
import android.os.ParcelFileDescriptor
import app.tubenest.BuildConfig
import app.tubenest.download.DownloadQueue
import java.io.FileNotFoundException

/** Read-only cover art for Android Auto and the lock screen, which can't read the app's own files. */
class ArtProvider : ContentProvider() {
    override fun onCreate() = true

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val id = uri.lastPathSegment?.toLongOrNull()
        if (mode != "r" || id == null) throw FileNotFoundException(uri.toString())
        return ParcelFileDescriptor.open(DownloadQueue.thumbFile(context!!, id), ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun getType(uri: Uri) = "image/jpeg"
    override fun query(uri: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?) = null
    override fun insert(uri: Uri, values: ContentValues?) = null
    override fun delete(uri: Uri, s: String?, a: Array<out String>?) = 0
    override fun update(uri: Uri, v: ContentValues?, s: String?, a: Array<out String>?) = 0

    companion object { fun uri(id: Long): Uri = Uri.parse("content://${BuildConfig.APPLICATION_ID}.art/$id") }
}

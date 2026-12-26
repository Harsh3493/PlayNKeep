package app.tubenest.download

import android.content.Context
import android.os.Build
import android.system.Os
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_common.SharedPrefsHelper
import org.tukaani.xz.XZInputStream
import java.io.File
import java.io.IOException
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream

/**
 * ffmpeg and Python, as made by tools/pack-engine.py. They replace the library's own zips, which are more than twice the size.
 * The pack is an asset because Android stores a second copy of everything that is packed as a library.
 */
object BundledEngine {
    /** Call before YoutubeDL.init, which then finds everything in place. */
    @Synchronized
    fun install(context: Context) {
        val packages = File(context.noBackupFilesDir, "${YoutubeDL.baseName}/packages")
        val mark = File(packages, "engine")
        val parts = listOf("python", "ffmpeg")
        ZipFile(context.applicationInfo.sourceDir).use { apk ->
            val pack = Build.SUPPORTED_ABIS.firstNotNullOfOrNull { apk.getEntry("assets/engine/$it.xz") } ?: throw IOException("no engine for this device")
            val id = "${pack.crc}-${pack.size}"
            if (!mark.exists() || mark.readText() != id || parts.any { !File(packages, it).isDirectory }) {
                packages.deleteRecursively()
                packages.mkdirs()
                unpack(ZipInputStream(XZInputStream(apk.getInputStream(pack).buffered(1 shl 16)).buffered(1 shl 16)), packages)
                mark.writeText(id) // last, so an interrupted one starts over
            }
        }
        // The library compares these with the size of its own zips, which aren't there.
        listOf("pythonLibVersion", "ffmpegLibVersion").forEach { if (SharedPrefsHelper.get(context, it) != "0") SharedPrefsHelper.update(context, it, "0") }
    }

    private fun unpack(zip: ZipInputStream, target: File) = zip.use {
        var links = ""
        while (true) {
            val entry = zip.nextEntry ?: break
            if (entry.name == "links") { links = zip.readBytes().decodeToString(); continue }
            val file = File(target, entry.name)
            file.parentFile!!.mkdirs()
            file.outputStream().use { zip.copyTo(it, 1 shl 16) }
        }
        links.lineSequence().filter { it.isNotEmpty() }.forEach { line ->
            val (path, to) = line.split('\t')
            Os.symlink(to, File(target, path).apply { parentFile!!.mkdirs() }.path)
        }
    }
}

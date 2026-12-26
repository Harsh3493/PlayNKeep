package app.tubenest.core

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.zip.ZipInputStream

/** yt-dlp ships as a zip behind a "#!" line. Unpacked, Python can keep its compiled code and starts a second sooner. */
object EnginePack {
    private val VERSION = Regex("""__version__\s*=\s*['"]([^'"]+)['"]""")

    fun unpack(source: InputStream, target: File) {
        target.deleteRecursively()
        target.mkdirs()
        val root = target.canonicalPath + File.separator
        source.buffered().use { input ->
            input.mark(2)
            if (input.read() == '#'.code) while (true) { val b = input.read(); if (b == '\n'.code || b < 0) break } else input.reset()
            val zip = ZipInputStream(input)
            while (true) {
                val entry = zip.nextEntry ?: break
                val file = File(target, entry.name)
                if (!file.canonicalPath.startsWith(root)) throw IOException("bad path in engine: ${entry.name}")
                if (entry.isDirectory) file.mkdirs() else {
                    file.parentFile!!.mkdirs()
                    file.outputStream().use { zip.copyTo(it) }
                }
            }
        }
        if (!File(target, "__main__.py").exists() || version(target) == null) throw IOException("incomplete engine")
    }

    fun version(dir: File): String? =
        File(dir, "yt_dlp/version.py").takeIf { it.exists() }?.let { VERSION.find(it.readText())?.groupValues?.get(1) }
}

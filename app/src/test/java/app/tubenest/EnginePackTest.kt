package app.tubenest

import app.tubenest.core.EnginePack
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class EnginePackTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun pack(vararg files: Pair<String, String>, prefix: String = "#!/usr/bin/env python3\n"): ByteArray {
        val out = ByteArrayOutputStream().apply { write(prefix.toByteArray()) }
        ZipOutputStream(out).use { z -> files.forEach { (n, t) -> z.putNextEntry(ZipEntry(n)); z.write(t.toByteArray()); z.closeEntry() } }
        return out.toByteArray()
    }
    private val good = arrayOf("__main__.py" to "x", "yt_dlp/version.py" to "__version__ = '2026.12.12'\n")

    @Test fun unpacksWithAndWithoutTheFirstLine() {
        listOf("#!/usr/bin/env python3\n", "").forEach { prefix ->
            val dir = File(tmp.root, "e").apply { mkdirs(); File(this, "old.py").writeText("old") }
            EnginePack.unpack(pack(*good, prefix = prefix).inputStream(), dir)
            assertEquals("2026.12.12", EnginePack.version(dir))
            assertFalse(File(dir, "old.py").exists())
        }
    }

    @Test fun refusesBrokenOrHostileFiles() {
        assertThrows(IOException::class.java) { EnginePack.unpack(pack("__main__.py" to "x").inputStream(), tmp.newFolder()) }
        assertThrows(IOException::class.java) { EnginePack.unpack("not a zip".byteInputStream(), tmp.newFolder()) }
        assertThrows(IOException::class.java) { EnginePack.unpack(pack("../evil.py" to "x", *good).inputStream(), tmp.newFolder("d")) }
        assertFalse(File(tmp.root, "evil.py").exists())
    }
}

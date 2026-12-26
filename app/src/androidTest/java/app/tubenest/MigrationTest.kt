package app.tubenest

import android.database.sqlite.SQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.tubenest.data.Db
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MigrationTest {
    /** Updating from 1.1 must keep the list of finished downloads. */
    @Test fun keepsDownloadsFromVersion1() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "migration-test.db"
        context.deleteDatabase(name)
        SQLiteDatabase.openOrCreateDatabase(context.getDatabasePath(name).apply { parentFile!!.mkdirs() }, null).use {
            it.execSQL(
                "CREATE TABLE downloads (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, videoId TEXT NOT NULL, title TEXT NOT NULL, author TEXT NOT NULL, thumbnail TEXT, " +
                    "durationSec INTEGER NOT NULL, kind TEXT NOT NULL, quality INTEGER NOT NULL, withSound INTEGER NOT NULL, format TEXT NOT NULL, expectedBytes INTEGER NOT NULL, " +
                    "status TEXT NOT NULL, savedFraction REAL NOT NULL, error TEXT, fileUri TEXT, fileName TEXT, fileBytes INTEGER NOT NULL, createdAt INTEGER NOT NULL, finishedAt INTEGER NOT NULL)",
            )
            it.execSQL("INSERT INTO downloads VALUES (7,'v','Old song','A',NULL,5,'AUDIO',192,1,'251',9,'DONE',0,NULL,'file:///x','x.mp3',9,1,2)")
            it.version = 1
        }
        val db = Db.open(context, name)
        try {
            val item = runBlocking { db.downloads().get(7) }!!
            assertEquals("Old song", item.title)
            assertNull(item.folder)
            assertNull(item.clip)
            org.junit.Assert.assertFalse(item.surround)
            // Room checks the new tables against their classes when it opens them.
            assertEquals(emptyList<Any>(), runBlocking { db.mine().observeAll(app.tubenest.core.Site.YOUTUBE).first() })
        } finally { db.close(); context.deleteDatabase(name) }
    }
}

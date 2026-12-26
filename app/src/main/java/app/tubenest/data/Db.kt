package app.tubenest.data

import android.content.Context
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import app.tubenest.core.Clip
import kotlinx.coroutines.flow.Flow

enum class Kind { VIDEO, AUDIO }
enum class Status { QUEUED, RUNNING, PAUSED, FAILED, DONE }

@Entity(tableName = "downloads")
data class DownloadItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val videoId: String,
    val title: String,
    val author: String,
    val thumbnail: String?,
    val durationSec: Long,
    val kind: Kind,
    /** "p" for video, kbps for audio. */
    val quality: Int,
    val withSound: Boolean,
    /** yt-dlp format selector. Empty until YouTube has been asked: added early from the sheet, or from a playlist. */
    val format: String,
    val expectedBytes: Long,
    val status: Status = Status.QUEUED,
    /** Overall progress when it was paused, 0..1. */
    val savedFraction: Float = 0f,
    val error: String? = null,
    val fileUri: String? = null,
    val fileName: String? = null,
    val fileBytes: Long = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val finishedAt: Long = 0,
    /** For playlists: the folder the files go in, and the position ("07") in front of the name. */
    val folder: String? = null,
    val track: String? = null,
    /** Only this part of the video, in seconds; [durationSec] and [expectedBytes] are then the part's. Both null for all of it. */
    val startSec: Long? = null,
    val endSec: Long? = null,
    /** The finished file is no longer on the phone. Kept out of every list, but remembered in case it comes back from the trash or an SD card. */
    @ColumnInfo(defaultValue = "0") val missing: Boolean = false,
    /** With 5.1 sound instead of stereo. */
    @ColumnInfo(defaultValue = "0") val surround: Boolean = false,
) {
    val clip: Clip? get() = if (startSec == null && endSec == null) null else Clip(startSec ?: 0, endSec)

    /** "1080p", "1080p, no sound", "320kbps" or "1080p, 0:30 to 1:15". */
    val tag: String
        get() = when {
            kind == Kind.AUDIO -> "${quality}kbps"
            surround -> "${quality}p, 5.1"
            withSound -> "${quality}p"
            else -> "${quality}p, no sound"
        } + clip?.let { ", ${it.label}" }.orEmpty()
}

/** The copy of [new] that is on the phone or on its way: the same video, or part of it, in the same form. */
fun List<DownloadItem>.existing(new: DownloadItem, anyQuality: Boolean = false): DownloadItem? = filter {
    !it.missing && it.videoId == new.videoId && it.kind == new.kind && it.withSound == new.withSound && it.surround == new.surround &&
        it.startSec == new.startSec && it.endSec == new.endSec && (anyQuality || it.quality == new.quality)
}.minByOrNull { it.status != Status.DONE }

@Dao
interface DownloadDao {
    @Query("SELECT * FROM downloads WHERE missing = 0 ORDER BY createdAt DESC") fun observeAll(): Flow<List<DownloadItem>>
    @Query("SELECT * FROM downloads WHERE id = :id") suspend fun get(id: Long): DownloadItem?
    @Query("SELECT * FROM downloads WHERE status = 'QUEUED' ORDER BY createdAt, id") suspend fun queued(): List<DownloadItem>
    @Query("SELECT * FROM downloads WHERE status = 'DONE' AND kind = 'AUDIO' AND missing = 0 ORDER BY finishedAt DESC") suspend fun songs(): List<DownloadItem>
    /** Including the missing ones. */
    @Query("SELECT * FROM downloads WHERE status = 'DONE'") suspend fun finished(): List<DownloadItem>
    @Query("SELECT id FROM downloads WHERE status = 'DONE' AND missing = 0") fun observePlayable(): Flow<List<Long>>
    @Query("UPDATE downloads SET missing = :missing WHERE id = :id") suspend fun setMissing(id: Long, missing: Boolean)
    @Insert suspend fun insert(item: DownloadItem): Long
    @Insert suspend fun insertAll(items: List<DownloadItem>)
    @Query("SELECT * FROM downloads WHERE status != 'DONE'") suspend fun unfinished(): List<DownloadItem>
    @Query("DELETE FROM downloads WHERE status != 'DONE'") suspend fun deleteUnfinished()
    @Query("UPDATE downloads SET status = 'QUEUED', error = NULL WHERE status IN ('PAUSED', 'FAILED')") suspend fun requeueStopped()
    @Query("UPDATE downloads SET title = :title, author = :author, thumbnail = :thumbnail, durationSec = :durationSec, quality = :quality, withSound = :withSound, format = :format, expectedBytes = :bytes WHERE id = :id")
    suspend fun resolve(id: Long, title: String, author: String, thumbnail: String?, durationSec: Long, quality: Int, withSound: Boolean, format: String, bytes: Long)
    @Query("UPDATE downloads SET status = :status, error = :error WHERE id = :id") suspend fun setStatus(id: Long, status: Status, error: String? = null)
    /** Changes state only if nobody changed it meanwhile; returns the number of rows changed. */
    @Query("UPDATE downloads SET status = :to, error = :error WHERE id = :id AND status = :from")
    suspend fun move(id: Long, from: Status, to: Status, error: String? = null): Int
    @Query("UPDATE downloads SET savedFraction = :fraction WHERE id = :id") suspend fun setFraction(id: Long, fraction: Float)
    @Query("UPDATE downloads SET status = 'DONE', error = NULL, fileUri = :uri, fileName = :name, fileBytes = :bytes, finishedAt = :at WHERE id = :id")
    suspend fun finish(id: Long, uri: String, name: String, bytes: Long, at: Long)
    @Query("UPDATE downloads SET status = 'QUEUED' WHERE status = 'RUNNING'") suspend fun requeueInterrupted()
    @Query("DELETE FROM downloads WHERE id = :id") suspend fun delete(id: Long)
}

@Database(entities = [DownloadItem::class, MineItem::class, MyList::class], version = 6, exportSchema = false)
abstract class Db : RoomDatabase() {
    abstract fun downloads(): DownloadDao
    abstract fun mine(): MineDao

    companion object {
        private val PLAYLISTS = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE downloads ADD COLUMN folder TEXT")
                db.execSQL("ALTER TABLE downloads ADD COLUMN track TEXT")
            }
        }

        private val CLIPS = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE downloads ADD COLUMN startSec INTEGER")
                db.execSQL("ALTER TABLE downloads ADD COLUMN endSec INTEGER")
            }
        }

        private val MISSING = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) = db.execSQL("ALTER TABLE downloads ADD COLUMN missing INTEGER NOT NULL DEFAULT 0")
        }

        private val SURROUND = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) = db.execSQL("ALTER TABLE downloads ADD COLUMN surround INTEGER NOT NULL DEFAULT 0")
        }

        private val MINE = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE mine (list INTEGER NOT NULL, site TEXT NOT NULL, id TEXT NOT NULL, what TEXT NOT NULL, title TEXT NOT NULL, author TEXT NOT NULL, authorId TEXT, image TEXT, avatar TEXT, info TEXT NOT NULL, " +
                        "length TEXT NOT NULL, source TEXT, at INTEGER NOT NULL, positionMs INTEGER NOT NULL, durationMs INTEGER NOT NULL, PRIMARY KEY(list, site, id))",
                )
                db.execSQL("CREATE TABLE my_lists (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, site TEXT NOT NULL, name TEXT NOT NULL, at INTEGER NOT NULL)")
            }
        }

        fun open(context: Context, name: String = "tubenest.db"): Db =
            Room.databaseBuilder(context, Db::class.java, name).addMigrations(PLAYLISTS, CLIPS, MISSING, SURROUND, MINE).build()
    }
}

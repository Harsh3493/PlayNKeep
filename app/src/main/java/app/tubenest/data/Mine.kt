package app.tubenest.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import app.tubenest.core.Site
import app.tubenest.tube.Item
import app.tubenest.tube.What
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** An entry of one of the person's own lists. [list] is one of [Mine]'s or a [MyList.id]. */
@Entity(tableName = "mine", primaryKeys = ["list", "site", "id"])
data class MineItem(
    val list: Long, val site: Site, val id: String, val what: What, val title: String, val author: String = "", val authorId: String? = null, val image: String? = null, val avatar: String? = null,
    val info: String = "", val length: String = "", val source: String? = null, val at: Long = System.currentTimeMillis(),
    /** How far it was watched. */
    val positionMs: Long = 0, val durationMs: Long = 0,
) {
    val item get() = Item(what, id, title, author, authorId, image, avatar, info, length, list = source)
    /** Where to go on; from the beginning when it had only begun or was nearly over. */
    val resumeMs get() = if (positionMs > 20_000 && positionMs < durationMs * 0.93) positionMs else 0
}

@Entity(tableName = "my_lists")
data class MyList(@PrimaryKey(autoGenerate = true) val id: Long = 0, val site: Site, val name: String, val at: Long = System.currentTimeMillis())

@Dao
interface MineDao {
    @Query("SELECT * FROM mine WHERE list = :list AND site = :site ORDER BY at DESC") fun observe(list: Long, site: Site): Flow<List<MineItem>>
    @Query("SELECT * FROM mine WHERE site = :site ORDER BY at DESC") fun observeAll(site: Site): Flow<List<MineItem>>
    @Query("SELECT * FROM my_lists WHERE site = :site ORDER BY at DESC") fun observeLists(site: Site): Flow<List<MyList>>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun put(item: MineItem)
    @Insert suspend fun create(list: MyList): Long
    @Query("DELETE FROM mine WHERE list = :list AND site = :site AND id = :id") suspend fun remove(list: Long, site: Site, id: String)
    @Query("DELETE FROM mine WHERE list = :list AND site = :site") suspend fun clear(list: Long, site: Site)
    @Query("DELETE FROM my_lists WHERE id = :id") suspend fun delete(id: Long)
    @Query("UPDATE mine SET positionMs = :position, durationMs = :duration WHERE list = -3 AND site = :site AND id = :id") suspend fun position(site: Site, id: String, position: Long, duration: Long)
    /** Old history only slows things down. */
    @Query("DELETE FROM mine WHERE list = :list AND site = :site AND id NOT IN (SELECT id FROM mine WHERE list = :list AND site = :site ORDER BY at DESC LIMIT :keep)") suspend fun trim(list: Long, site: Site, keep: Int)
}

/** What an account would keep: subscriptions, likes, history, playlists and searches. Only ever on this phone. */
class Mine(private val dao: MineDao, private val scope: CoroutineScope) {
    private val all = Site.entries.associateWith { site -> dao.observeAll(site).stateIn(scope, SharingStarted.Eagerly, null) }
    private val lists = Site.entries.associateWith { site -> dao.observeLists(site).stateIn(scope, SharingStarted.Eagerly, emptyList()) }

    /** Null until it has been read. Newest first. */
    fun everything(site: Site): StateFlow<List<MineItem>?> = all.getValue(site)
    fun of(list: Long, site: Site): Flow<List<MineItem>> = all.getValue(site).map { a -> a.orEmpty().filter { it.list == list } }
    fun lists(site: Site): StateFlow<List<MyList>> = lists.getValue(site)
    fun has(list: Long, site: Site, id: String) = all.getValue(site).value?.any { it.list == list && it.id == id } == true
    fun resumeAt(site: Site, id: String) = all.getValue(site).value?.firstOrNull { it.list == HISTORY && it.id == id }?.resumeMs ?: 0

    /** Histories that are not added to for now. Kept in the settings. */
    var paused by mutableStateOf(emptySet<String>())
    fun pauseKey(list: Long, site: Site) = "${site.name}$list"
    fun isPaused(list: Long, site: Site) = pauseKey(list, site) in paused

    fun add(list: Long, site: Site, item: Item) = go { dao.put(item.kept(list, site)) }
    fun remove(list: Long, site: Site, id: String) = go { dao.remove(list, site, id) }
    fun toggle(list: Long, site: Site, item: Item) { if (has(list, site, item.id)) remove(list, site, item.id) else add(list, site, item) }

    fun watched(site: Site, item: Item) = go {
        if (isPaused(HISTORY, site)) return@go
        val before = all.getValue(site).value?.firstOrNull { it.list == HISTORY && it.id == item.id }
        dao.put(item.kept(HISTORY, site).copy(positionMs = before?.positionMs ?: 0, durationMs = before?.durationMs ?: 0))
        dao.trim(HISTORY, site, 500)
    }
    fun position(site: Site, id: String, positionMs: Long, durationMs: Long) = go { dao.position(site, id, positionMs, durationMs) }

    fun searched(site: Site, query: String) = go { if (isPaused(SEARCHES, site)) return@go; dao.put(Item(What.VIDEO, query, query).kept(SEARCHES, site)); dao.trim(SEARCHES, site, 40) }

    fun newList(site: Site, name: String, first: Item?) = go { val id = dao.create(MyList(site = site, name = name)); if (first != null) dao.put(first.kept(id, site)) }
    fun deleteList(list: MyList) = go { dao.delete(list.id); dao.clear(list.id, list.site) }
    /** What was watched, heard and searched for. Likes, subscriptions and playlists stay. */
    fun forget() = go { for (site in Site.entries) { dao.clear(HISTORY, site); dao.clear(SEARCHES, site) } }
    fun clear(list: Long, site: Site) = go { dao.clear(list, site) }

    private fun go(what: suspend () -> Unit) { scope.launch { what() } }
    private fun Item.kept(list: Long, site: Site) = MineItem(list, site, id, what, title, by, byId, image, avatar, info, length, this.list)

    companion object {
        const val SUBSCRIPTIONS = -1L
        const val LIKES = -2L
        const val HISTORY = -3L
        const val LATER = -4L
        const val SEARCHES = -5L
    }
}

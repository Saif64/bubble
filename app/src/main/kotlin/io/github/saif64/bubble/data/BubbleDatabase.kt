package io.github.saif64.bubble.data

import android.content.Context
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** Per-thread settings Android's message store can't hold (spec §8). Thread ids come from the Telephony provider. */
@Entity(tableName = "thread_prefs")
data class ThreadPrefs(
    @PrimaryKey @ColumnInfo(name = "thread_id") val threadId: Long,
    @ColumnInfo(name = "custom_name") val customName: String? = null,
    @ColumnInfo(name = "pinned_at") val pinnedAt: Long? = null,
    @ColumnInfo(name = "muted_until") val mutedUntil: Long? = null,
    /** ARGB, or null for the theme's own bubble colour. */
    @ColumnInfo(name = "bubble_color") val bubbleColor: Int? = null,
    val wallpaper: String? = null,
    @ColumnInfo(name = "sound_uri") val soundUri: String? = null,
    @ColumnInfo(name = "always_ring") val alwaysRing: Boolean = false,
    @ColumnInfo(name = "last_sub_id") val lastSubId: Int? = null,
)

enum class BlockType { Number, Word }

/** A blocked number or word (screen 23). Blocked texts are stored but never announced. */
@Entity(tableName = "block_rule")
data class BlockRule(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: BlockType,
    val value: String,
)

@Dao
interface ThreadPrefsDao {
    @Query("SELECT * FROM thread_prefs WHERE thread_id = :threadId")
    fun observe(threadId: Long): Flow<ThreadPrefs?>

    @Query("SELECT * FROM thread_prefs WHERE thread_id = :threadId")
    suspend fun get(threadId: Long): ThreadPrefs?

    @Query("SELECT thread_id FROM thread_prefs WHERE pinned_at IS NOT NULL ORDER BY pinned_at")
    fun pinned(): Flow<List<Long>>

    @Upsert
    suspend fun upsert(prefs: ThreadPrefs)
}

@Dao
interface BlockRuleDao {
    @Query("SELECT * FROM block_rule ORDER BY id")
    fun observe(): Flow<List<BlockRule>>

    @Query("SELECT * FROM block_rule")
    suspend fun all(): List<BlockRule>

    @Insert
    suspend fun insert(rule: BlockRule)

    @Delete
    suspend fun delete(rule: BlockRule)
}

/** Bubble's own database, "bubble.db": extras only, never a copy of the messages (ADR-002). */
@Database(entities = [ThreadPrefs::class, BlockRule::class], version = 1)
abstract class BubbleDatabase : RoomDatabase() {
    abstract fun threadPrefs(): ThreadPrefsDao

    abstract fun blockRules(): BlockRuleDao

    companion object {
        fun open(context: Context): BubbleDatabase = Room.databaseBuilder(context, BubbleDatabase::class.java, "bubble.db").build()
    }
}

package io.github.saif64.bubble.data

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.FtsOptions
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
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

/**
 * What Bubble knows about one message beyond the provider (spec §8). [kind] is "sms" or "mms"; [providerId] the
 * provider's row id. Slice 8 stores reactions kept on this phone; the smart inbox fills the rest.
 */
@Entity(tableName = "message_meta", primaryKeys = ["kind", "provider_id"])
data class MessageMeta(
    val kind: String,
    @ColumnInfo(name = "provider_id") val providerId: Long,
    val category: String? = null,
    val code: String? = null,
    @ColumnInfo(name = "amount_minor") val amountMinor: Long? = null,
    val direction: String? = null,
    val counterparty: String? = null,
    val reaction: String? = null,
)

/**
 * The search index (spec §8): message text with Bangla digits made ASCII, so "৪৮২৯১৩" and "482913" both match.
 * Disposable: it can be rebuilt from the provider at any time. `remove_diacritics=0` keeps Bangla vowel signs.
 */
@Fts4(tokenizer = FtsOptions.TOKENIZER_UNICODE61, tokenizerArgs = ["remove_diacritics=0"], notIndexed = ["kind", "provider_id"])
@Entity(tableName = "message_fts")
data class MessageFts(
    val kind: String,
    @ColumnInfo(name = "provider_id") val providerId: Long,
    val address: String,
    val body: String,
)

@Dao
interface MessageFtsDao {
    @Query("SELECT provider_id FROM message_fts WHERE message_fts MATCH :match AND kind = 'sms' ORDER BY ABS(provider_id) DESC LIMIT 400")
    suspend fun search(match: String): List<Long>

    @Query("SELECT MAX(provider_id) FROM message_fts WHERE kind = :kind")
    suspend fun lastId(kind: String): Long?

    // Large results are read window by window; a transaction keeps a write in between from corrupting them.
    @Transaction
    @Query("SELECT provider_id FROM message_fts WHERE kind = :kind")
    suspend fun ids(kind: String): List<Long>

    @Insert
    suspend fun insert(rows: List<MessageFts>)

    @Query("DELETE FROM message_fts WHERE kind = :kind AND provider_id IN (:ids)")
    suspend fun delete(
        kind: String,
        ids: List<Long>,
    )
}

enum class Repeat { None, Daily, Weekly }

enum class ScheduleStatus { Pending, Sent, SentLate, Failed }

/** A text waiting to go out (spec §8, screen 14). [threadId] lets its chat show it as a dashed bubble. */
@Entity(tableName = "scheduled_message")
data class ScheduledMessage(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Comma-separated numbers; one for now (group sends arrive with MMS). */
    val recipients: String,
    val body: String,
    @ColumnInfo(name = "sub_id") val subId: Int,
    @ColumnInfo(name = "send_at") val sendAt: Long,
    val repeat: Repeat = Repeat.None,
    val status: ScheduleStatus = ScheduleStatus.Pending,
    @ColumnInfo(name = "thread_id") val threadId: Long,
)

@Dao
interface ScheduledDao {
    @Query("SELECT * FROM scheduled_message WHERE status IN ('Pending', 'Failed') ORDER BY send_at")
    fun waiting(): Flow<List<ScheduledMessage>>

    @Query("SELECT * FROM scheduled_message WHERE status = 'Pending' ORDER BY send_at")
    suspend fun allPending(): List<ScheduledMessage>

    @Query("SELECT * FROM scheduled_message WHERE id = :id")
    suspend fun get(id: Long): ScheduledMessage?

    @Insert
    suspend fun insert(message: ScheduledMessage): Long

    @Upsert
    suspend fun upsert(message: ScheduledMessage)

    @Delete
    suspend fun delete(message: ScheduledMessage)
}

/** "Move to …" (spec §10): the user's own category for a sender, which wins over the classifier. */
@Entity(tableName = "category_override")
data class CategoryOverride(
    @PrimaryKey val address: String,
    val category: String,
)

@Dao
interface CategoryOverrideDao {
    @Query("SELECT * FROM category_override")
    suspend fun all(): List<CategoryOverride>

    @Upsert
    suspend fun upsert(override: CategoryOverride)
}

@Dao
interface MessageMetaDao {
    @Query("SELECT * FROM message_meta WHERE reaction IS NOT NULL")
    fun reactions(): Flow<List<MessageMeta>>

    /**
     * Every classified SMS, for the smart inbox. Tens of thousands of rows don't fit one cursor window, and the
     * indexer writes while this reads: the transaction keeps every window from the same snapshot.
     */
    @Transaction
    @Query("SELECT * FROM message_meta WHERE kind = 'sms' AND category IS NOT NULL")
    fun classified(): Flow<List<MessageMeta>>

    @Transaction
    @Query("SELECT * FROM message_meta WHERE kind = 'sms' AND category = :category")
    suspend fun inCategory(category: String): List<MessageMeta>

    @Query("DELETE FROM message_meta WHERE kind = 'sms' AND provider_id IN (:ids)")
    suspend fun delete(ids: List<Long>)

    @Upsert
    suspend fun upsertAll(rows: List<MessageMeta>)

    /** Refiles everything already received from [address]. */
    @Query("UPDATE message_meta SET category = :category WHERE kind = 'sms' AND counterparty = :address")
    suspend fun refile(
        address: String,
        category: String,
    )

    @Query("SELECT * FROM message_meta WHERE kind = :kind AND provider_id = :id")
    suspend fun get(
        kind: String,
        id: Long,
    ): MessageMeta?

    @Upsert
    suspend fun upsert(meta: MessageMeta)
}

@Dao
interface ThreadPrefsDao {
    @Query("SELECT * FROM thread_prefs WHERE thread_id = :threadId")
    fun observe(threadId: Long): Flow<ThreadPrefs?>

    @Query("SELECT * FROM thread_prefs WHERE thread_id = :threadId")
    suspend fun get(threadId: Long): ThreadPrefs?

    @Query("SELECT thread_id FROM thread_prefs WHERE pinned_at IS NOT NULL ORDER BY pinned_at")
    fun pinned(): Flow<List<Long>>

    @Query("SELECT thread_id FROM thread_prefs WHERE muted_until IS NOT NULL")
    fun muted(): Flow<List<Long>>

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
@Database(
    entities = [
        ThreadPrefs::class,
        BlockRule::class,
        MessageMeta::class,
        MessageFts::class,
        CategoryOverride::class,
        ScheduledMessage::class,
    ],
    version = 5,
    autoMigrations = [
        AutoMigration(from = 1, to = 2),
        AutoMigration(from = 2, to = 3),
        AutoMigration(from = 3, to = 4),
        AutoMigration(from = 4, to = 5),
    ],
)
abstract class BubbleDatabase : RoomDatabase() {
    abstract fun threadPrefs(): ThreadPrefsDao

    abstract fun blockRules(): BlockRuleDao

    abstract fun messageMeta(): MessageMetaDao

    abstract fun messageFts(): MessageFtsDao

    abstract fun categoryOverrides(): CategoryOverrideDao

    abstract fun scheduled(): ScheduledDao

    companion object {
        fun open(context: Context): BubbleDatabase = Room.databaseBuilder(context, BubbleDatabase::class.java, "bubble.db").build()
    }
}

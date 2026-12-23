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
import androidx.room.Index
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
@Entity(
    tableName = "message_meta",
    primaryKeys = ["kind", "provider_id"],
    // Both cover the home's queries (ADR-011), so SQLite answers them without reading the rows.
    indices = [Index("thread_id", "date", "category"), Index("category", "date")],
)
data class MessageMeta(
    val kind: String,
    @ColumnInfo(name = "provider_id") val providerId: Long,
    val category: String? = null,
    val code: String? = null,
    @ColumnInfo(name = "amount_minor") val amountMinor: Long? = null,
    val direction: String? = null,
    val counterparty: String? = null,
    val reaction: String? = null,
    /** The received text's chat and time, so the home can ask for the newest per chat (ADR-011). */
    @ColumnInfo(name = "thread_id", defaultValue = "0") val threadId: Long = 0,
    @ColumnInfo(defaultValue = "0") val date: Long = 0,
)

/** How far the index has read (ADR-011): the one row of `index_state`. Saved last, so a stopped sync starts again. */
@Entity(tableName = "index_state")
data class IndexState(
    @PrimaryKey val id: Int = 0,
    @ColumnInfo(name = "last_sms") val lastSms: Long,
    @ColumnInfo(name = "last_mms") val lastMms: Long,
    /** SMS and MMS in Android's store then; a different count means something was deleted. */
    val count: Int,
    /** The sorting rules every text was filed with. */
    val rules: Int,
)

@Dao
interface IndexStateDao {
    @Query("SELECT * FROM index_state WHERE id = 0")
    suspend fun get(): IndexState?

    @Upsert
    suspend fun put(state: IndexState)
}

/** A chat's newest filed text. */
data class ThreadCategory(
    @ColumnInfo(name = "thread_id") val threadId: Long,
    val category: String,
    val date: Long,
)

/** A chat's newest payment. */
data class ThreadPayment(
    @ColumnInfo(name = "thread_id") val threadId: Long,
    @ColumnInfo(name = "amount_minor") val amountMinor: Long?,
    val direction: String?,
    val date: Long,
)

data class DirectionTotal(
    val direction: String?,
    val total: Long,
)

/**
 * The search index (spec §8): message text with Bangla digits made ASCII, so "৪৮২৯১৩" and "482913" both match, and
 * after it the text's Bangla words by sound (v2.8). Never shown: a text is always read from Android's store.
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

/** Where the search index keeps a message. */
data class IndexedRow(
    val rowid: Long,
    @ColumnInfo(name = "provider_id") val providerId: Long,
)

@Dao
interface MessageFtsDao {
    @Query("SELECT provider_id FROM message_fts WHERE message_fts MATCH :match AND kind = 'sms' ORDER BY ABS(provider_id) DESC LIMIT 400")
    suspend fun search(match: String): List<Long>

    // Large results are read window by window; a transaction keeps a write in between from corrupting them.
    @Transaction
    @Query("SELECT rowid, provider_id FROM message_fts WHERE kind = :kind")
    suspend fun rows(kind: String): List<IndexedRow>

    @Insert
    suspend fun insert(rows: List<MessageFts>)

    @Query("DELETE FROM message_fts WHERE rowid IN (:rowids)")
    suspend fun delete(rowids: List<Long>)

    /** Both or neither: an app killed in between doesn't leave texts that can't be found. */
    @Transaction
    suspend fun replace(
        rowids: List<Long>,
        rows: List<MessageFts>,
    ) {
        delete(rowids)
        insert(rows)
    }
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

/** What was typed in a chat and not sent. */
@Entity(tableName = "draft")
data class Draft(
    @PrimaryKey @ColumnInfo(name = "thread_id") val threadId: Long,
    val body: String,
)

@Dao
interface DraftDao {
    @Query("SELECT * FROM draft")
    fun all(): Flow<List<Draft>>

    @Query("SELECT body FROM draft WHERE thread_id = :threadId")
    suspend fun get(threadId: Long): String?

    @Upsert
    suspend fun upsert(draft: Draft)

    @Query("DELETE FROM draft WHERE thread_id = :threadId")
    suspend fun delete(threadId: Long)
}

/** "Remind me" on a message: only its id, never its text (ADR-002). */
@Entity(tableName = "reminder")
data class Reminder(
    @PrimaryKey @ColumnInfo(name = "message_id") val messageId: Long,
    @ColumnInfo(name = "thread_id") val threadId: Long,
    val at: Long,
)

@Dao
interface ReminderDao {
    @Query("SELECT * FROM reminder")
    fun observe(): Flow<List<Reminder>>

    @Query("SELECT * FROM reminder ORDER BY at")
    suspend fun all(): List<Reminder>

    @Upsert
    suspend fun upsert(reminder: Reminder)

    @Query("DELETE FROM reminder WHERE message_id = :messageId")
    suspend fun delete(messageId: Long)
}

/** A chat the user hid, by its sender's key (ADR-014), so it holds for threads that come later too. */
@Entity(tableName = "hidden_sender")
data class HiddenSender(
    @PrimaryKey val sender: String,
)

/** A message the user hid. Android reuses ids, so [date] tells it from a later one. */
@Entity(tableName = "hidden_message")
data class HiddenMessage(
    @PrimaryKey @ColumnInfo(name = "message_id") val messageId: Long,
    @ColumnInfo(name = "thread_id") val threadId: Long,
    val date: Long,
)

@Dao
interface HiddenDao {
    @Query("SELECT * FROM hidden_sender")
    fun senders(): Flow<List<HiddenSender>>

    @Query("SELECT * FROM hidden_message")
    fun messages(): Flow<List<HiddenMessage>>

    @Query("SELECT * FROM hidden_sender")
    suspend fun allSenders(): List<HiddenSender>

    @Query("SELECT * FROM hidden_message")
    suspend fun allMessages(): List<HiddenMessage>

    /** The same for code that can't suspend. Off the main thread only. */
    @Query("SELECT * FROM hidden_sender")
    fun readSenders(): List<HiddenSender>

    @Query("SELECT * FROM hidden_message")
    fun readMessages(): List<HiddenMessage>

    @Upsert
    suspend fun hide(sender: HiddenSender)

    @Upsert
    suspend fun hide(message: HiddenMessage)

    @Query("DELETE FROM hidden_sender WHERE sender = :sender")
    suspend fun unhide(sender: String)

    @Query("DELETE FROM hidden_message WHERE message_id IN (:ids)")
    suspend fun unhide(ids: List<Long>)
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

    @Query("SELECT * FROM category_override")
    fun observe(): Flow<List<CategoryOverride>>

    @Upsert
    suspend fun upsert(override: CategoryOverride)
}

@Dao
interface MessageMetaDao {
    @Query("SELECT * FROM message_meta WHERE reaction IS NOT NULL")
    fun reactions(): Flow<List<MessageMeta>>

    @Query("SELECT * FROM message_meta WHERE reaction IS NOT NULL")
    suspend fun allReactions(): List<MessageMeta>

    // With MAX, SQLite takes the other columns from the row holding the maximum. A hidden text doesn't sort its chat.
    @Query(
        "SELECT thread_id, category, MAX(date) AS date FROM message_meta " +
            "WHERE category IS NOT NULL AND category != 'Hidden' GROUP BY thread_id",
    )
    fun newestCategories(): Flow<List<ThreadCategory>>

    @Query(
        "SELECT thread_id, amount_minor, direction, MAX(date) AS date FROM message_meta WHERE category = 'Money' GROUP BY thread_id",
    )
    fun newestPayments(): Flow<List<ThreadPayment>>

    /**
     * The same amount out of one sender's account and into another's within ten minutes is the user's own money moving
     * (a bank's debit and bKash's Add Money): neither earned nor spent.
     * shortcut: matched by amount and time only, compare account numbers if a real payment is ever left out.
     */
    @Query(
        "SELECT m.direction AS direction, SUM(m.amount_minor) AS total FROM message_meta m " +
            "WHERE m.category = 'Money' AND m.date >= :since AND m.amount_minor IS NOT NULL AND NOT EXISTS (" +
            "SELECT 1 FROM message_meta o WHERE o.category = 'Money' AND o.date BETWEEN m.date - 600000 AND m.date + 600000 " +
            "AND o.amount_minor = m.amount_minor AND o.direction != m.direction AND o.counterparty != m.counterparty) " +
            "GROUP BY m.direction",
    )
    fun moneySince(since: Long): Flow<List<DirectionTotal>>

    /** [moneySince] between [since] and [until], read once: the day's money before the newest text (ADR-016). */
    @Query(
        "SELECT m.direction AS direction, SUM(m.amount_minor) AS total FROM message_meta m " +
            "WHERE m.category = 'Money' AND m.date >= :since AND m.date < :until AND m.amount_minor IS NOT NULL AND NOT EXISTS (" +
            "SELECT 1 FROM message_meta o WHERE o.category = 'Money' AND o.date BETWEEN m.date - 600000 AND m.date + 600000 " +
            "AND o.amount_minor = m.amount_minor AND o.direction != m.direction AND o.counterparty != m.counterparty) " +
            "GROUP BY m.direction",
    )
    suspend fun moneyBetween(
        since: Long,
        until: Long,
    ): List<DirectionTotal>

    /** The chats with a bank text since [since]: what Mark read on Money today marks read (ADR-016). */
    @Query("SELECT DISTINCT thread_id FROM message_meta WHERE category = 'Money' AND date >= :since AND thread_id > 0")
    suspend fun moneyThreadsSince(since: Long): List<Long>

    @Query(
        "SELECT EXISTS(SELECT 1 FROM message_meta WHERE category = 'Money' AND direction = 'Out' " +
            "AND amount_minor = :amountMinor AND date >= :since)",
    )
    suspend fun paidSince(
        amountMinor: Long,
        since: Long,
    ): Boolean

    /** MMS (negative ids) never get a ticket. */
    @Query("SELECT * FROM message_meta WHERE category = 'Codes' AND provider_id > 0 ORDER BY date DESC LIMIT 10")
    fun newestCodes(): Flow<List<MessageMeta>>

    /** Large results are read window by window; the transaction keeps the windows from one snapshot. */
    @Transaction
    @Query("SELECT * FROM message_meta WHERE category = :category ORDER BY date DESC")
    fun filedUnder(category: String): Flow<List<MessageMeta>>

    @Query("SELECT EXISTS(SELECT 1 FROM message_meta WHERE thread_id = :threadId AND category = :category)")
    suspend fun holds(
        threadId: Long,
        category: String,
    ): Boolean

    @Transaction
    @Query("SELECT * FROM message_meta WHERE kind = 'sms' AND category = :category")
    suspend fun inCategory(category: String): List<MessageMeta>

    /** Goes off whenever a text is filed, moved, hidden or gone, even when the count stays the same. */
    @Query("SELECT COUNT(*) FROM message_meta")
    fun filed(): Flow<Int>

    @Query("DELETE FROM message_meta WHERE kind = 'sms' AND provider_id IN (:ids)")
    suspend fun delete(ids: List<Long>)

    @Upsert
    suspend fun upsertAll(rows: List<MessageMeta>)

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
        IndexState::class,
        Draft::class,
        Reminder::class,
        HiddenSender::class,
        HiddenMessage::class,
    ],
    version = 7,
    autoMigrations = [
        AutoMigration(from = 1, to = 2),
        AutoMigration(from = 2, to = 3),
        AutoMigration(from = 3, to = 4),
        AutoMigration(from = 4, to = 5),
        AutoMigration(from = 5, to = 6),
        AutoMigration(from = 6, to = 7),
    ],
)
abstract class BubbleDatabase : RoomDatabase() {
    abstract fun threadPrefs(): ThreadPrefsDao

    abstract fun blockRules(): BlockRuleDao

    abstract fun messageMeta(): MessageMetaDao

    abstract fun messageFts(): MessageFtsDao

    abstract fun categoryOverrides(): CategoryOverrideDao

    abstract fun scheduled(): ScheduledDao

    abstract fun indexState(): IndexStateDao

    abstract fun drafts(): DraftDao

    abstract fun reminders(): ReminderDao

    abstract fun hidden(): HiddenDao

    companion object {
        fun open(context: Context): BubbleDatabase = Room.databaseBuilder(context, BubbleDatabase::class.java, "bubble.db").build()
    }
}

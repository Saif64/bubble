package io.github.saif64.bubble.testing

import android.content.ContentProvider
import android.content.ContentUris
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import org.robolectric.shadows.ShadowContentResolver

/** Enough of Android's message store for repositories to run against: SMS, MMS with text parts, and threads. */
class FakeTelephony : ContentProvider() {
    private val db =
        SQLiteDatabase.create(null).apply {
            execSQL(
                "CREATE TABLE sms (_id INTEGER PRIMARY KEY, thread_id INTEGER, address TEXT, body TEXT, date INTEGER, " +
                    "date_sent INTEGER DEFAULT 0, type INTEGER, status INTEGER DEFAULT -1, read INTEGER DEFAULT 1, " +
                    "seen INTEGER DEFAULT 1, sub_id INTEGER DEFAULT 1)",
            )
            execSQL(
                "CREATE TABLE mms (_id INTEGER PRIMARY KEY, thread_id INTEGER, date INTEGER, msg_box INTEGER, " +
                    "m_type INTEGER DEFAULT 132, read INTEGER DEFAULT 1, seen INTEGER DEFAULT 1, sub_id INTEGER DEFAULT 1)",
            )
            execSQL("CREATE TABLE part (_id INTEGER PRIMARY KEY, mid INTEGER, seq INTEGER DEFAULT 0, ct TEXT, text TEXT)")
            execSQL("CREATE TABLE canonical (_id INTEGER PRIMARY KEY, address TEXT)")
        }

    /** The tables read so far, for tests that count work. */
    val reads = mutableListOf<String>()

    /** The order each read asked for, with its limit. */
    val orders = mutableListOf<String>()

    /** Set for a phone whose store takes no LIMIT. */
    var refusesLimit = false

    /** How many deletes were asked for, whatever each took. */
    var deletes = 0
        private set

    override fun onCreate() = true

    override fun getType(uri: Uri): String? = null

    private fun table(uri: Uri): String =
        when {
            uri.authority == "sms" -> "sms"
            uri.path.orEmpty().contains("part") -> "part"
            uri.authority == "mms" -> "mms"
            uri.path.orEmpty().contains("canonical") -> "canonical"
            else -> THREADS
        }

    /** A row's own address, "content://sms/12", or a chat's: "content://sms/conversations/3". */
    private fun where(
        uri: Uri,
        selection: String?,
    ): String? {
        val id = uri.lastPathSegment?.toLongOrNull() ?: return selection
        val column = if (table(uri) == THREADS || "conversations" in uri.pathSegments) "thread_id" else "_id"
        return listOfNotNull("$column = $id", selection?.let { "($it)" }).joinToString(" AND ")
    }

    override fun query(
        uri: Uri,
        projection: Array<String>?,
        selection: String?,
        selectionArgs: Array<String>?,
        sortOrder: String?,
    ): Cursor {
        // Telephony.Threads.getOrCreateThreadId asks for a conversation by its recipient.
        uri.getQueryParameter("recipient")?.let { return MatrixCursor(arrayOf("_id")).apply { addRow(arrayOf(thread(it))) } }
        val table = table(uri)
        reads += if (table == THREADS) "threads" else table
        orders += sortOrder.orEmpty()
        require(!refusesLimit || "LIMIT" !in sortOrder.orEmpty()) { "Invalid token LIMIT" }
        return db.query(table, projection, where(uri, selection), selectionArgs, null, null, sortOrder)
    }

    override fun insert(
        uri: Uri,
        values: ContentValues?,
    ): Uri = ContentUris.withAppendedId(Uri.parse("content://${uri.authority}"), db.insertOrThrow(table(uri), null, values))

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<String>?,
    ) = db.update(table(uri), values, where(uri, selection), selectionArgs)

    override fun delete(
        uri: Uri,
        selection: String?,
        selectionArgs: Array<String>?,
    ): Int {
        deletes++
        return if (table(uri) == THREADS) {
            listOf("sms", "mms").sumOf { db.delete(it, where(uri, selection), selectionArgs) }
        } else {
            db.delete(table(uri), where(uri, selection), selectionArgs)
        }
    }

    /** Adds an SMS; each address is its own thread, whose id is the address's. */
    fun sms(
        address: String,
        body: String,
        date: Long,
        sent: Boolean = false,
        read: Boolean = true,
    ): Long =
        db.insertOrThrow(
            "sms",
            null,
            ContentValues().apply {
                put("thread_id", thread(address))
                put("address", address)
                put("body", body)
                put("date", date)
                put("type", if (sent) 2 else 1)
                put("read", if (read) 1 else 0)
            },
        )

    /** Adds a text kept as MMS, as ColorOS does. The MMS tables keep seconds. Returns Bubble's (negative) id. */
    fun mms(
        address: String,
        body: String,
        date: Long,
    ): Long {
        val id =
            db.insertOrThrow(
                "mms",
                null,
                ContentValues().apply {
                    put("thread_id", thread(address))
                    put("date", date / 1000)
                    put("msg_box", 1)
                },
            )
        db.execSQL("INSERT INTO part (mid, ct, text) VALUES (?, 'text/plain', ?)", arrayOf<Any>(id, body))
        return -id
    }

    fun thread(address: String): Long {
        db.rawQuery("SELECT _id FROM canonical WHERE address = ?", arrayOf(address)).use { if (it.moveToFirst()) return it.getLong(0) }
        return db.insertOrThrow("canonical", null, ContentValues().apply { put("address", address) })
    }

    companion object {
        private const val THREADS =
            "(SELECT c._id, c._id AS thread_id, c._id AS recipient_ids, " +
                "MAX(m.date) AS date, (SELECT body FROM sms WHERE thread_id = c._id ORDER BY date DESC LIMIT 1) AS snippet, " +
                "MIN(m.read) AS read, 0 AS error FROM canonical c JOIN " +
                "(SELECT thread_id, date, read FROM sms UNION ALL SELECT thread_id, date * 1000, read FROM mms) m " +
                "ON m.thread_id = c._id GROUP BY c._id)"

        /** Puts a fresh store behind Android's SMS, MMS and thread addresses. */
        fun install(): FakeTelephony {
            val store = FakeTelephony()
            for (authority in listOf("sms", "mms", "mms-sms")) {
                ShadowContentResolver.registerProviderInternal(authority, store)
            }
            return store
        }
    }
}

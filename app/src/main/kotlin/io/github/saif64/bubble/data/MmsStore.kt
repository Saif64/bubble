package io.github.saif64.bubble.data

import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.net.Uri
import android.provider.Telephony.Mms
import androidx.core.net.toUri
import io.github.saif64.bubble.sms.mms.MmsPart

/** MMS in Android's message store (ADR-002). Ids given out and taken here are the negated provider ids. */
class MmsStore(
    private val resolver: ContentResolver,
) {
    /** An MMS to write. [type] is the PDU type: send request, notification or retrieved message. */
    class Draft(
        val box: Int,
        val type: Int,
        val threadId: Long,
        val from: String?,
        val to: List<String>,
        val parts: List<MmsPart>,
        val subId: Int,
        val date: Long = System.currentTimeMillis(),
        val location: String? = null,
    )

    /**
     * The newest [limit] messages matching [selection], oldest first. Some phones (ColorOS) keep thousands of ordinary
     * texts here, so this reads everything in a fixed number of queries, never one per message.
     */
    fun load(
        selection: String,
        args: Array<String> = emptyArray(),
        limit: Int = Int.MAX_VALUE,
    ): List<Message> {
        val rows = mutableListOf<LongArray>()
        resolver
            .first(limit, Mms.CONTENT_URI, PROJECTION, "($selection) AND $REAL_MESSAGES", args, "date DESC, _id DESC")
            ?.use { c -> while (rows.size < limit && c.moveToNext()) rows += LongArray(PROJECTION.size) { c.getLong(it) } }
        rows.reverse()
        if (rows.isEmpty()) return emptyList()
        val parts = partsOf(rows.map { it[0] })
        val addresses = addressesOf(rows.map { it[1] })
        return rows.map { (id, thread, date, box, subId, type) ->
            val content = parts[id].orEmpty()
            Message(
                id = -id,
                threadId = thread,
                // The other person of the conversation; the per-message address table is one query each.
                address = addresses[thread].orEmpty(),
                body = content.mapNotNull { it.second }.joinToString("\n"),
                // The MMS tables keep seconds.
                date = date * 1000,
                dateSent = 0,
                outgoing = box.toInt() != Mms.MESSAGE_BOX_INBOX,
                status = statusOfBox(box.toInt()),
                subId = subId.toInt(),
                attachments = content.mapNotNull { it.first },
                downloadable = type.toInt() == NOTIFICATION,
            )
        }
    }

    /** Who each conversation is with, as last read. An id never changes hands, so only a new one is looked up. */
    @Volatile private var known: Map<Long, String> = emptyMap()

    private fun addressesOf(threads: List<Long>): Map<Long, String> {
        if (!known.keys.containsAll(threads)) known = threadAddresses(resolver)
        return known
    }

    fun count(): Int = resolver.countRows(Mms.CONTENT_URI, REAL_MESSAGES)

    /** Id, conversation and time of each message matching [selection], without reading any content. */
    fun heads(selection: String = "1"): List<Triple<Long, Long, Long>> {
        val result = mutableListOf<Triple<Long, Long, Long>>()
        resolver
            .query(Mms.CONTENT_URI, arrayOf(Mms._ID, Mms.THREAD_ID, Mms.DATE), "($selection) AND $REAL_MESSAGES", null, null)
            ?.use { c -> while (c.moveToNext()) result += Triple(-c.getLong(0), c.getLong(1), c.getLong(2) * 1000) }
        return result
    }

    /** The newest MMS text of each of [threads], for the inbox preview: Android keeps none for these. */
    fun latestTexts(threads: Set<Long>): Map<Long, String> {
        if (threads.isEmpty()) return emptyMap()
        val newest =
            heads("${Mms.THREAD_ID} IN (${threads.joinToString(",")})")
                .groupBy { it.second }
                .mapValues { (_, list) -> -list.maxBy { it.third }.first }
        val parts = partsOf(newest.values)
        return newest.mapValues { (_, id) -> parts[id].orEmpty().mapNotNull { it.second }.joinToString(" ") }
    }

    fun find(id: Long): Message? = load("${Mms._ID} = ?", arrayOf((-id).toString())).firstOrNull()

    /** Where an announced MMS waits to be downloaded. */
    fun location(id: Long): String? =
        resolver
            .query(uri(id), arrayOf(Mms.CONTENT_LOCATION), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }

    /** Writes the message, its parts and addresses. Null if the store refused it. */
    fun save(draft: Draft): Long? {
        val box = if (draft.box == Mms.MESSAGE_BOX_INBOX) Mms.Inbox.CONTENT_URI else Mms.Outbox.CONTENT_URI
        val values =
            ContentValues().apply {
                put(Mms.THREAD_ID, draft.threadId)
                put(Mms.DATE, draft.date / 1000)
                put(Mms.MESSAGE_BOX, draft.box)
                put(Mms.MESSAGE_TYPE, draft.type)
                put(Mms.CONTENT_TYPE, "application/vnd.wap.multipart.related")
                put(Mms.CONTENT_LOCATION, draft.location)
                put(Mms.SUBSCRIPTION_ID, draft.subId)
                put(Mms.READ, if (draft.box == Mms.MESSAGE_BOX_INBOX) 0 else 1)
                put(Mms.SEEN, if (draft.box == Mms.MESSAGE_BOX_INBOX) 0 else 1)
            }
        val id = resolver.insert(box, values)?.let(ContentUris::parseId) ?: return null
        draft.parts.forEachIndexed { i, part -> savePart(id, i, part) }
        draft.from?.let { saveAddress(id, it, FROM) }
        draft.to.forEach { saveAddress(id, it, TO) }
        return -id
    }

    fun setBox(
        id: Long,
        box: Int,
    ) {
        resolver.update(uri(id), ContentValues().apply { put(Mms.MESSAGE_BOX, box) }, null, null)
    }

    fun markRead(threadId: Long) {
        val values =
            ContentValues().apply {
                put(Mms.READ, 1)
                put(Mms.SEEN, 1)
            }
        resolver.update(Mms.CONTENT_URI, values, "${Mms.THREAD_ID} = ? AND ${Mms.READ} = 0", arrayOf(threadId.toString()))
    }

    fun delete(id: Long) {
        resolver.delete(uri(id), null, null)
    }

    /** The recipients of a stored message, for sending it again. */
    fun recipients(id: Long): List<String> = addresses(-id, TO)

    /** The stored parts as they'd be sent again. */
    fun partsToSend(message: Message): List<MmsPart> {
        val files =
            message.attachments.mapNotNull { a ->
                val data = resolver.openInputStream(a.uri.toUri())?.use { it.readBytes() }
                data?.let { MmsPart(a.type, it) }
            }
        return if (message.body.isEmpty()) files else files + MmsPart.text(message.body)
    }

    private fun uri(id: Long): Uri = ContentUris.withAppendedId(Mms.CONTENT_URI, -id)

    /** Each message's parts as attachments or pieces of text; the layout part (SMIL) is neither. */
    private fun partsOf(ids: Collection<Long>): Map<Long, List<Pair<Attachment?, String?>>> {
        val result = HashMap<Long, MutableList<Pair<Attachment?, String?>>>()
        resolver
            .query(
                Mms.Part.CONTENT_URI,
                arrayOf(Mms.Part.MSG_ID, Mms.Part._ID, Mms.Part.CONTENT_TYPE, Mms.Part.TEXT),
                "${Mms.Part.MSG_ID} IN (${ids.joinToString(",")})",
                null,
                Mms.Part.SEQ,
            )?.use { c ->
                while (c.moveToNext()) {
                    val type = c.getString(2).orEmpty()
                    val partUri = ContentUris.withAppendedId(Mms.Part.CONTENT_URI, c.getLong(1))
                    val content =
                        when {
                            type.equals("application/smil", ignoreCase = true) -> null
                            type.equals("text/plain", ignoreCase = true) -> null to c.getString(3)
                            else -> Attachment(partUri.toString(), type) to null
                        }
                    if (content != null) result.getOrPut(c.getLong(0), ::mutableListOf) += content
                }
            }
        return result
    }

    private fun savePart(
        providerId: Long,
        seq: Int,
        part: MmsPart,
    ) {
        val isText = part.contentType.equals("text/plain", ignoreCase = true)
        val values =
            ContentValues().apply {
                put(Mms.Part.SEQ, seq)
                put(Mms.Part.CONTENT_TYPE, part.contentType)
                put(Mms.Part.NAME, part.name)
                put(Mms.Part.CONTENT_ID, part.contentId ?: "<part_$seq>")
                put(Mms.Part.CONTENT_LOCATION, part.contentLocation ?: part.name ?: "part_$seq")
                if (isText) {
                    put(Mms.Part.TEXT, part.text())
                    put(Mms.Part.CHARSET, UTF_8)
                }
            }
        val uri = resolver.insert("content://mms/$providerId/part".toUri(), values) ?: return
        if (!isText) resolver.openOutputStream(uri)?.use { it.write(part.data) }
    }

    private fun saveAddress(
        providerId: Long,
        address: String,
        type: Int,
    ) {
        val values =
            ContentValues().apply {
                put(Mms.Addr.ADDRESS, address)
                put(Mms.Addr.TYPE, type)
                put(Mms.Addr.CHARSET, UTF_8)
            }
        resolver.insert("content://mms/$providerId/addr".toUri(), values)
    }

    private fun addresses(
        providerId: Long,
        type: Int,
    ): List<String> {
        val result = mutableListOf<String>()
        resolver
            .query("content://mms/$providerId/addr".toUri(), arrayOf(Mms.Addr.ADDRESS), "${Mms.Addr.TYPE} = $type", null, null)
            ?.use { c -> while (c.moveToNext()) result += c.getString(0).orEmpty() }
        return result
    }

    companion object {
        const val SEND = 128
        const val NOTIFICATION = 130
        const val RETRIEVED = 132
        private const val REAL_MESSAGES = "m_type IN ($SEND,$NOTIFICATION,$RETRIEVED)"

        // PduHeaders.FROM and TO, the provider's address types.
        private const val FROM = 137
        private const val TO = 151
        private const val UTF_8 = 106
        private val PROJECTION =
            arrayOf(Mms._ID, Mms.THREAD_ID, Mms.DATE, Mms.MESSAGE_BOX, Mms.SUBSCRIPTION_ID, Mms.MESSAGE_TYPE)

        private operator fun LongArray.component6() = this[5]

        fun statusOfBox(box: Int) =
            when (box) {
                Mms.MESSAGE_BOX_INBOX -> MessageStatus.Received
                Mms.MESSAGE_BOX_SENT -> MessageStatus.Sent
                Mms.MESSAGE_BOX_FAILED -> MessageStatus.Failed
                else -> MessageStatus.Pending
            }
    }
}

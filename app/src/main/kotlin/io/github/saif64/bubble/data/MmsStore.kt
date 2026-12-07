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

    fun load(
        selection: String,
        args: Array<String> = emptyArray(),
    ): List<Message> {
        val result = mutableListOf<Message>()
        resolver
            .query(
                Mms.CONTENT_URI,
                PROJECTION,
                "($selection) AND ${Mms.MESSAGE_TYPE} IN ($SEND,$NOTIFICATION,$RETRIEVED)",
                args,
                "date ASC",
            )?.use { c ->
                while (c.moveToNext()) {
                    val id = c.getLong(0)
                    val box = c.getInt(3)
                    val parts = parts(id)
                    result +=
                        Message(
                            id = -id,
                            threadId = c.getLong(1),
                            address = address(id, if (box == Mms.MESSAGE_BOX_INBOX) FROM else TO),
                            body = parts.mapNotNull { it.second }.joinToString("\n"),
                            // The MMS tables keep seconds.
                            date = c.getLong(2) * 1000,
                            dateSent = 0,
                            outgoing = box != Mms.MESSAGE_BOX_INBOX,
                            status = statusOfBox(box),
                            subId = c.getInt(4),
                            attachments = parts.mapNotNull { it.first },
                            downloadable = c.getInt(5) == NOTIFICATION,
                        )
                }
            }
        return result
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

    /** Each part as an attachment or a piece of text; the layout part (SMIL) is neither. */
    private fun parts(providerId: Long): List<Pair<Attachment?, String?>> {
        val result = mutableListOf<Pair<Attachment?, String?>>()
        resolver
            .query(
                Mms.Part.CONTENT_URI,
                arrayOf(Mms.Part._ID, Mms.Part.CONTENT_TYPE, Mms.Part.TEXT),
                "${Mms.Part.MSG_ID} = ?",
                arrayOf(providerId.toString()),
                Mms.Part.SEQ,
            )?.use { c ->
                while (c.moveToNext()) {
                    val type = c.getString(1).orEmpty()
                    val partUri = ContentUris.withAppendedId(Mms.Part.CONTENT_URI, c.getLong(0))
                    when {
                        type.equals("application/smil", ignoreCase = true) -> Unit
                        type.equals("text/plain", ignoreCase = true) -> result += null to c.getString(2)
                        else -> result += Attachment(partUri.toString(), type) to null
                    }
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

    private fun address(
        providerId: Long,
        type: Int,
    ) = addresses(providerId, type).firstOrNull().orEmpty()

    companion object {
        const val SEND = 128
        const val NOTIFICATION = 130
        const val RETRIEVED = 132

        // PduHeaders.FROM and TO, the provider's address types.
        private const val FROM = 137
        private const val TO = 151
        private const val UTF_8 = 106
        private val PROJECTION =
            arrayOf(Mms._ID, Mms.THREAD_ID, Mms.DATE, Mms.MESSAGE_BOX, Mms.SUBSCRIPTION_ID, Mms.MESSAGE_TYPE)

        fun statusOfBox(box: Int) =
            when (box) {
                Mms.MESSAGE_BOX_INBOX -> MessageStatus.Received
                Mms.MESSAGE_BOX_SENT -> MessageStatus.Sent
                Mms.MESSAGE_BOX_FAILED -> MessageStatus.Failed
                else -> MessageStatus.Pending
            }
    }
}

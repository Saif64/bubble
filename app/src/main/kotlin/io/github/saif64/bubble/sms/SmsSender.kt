package io.github.saif64.bubble.sms

import android.app.PendingIntent
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Telephony
import android.provider.Telephony.Sms
import android.telephony.SmsManager
import android.telephony.SubscriptionManager

/**
 * Sends SMS the way a default SMS app must: write the outbox row first, then hand the parts to the radio.
 * [SentStatusReceiver] moves the row to sent, delivered or failed.
 */
class SmsSender(
    private val context: Context,
) {
    private val resolver = context.contentResolver

    /** Returns the new message's URI, or null if it couldn't even be stored. [deliveryReports] is the user's setting. */
    fun send(
        address: String,
        body: String,
        subId: Int,
        deliveryReports: Boolean,
    ): Uri? {
        val values =
            ContentValues().apply {
                put(Sms.ADDRESS, address)
                put(Sms.BODY, body)
                put(Sms.DATE, System.currentTimeMillis())
                put(Sms.READ, 1)
                put(Sms.SEEN, 1)
                put(Sms.TYPE, Sms.MESSAGE_TYPE_OUTBOX)
                put(Sms.STATUS, if (deliveryReports) Sms.STATUS_PENDING else Sms.STATUS_NONE)
                put(Sms.SUBSCRIPTION_ID, subId)
            }
        // Inside runCatching: finding the thread can throw, and a scheduled text must be marked not sent, not crash.
        val uri =
            runCatching {
                values.put(Sms.THREAD_ID, threadId(address))
                resolver.insert(Sms.Outbox.CONTENT_URI, values)
            }.getOrNull() ?: return null
        transmit(uri, address, body, subId, deliveryReports)
        return uri
    }

    /** The conversation a text to [address] belongs to, creating it if needed. */
    fun threadId(address: String) = Telephony.Threads.getOrCreateThreadId(context, address)

    /** Re-sends a failed message from its stored row. */
    fun retry(
        messageId: Long,
        deliveryReports: Boolean,
    ) {
        val uri = ContentUris.withAppendedId(Sms.CONTENT_URI, messageId)
        val row =
            resolver.query(uri, arrayOf(Sms.ADDRESS, Sms.BODY, Sms.SUBSCRIPTION_ID), null, null, null)?.use { c ->
                if (c.moveToFirst()) Triple(c.getString(0).orEmpty(), c.getString(1).orEmpty(), c.getInt(2)) else null
            } ?: return
        setType(uri, Sms.MESSAGE_TYPE_OUTBOX)
        transmit(uri, row.first, row.second, row.third, deliveryReports)
    }

    private fun transmit(
        uri: Uri,
        address: String,
        body: String,
        subId: Int,
        deliveryReports: Boolean,
    ) {
        val manager =
            context.getSystemService(SmsManager::class.java).let {
                if (SubscriptionManager.isValidSubscriptionId(subId)) it.createForSubscriptionId(subId) else it
            }
        val parts = manager.divideMessage(body)
        val id = ContentUris.parseId(uri)
        val sent = ArrayList(parts.indices.map { statusIntent(SentStatusReceiver.ACTION_SENT, uri, id, it, parts.size) })
        val delivered =
            if (deliveryReports) {
                ArrayList(
                    parts.indices.map { statusIntent(SentStatusReceiver.ACTION_DELIVERED, uri, id, it, parts.size) },
                )
            } else {
                null
            }
        runCatching { manager.sendMultipartTextMessage(address, null, parts, sent, delivered) }
            .onFailure { setType(uri, Sms.MESSAGE_TYPE_FAILED) }
    }

    private fun statusIntent(
        action: String,
        uri: Uri,
        id: Long,
        part: Int,
        parts: Int,
    ): PendingIntent {
        val intent =
            Intent(context, SentStatusReceiver::class.java)
                .setAction(action)
                .setData(uri)
                .putExtra(SentStatusReceiver.EXTRA_PART, part)
                .putExtra(SentStatusReceiver.EXTRA_PARTS, parts)
        // Unique per message, part and action so the system never merges two pending intents.
        val request = (id * 64 + part * 2 + if (action == SentStatusReceiver.ACTION_SENT) 0 else 1).toInt()
        return PendingIntent.getBroadcast(context, request, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun setType(
        uri: Uri,
        type: Int,
    ) {
        try {
            resolver.update(uri, ContentValues().apply { put(Sms.TYPE, type) }, null, null)
        } catch (e: RuntimeException) {
            // The row was deleted meanwhile; nothing to update.
        }
    }
}

package io.github.saif64.bubble.sms

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.provider.Telephony.Sms
import android.telephony.SmsMessage
import io.github.saif64.bubble.BubbleApp
import kotlinx.coroutines.launch

/** Updates a sent message's row when the radio reports sent, failed or delivered. Not exported. */
class SentStatusReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        val uri = intent.data ?: return
        val part = intent.getIntExtra(EXTRA_PART, 0)
        val last = part == intent.getIntExtra(EXTRA_PARTS, 1) - 1
        val values = ContentValues()
        when (intent.action) {
            ACTION_SENT -> {
                when {
                    resultCode != Activity.RESULT_OK -> values.put(Sms.TYPE, Sms.MESSAGE_TYPE_FAILED)
                    last -> values.put(Sms.TYPE, Sms.MESSAGE_TYPE_SENT)
                    else -> return
                }
            }

            ACTION_DELIVERED -> {
                if (!last) return
                val pdu = intent.getByteArrayExtra("pdu") ?: return
                val status = SmsMessage.createFromPdu(pdu, intent.getStringExtra("format"))?.status ?: return
                val delivery = deliveryStatus(status)
                values.put(Sms.STATUS, delivery)
                // Outgoing rows don't use date_sent, so it records when delivery was confirmed (the info card shows it).
                if (delivery == Sms.STATUS_COMPLETE) values.put(Sms.DATE_SENT, System.currentTimeMillis())
            }

            else -> {
                return
            }
        }
        // One part that failed means the text didn't arrive whole, whatever the parts after it say.
        val unlessFailed = if (values.getAsInteger(Sms.TYPE) == Sms.MESSAGE_TYPE_SENT) "${Sms.TYPE} != ${Sms.MESSAGE_TYPE_FAILED}" else null
        try {
            context.contentResolver.update(uri, values, unlessFailed, null)
        } catch (e: RuntimeException) {
            // The row was deleted before the radio reported back; nothing to update.
            return
        }
        if (values.getAsInteger(Sms.TYPE) == Sms.MESSAGE_TYPE_FAILED) {
            val graph = (context.applicationContext as BubbleApp).graph
            // Whether it is hidden is in Room, which must stay off the main thread.
            val pending = goAsync()
            graph.scope.launch {
                try {
                    graph.messages.find(ContentUris.parseId(uri))?.let { graph.notifier.onSendFailed(it) }
                } finally {
                    pending.finish()
                }
            }
        }
    }

    companion object {
        const val ACTION_SENT = "io.github.saif64.bubble.SMS_SENT"
        const val ACTION_DELIVERED = "io.github.saif64.bubble.SMS_DELIVERED"
        const val EXTRA_PART = "part"
        const val EXTRA_PARTS = "parts"

        /** TP-Status from the delivery report: 0x00–0x1F delivered, 0x20–0x3F still trying, 0x40+ failed. */
        fun deliveryStatus(tpStatus: Int): Int =
            when {
                tpStatus < 0x20 -> Sms.STATUS_COMPLETE
                tpStatus < 0x40 -> Sms.STATUS_PENDING
                else -> Sms.STATUS_FAILED
            }
    }
}

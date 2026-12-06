package io.github.saif64.bubble.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import android.telephony.SubscriptionManager
import io.github.saif64.bubble.BubbleApp

/** Receives every SMS while Bubble is the default SMS app. Guarded by BROADCAST_SMS in the manifest. */
class SmsDeliverReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        if (intent.action != Telephony.Sms.Intents.SMS_DELIVER_ACTION) return
        val parts = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
        val subId = intent.getIntExtra(SubscriptionManager.EXTRA_SUBSCRIPTION_INDEX, SubscriptionManager.INVALID_SUBSCRIPTION_ID)
        val now = System.currentTimeMillis()
        // A multipart SMS arrives as several PDUs from the same sender; join them in order.
        parts
            .filterNotNull()
            .groupBy { it.displayOriginatingAddress.orEmpty() }
            .forEach { (address, pdus) ->
                val sms =
                    IncomingSms(
                        address = address,
                        body = pdus.joinToString("") { it.displayMessageBody.orEmpty() },
                        sentAt = pdus.first().timestampMillis,
                        receivedAt = now,
                        subId = subId,
                    )
                val uri = SmsInbox.insertIncoming(context.contentResolver, sms)
                (context.applicationContext as BubbleApp).graph.onSmsReceived(sms, saved = uri != null)
            }
    }
}

package io.github.saif64.bubble.sms

import android.content.BroadcastReceiver
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import android.telephony.SubscriptionManager
import io.github.saif64.bubble.BubbleApp
import kotlinx.coroutines.launch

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
        // A multipart SMS arrives as several PDUs from the same sender; join them in order. Each is saved first.
        val received =
            parts
                .filterNotNull()
                .groupBy { it.displayOriginatingAddress.orEmpty() }
                .map { (address, pdus) ->
                    val sms =
                        IncomingSms(
                            address = address,
                            body = pdus.joinToString("") { it.displayMessageBody.orEmpty() },
                            sentAt = pdus.first().timestampMillis,
                            receivedAt = now,
                            subId = subId,
                        )
                    sms to SmsInbox.insertIncoming(context.contentResolver, sms)?.let(ContentUris::parseId)
                }
        // Block rules, mute and the notification read Room, which must stay off the main thread.
        val graph = (context.applicationContext as BubbleApp).graph
        val pending = goAsync()
        graph.scope.launch {
            try {
                received.forEach { (sms, id) -> graph.onSmsReceived(sms, saved = id != null, id = id) }
            } finally {
                pending.finish()
            }
        }
    }
}

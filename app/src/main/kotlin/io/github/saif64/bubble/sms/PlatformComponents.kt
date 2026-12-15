package io.github.saif64.bubble.sms

import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.IBinder
import android.provider.Telephony
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import io.github.saif64.bubble.BubbleApp
import kotlinx.coroutines.launch

/**
 * Android only lets an app become the default SMS app if it declares these components (see the manifest).
 * This one is told about each incoming MMS, which [io.github.saif64.bubble.sms.mms.MmsService] then downloads.
 */
class MmsWapPushReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        if (intent.action != Telephony.Sms.Intents.WAP_PUSH_DELIVER_ACTION) return
        val pdu = intent.getByteArrayExtra("data") ?: return
        val subId = intent.getIntExtra(SubscriptionManager.EXTRA_SUBSCRIPTION_INDEX, SubscriptionManager.INVALID_SUBSCRIPTION_ID)
        val graph = (context.applicationContext as BubbleApp).graph
        val pending = goAsync()
        graph.scope.launch {
            try {
                graph.mms.onPush(pdu, subId)
            } finally {
                pending.finish()
            }
        }
    }
}

/** "Reply with a message" from the incoming-call screen: sends the text without opening Bubble. */
class HeadlessSmsSendService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        val text = intent?.getStringExtra(Intent.EXTRA_TEXT)
        val recipients =
            intent
                ?.data
                ?.schemeSpecificPart
                ?.split(',', ';')
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                .orEmpty()
        if (intent?.action == TelephonyManager.ACTION_RESPOND_VIA_MESSAGE && !text.isNullOrBlank()) {
            val graph = (application as BubbleApp).graph
            graph.scope.launch {
                try {
                    val options = graph.options()
                    val subId = options.sendFrom.takeIf { it >= 0 } ?: graph.sims.defaultSubId()
                    recipients.forEach { graph.sender.send(it, text, subId, options.deliveryReports) }
                } finally {
                    stopSelf(startId)
                }
            }
        } else {
            stopSelf(startId)
        }
        return START_NOT_STICKY
    }
}

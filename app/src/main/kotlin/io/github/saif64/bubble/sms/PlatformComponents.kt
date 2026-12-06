package io.github.saif64.bubble.sms

import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.IBinder
import android.provider.Telephony
import android.telephony.TelephonyManager
import io.github.saif64.bubble.BubbleApp

/**
 * Android only lets an app become the default SMS app if it declares these components (see the manifest).
 * MMS download arrives in slice 12.
 */
class MmsWapPushReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        if (intent.action != Telephony.Sms.Intents.WAP_PUSH_DELIVER_ACTION) return
        // shortcut: MMS is ignored until slice 12 adds download and storage.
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
            recipients.forEach { graph.sender.send(it, text, graph.sims.defaultSubId()) }
        }
        stopSelf(startId)
        return START_NOT_STICKY
    }
}

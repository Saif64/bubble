package io.github.saif64.bubble.sms

import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.IBinder
import android.provider.Telephony

/**
 * Android only lets an app become the default SMS app if it declares these components (see the manifest).
 * MMS download arrives in slice 12 and quick replies from the call screen in slice 2.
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

class HeadlessSmsSendService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        // shortcut: replies from the call screen are sent once slice 2 adds SmsSender.
        stopSelf(startId)
        return START_NOT_STICKY
    }
}

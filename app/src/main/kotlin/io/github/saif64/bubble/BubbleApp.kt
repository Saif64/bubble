package io.github.saif64.bubble

import android.app.Application
import android.provider.Telephony
import io.github.saif64.bubble.data.ContactLookup
import io.github.saif64.bubble.data.ConversationRepository
import io.github.saif64.bubble.data.MessageRepository
import io.github.saif64.bubble.notify.Notifier
import io.github.saif64.bubble.smart.SmartCategory
import io.github.saif64.bubble.smart.SmartClassifier
import io.github.saif64.bubble.smart.SmartResult
import io.github.saif64.bubble.sms.IncomingSms
import io.github.saif64.bubble.sms.Sims
import io.github.saif64.bubble.sms.SmsSender
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class BubbleApp : Application() {
    val graph: AppGraph by lazy { AppGraph(this) }

    override fun onCreate() {
        super.onCreate()
        graph.notifier.createChannels()
    }
}

/** Hand-wired dependencies (ADR-001). Created once per process. */
class AppGraph(
    app: Application,
) {
    val io = Dispatchers.IO
    val contacts = ContactLookup(app)
    val conversations = ConversationRepository(app.contentResolver, contacts, io)
    val messages = MessageRepository(app.contentResolver, io)
    val sender = SmsSender(app)
    val sims = Sims(app)
    val notifier = Notifier(app, contacts, messages)

    /** Lives as long as the process; receivers use it with goAsync() for work that mustn't block. */
    val scope = CoroutineScope(SupervisorJob() + io)

    private val context: Application = app

    /**
     * Called by the receiver after the SMS is saved (or failed to save). Classifies it, then notifies. A classifier
     * failure files it under People rather than ever stopping the notification (spec §8).
     */
    fun onSmsReceived(
        sms: IncomingSms,
        saved: Boolean,
    ) {
        val threadId = runCatching { Telephony.Threads.getOrCreateThreadId(context, sms.address) }.getOrDefault(-1L)
        val smart =
            runCatching {
                SmartClassifier.classify(sms.address, sms.body, contacts.find(sms.address).name != null, messages.hasOutgoing(threadId))
            }.getOrDefault(SmartResult(SmartCategory.People))
        notifier.onReceived(sms, threadId, saved, smart)
    }
}

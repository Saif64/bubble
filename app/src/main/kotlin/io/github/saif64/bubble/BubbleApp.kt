package io.github.saif64.bubble

import android.app.Application
import io.github.saif64.bubble.data.ContactLookup
import io.github.saif64.bubble.data.ConversationRepository
import io.github.saif64.bubble.data.MessageRepository
import io.github.saif64.bubble.sms.IncomingSms
import io.github.saif64.bubble.sms.Sims
import io.github.saif64.bubble.sms.SmsSender
import kotlinx.coroutines.Dispatchers

class BubbleApp : Application() {
    val graph: AppGraph by lazy { AppGraph(this) }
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

    /** Called by the receiver after the SMS is saved (or failed to save). Slice 3 posts the notification here. */
    fun onSmsReceived(
        sms: IncomingSms,
        saved: Boolean,
    ) = Unit
}

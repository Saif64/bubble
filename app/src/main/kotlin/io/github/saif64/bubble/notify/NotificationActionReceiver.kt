package io.github.saif64.bubble.notify

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.RemoteInput
import io.github.saif64.bubble.BubbleApp
import io.github.saif64.bubble.R
import io.github.saif64.bubble.chat.simFor
import kotlinx.coroutines.launch

/** Copy code, Reply and Mark read from a notification, and Mark read on Money today. Not exported: only Bubble's own pending intents reach it. */
class NotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        val graph = (context.applicationContext as BubbleApp).graph
        if (intent.action == ACTION_MARK_MONEY_READ) {
            // Money today stands for every chat with a bank text today (ADR-016).
            val pending = goAsync()
            graph.scope.launch {
                try {
                    graph.smart.moneyThreadsToday().forEach { graph.messages.markRead(it) }
                    graph.notifier.cancelMoneyToday()
                } finally {
                    pending.finish()
                }
            }
            return
        }
        val threadId = intent.getLongExtra(EXTRA_THREAD_ID, -1)
        if (threadId < 0) return
        when (intent.action) {
            ACTION_COPY -> {
                intent.getStringExtra(EXTRA_CODE)?.let {
                    copyText(context, context.getString(R.string.notify_code_label), it, sensitive = true)
                }
            }

            ACTION_REPLY, ACTION_MARK_READ -> {
                // Handled below with the other actions.
            }

            else -> {
                return
            }
        }
        val reply =
            RemoteInput
                .getResultsFromIntent(intent)
                ?.getCharSequence(KEY_REPLY)
                ?.toString()
                ?.trim()
        val address = intent.getStringExtra(EXTRA_ADDRESS)
        // goAsync keeps the receiver alive until the provider work on the app's own scope is done.
        val pending = goAsync()
        graph.scope.launch {
            try {
                if (intent.action == ACTION_REPLY && !reply.isNullOrEmpty() && address != null) {
                    val options = graph.options()
                    val default = graph.sims.defaultSubId()
                    val chosen = options.sendFrom.takeIf { it >= 0 }
                    // The last SIM used in the chat, as the chat itself picks it.
                    val sim = simFor(graph.sims.active(), graph.messages.load(listOf(threadId), RECENT), chosen, default)
                    if (graph.sender.send(address, reply, sim?.subId ?: default, options.deliveryReports) == null) {
                        // Nothing was stored, so the typed words must come back rather than vanish with the notification.
                        graph.notifier.onReplyNotSaved(threadId, address, reply)
                    }
                }
                graph.messages.markRead(threadId)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_COPY = "io.github.saif64.bubble.COPY_CODE"
        const val ACTION_REPLY = "io.github.saif64.bubble.REPLY"
        const val ACTION_MARK_READ = "io.github.saif64.bubble.MARK_READ"
        const val ACTION_MARK_MONEY_READ = "io.github.saif64.bubble.MARK_MONEY_READ"
        const val EXTRA_THREAD_ID = "thread_id"
        const val EXTRA_CODE = "code"
        const val EXTRA_ADDRESS = "address"
        const val KEY_REPLY = "reply"
        private const val RECENT = 50
    }
}

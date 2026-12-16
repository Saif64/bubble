package io.github.saif64.bubble.notify

import io.github.saif64.bubble.AppGraph
import io.github.saif64.bubble.chat.simFor
import io.github.saif64.bubble.sms.Sim

/**
 * The SIM a reply from outside the chat goes from (a notification, the text island): the one chosen in Settings,
 * else the last one used in the chat, as the chat itself picks it. Null with one SIM. Reads the store: call it off
 * the main thread.
 */
suspend fun AppGraph.replySim(threadId: Long): Sim? {
    val chosen = options().sendFrom.takeIf { it >= 0 }
    return simFor(sims.active(), messages.load(listOf(threadId), RECENT_FOR_SIM), chosen, sims.defaultSubId())
}

/** Sends [reply] to [address] from [replySim]. False when it couldn't be stored, so the words must come back. */
suspend fun AppGraph.sendReply(
    threadId: Long,
    address: String,
    reply: String,
): Boolean {
    val options = options()
    val subId = replySim(threadId)?.subId ?: sims.defaultSubId()
    return sender.send(address, reply, subId, options.deliveryReports) != null
}

/** How many of the chat's latest messages show which SIM it last used. */
private const val RECENT_FOR_SIM = 50

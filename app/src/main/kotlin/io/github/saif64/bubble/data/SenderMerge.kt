package io.github.saif64.bubble.data

/**
 * Joins chats from one sender whose name Android stored in several spellings ("CITY_AMEX", "CITYAMEX.", "City Amex"),
 * since Android keeps a thread per exact spelling (ADR-008). Only single senders with letters in their name: numbers
 * and groups stay as they are. [conversations] come newest first; a merged chat keeps the newest one's name, text and
 * date, and the oldest thread id, so pins and colours stay put when a new spelling arrives.
 */
fun mergeSenderSpellings(conversations: List<Conversation>): List<Conversation> =
    conversations
        .groupBy(::mergeKey)
        .values
        .map { same ->
            val newest = same.first()
            if (same.size == 1) {
                newest
            } else {
                newest.copy(
                    threadId = same.minOf { it.threadId },
                    unread = same.any { it.unread },
                    unreadCount = same.sumOf { it.unreadCount },
                    threadIds = same.map { it.threadId },
                    aliases = same.drop(1).flatMap { it.addresses },
                )
            }
        }

/** A sender name with case, spaces and punctuation ignored: "City Amex." → "CITYAMEX". */
fun senderKey(name: String): String = name.uppercase().filter(Char::isLetterOrDigit)

/** What chats are merged by: the [senderKey] of a single sender with letters, or the thread itself otherwise. */
private fun mergeKey(c: Conversation): String {
    val name = c.addresses.singleOrNull()?.takeIf { a -> a.any(Char::isLetter) } ?: return "#${c.threadId}"
    return senderKey(name)
}

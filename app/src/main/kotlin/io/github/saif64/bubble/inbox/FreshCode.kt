package io.github.saif64.bubble.inbox

import io.github.saif64.bubble.data.SmartMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A code gets its ticket on the inbox only this long after it arrives. */
const val FRESH_CODE_MS = 5 * 60 * 1000L

/** How long a deleted code can still be brought back. */
const val UNDO_MS = 5_000L

/** The code on the inbox ticket. */
data class CodeTicketState(
    val id: Long,
    val threadId: Long,
    val sender: String,
    val code: String,
    /** How long it stays on the inbox. */
    val remainingMs: Long,
    val copied: Boolean,
)

/**
 * The newest code that arrived under five minutes before [now], leaving out [hidden] (a delete waiting for its
 * Undo). MMS (negative ids) never get a ticket. A clock set back reads as just arrived.
 */
fun freshCode(
    codes: List<SmartMessage>,
    now: Long,
    hidden: Long? = null,
): SmartMessage? =
    codes
        .filter { it.message.id > 0 && it.message.id != hidden && it.meta.code != null && now - it.message.date < FRESH_CODE_MS }
        .maxByOrNull { it.message.date }

/**
 * A delete that waits [windowMs] for an Undo. Cancelling [scope] before the wait ends deletes nothing, so a killed
 * app never loses a text the user could still have brought back.
 */
class PendingDelete(
    private val scope: CoroutineScope,
    private val windowMs: Long = UNDO_MS,
    private val delete: suspend (Long) -> Unit,
) {
    private val waiting = MutableStateFlow<Long?>(null)

    /** The id waiting to be deleted. */
    val id: StateFlow<Long?> = waiting
    private var job: Job? = null

    fun start(id: Long) {
        val earlier = waiting.value
        job?.cancel()
        // Only one can wait: an earlier one goes now.
        if (earlier != null && earlier != id) scope.launch { delete(earlier) }
        waiting.value = id
        job =
            scope.launch {
                delay(windowMs)
                withContext(NonCancellable) { delete(id) }
                waiting.value = null
            }
    }

    fun undo() {
        job?.cancel()
        waiting.value = null
    }
}

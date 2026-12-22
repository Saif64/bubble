package io.github.saif64.bubble.inbox

import io.github.saif64.bubble.data.SmartMessage
import io.github.saif64.bubble.smart.CodePurpose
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

/** How long deleted texts can still be brought back. */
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
    /** What it is for, when its text says. */
    val purpose: CodePurpose? = null,
)

/**
 * The newest code that arrived under five minutes before [now], leaving out [hidden] (a delete waiting for its
 * Undo). MMS (negative ids) never get a ticket. A clock set back reads as just arrived.
 */
fun freshCode(
    codes: List<SmartMessage>,
    now: Long,
    hidden: List<Long> = emptyList(),
): SmartMessage? =
    codes
        .filter { it.message.id > 0 && it.message.id !in hidden && it.meta.code != null && now - it.message.date < FRESH_CODE_MS }
        .maxByOrNull { it.message.date }

/** Texts waiting to be deleted: the ticket's code, or everything a clean up takes. */
data class Waiting(
    val ids: List<Long>,
    val cleanUp: Boolean = false,
    /** The time for Undo is over and they are being deleted: hundreds of texts take a moment. */
    val going: Boolean = false,
)

/**
 * A delete that waits [windowMs] for an Undo. Cancelling [scope] before the wait ends deletes nothing, so a killed
 * app never loses a text the user could still have brought back.
 */
class PendingDelete(
    private val scope: CoroutineScope,
    private val windowMs: Long = UNDO_MS,
    private val delete: suspend (Waiting) -> Unit,
) {
    private val current = MutableStateFlow<Waiting?>(null)

    /** What waits to be deleted. */
    val waiting: StateFlow<Waiting?> = current
    private var job: Job? = null

    fun start(next: Waiting) {
        val earlier = current.value
        job?.cancel()
        // Only one can wait: an earlier one goes now.
        if (earlier != null && earlier != next && !earlier.going) scope.launch { delete(earlier) }
        current.value = next
        job =
            scope.launch {
                delay(windowMs)
                val going = next.copy(going = true)
                current.value = going
                withContext(NonCancellable) { delete(next) }
                // Another may have started meanwhile, and waits now.
                current.compareAndSet(going, null)
            }
    }

    fun undo() {
        if (current.value?.going == true) return
        job?.cancel()
        current.value = null
    }
}

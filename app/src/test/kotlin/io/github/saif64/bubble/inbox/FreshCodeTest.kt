package io.github.saif64.bubble.inbox

import io.github.saif64.bubble.data.Message
import io.github.saif64.bubble.data.MessageMeta
import io.github.saif64.bubble.data.MessageStatus
import io.github.saif64.bubble.data.SmartMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

private const val NOW = 1_000_000_000L

class FreshCodeTest {
    private fun code(
        id: Long,
        age: Long,
        code: String? = "482913",
    ) = SmartMessage(
        MessageMeta("sms", id, "Codes", code),
        Message(id, threadId = 1, address = "16216", "code", NOW - age, 0, false, MessageStatus.Received, 1),
    )

    @Test
    fun aCodeShowsUntilFiveMinutesAfterItArrived() {
        assertEquals(1L, freshCode(listOf(code(1, FRESH_CODE_MS - 1)), NOW)?.message?.id)
        assertNull(freshCode(listOf(code(1, FRESH_CODE_MS)), NOW))
        assertNull(freshCode(listOf(code(1, FRESH_CODE_MS + 1)), NOW))
    }

    @Test
    fun theNewestFreshCodeWins() {
        val codes = listOf(code(1, 120_000), code(2, 30_000), code(3, 200_000))
        assertEquals(2L, freshCode(codes, NOW)?.message?.id)
    }

    @Test
    fun aCodeWaitingToBeDeletedIsHidden() {
        assertNull(freshCode(listOf(code(1, 1_000)), NOW, hidden = listOf(1)))
    }

    @Test
    fun mmsAndTextsWithoutACodeGetNoTicket() {
        assertNull(freshCode(listOf(code(-1, 1_000), code(2, 1_000, code = null)), NOW))
    }

    @Test
    fun aClockSetBackReadsAsJustArrived() {
        assertEquals(1L, freshCode(listOf(code(1, -60_000)), NOW)?.message?.id)
    }

    private fun pending(
        scope: CoroutineScope,
        deleted: MutableList<Long>,
    ) = PendingDelete(scope, windowMs = 20) { deleted += it.ids }

    @Test
    fun theDeleteHappensOnlyAfterTheUndoWindow() =
        runBlocking {
            val deleted = mutableListOf<Long>()
            val pending = pending(this, deleted)
            pending.start(Waiting(listOf(1)))
            assertEquals(listOf(1L), pending.waiting.value?.ids)
            assertEquals(emptyList<Long>(), deleted)
            delay(200)
            assertEquals(listOf(1L), deleted)
            assertNull(pending.waiting.value)
        }

    @Test
    fun undoKeepsTheText() =
        runBlocking {
            val deleted = mutableListOf<Long>()
            val pending = pending(this, deleted)
            pending.start(Waiting(listOf(1)))
            pending.undo()
            delay(200)
            assertEquals(emptyList<Long>(), deleted)
            assertNull(pending.waiting.value)
        }

    @Test
    fun aSecondDeleteSendsTheFirstAtOnce() =
        runBlocking {
            val deleted = mutableListOf<Long>()
            val pending = pending(this, deleted)
            pending.start(Waiting(listOf(1)))
            pending.start(Waiting(listOf(2)))
            delay(200)
            assertEquals(listOf(1L, 2L), deleted)
        }

    @Test
    fun aScopeCancelledInTheWindowDeletesNothing() =
        runBlocking {
            val deleted = mutableListOf<Long>()
            val scope = CoroutineScope(coroutineContext + Job())
            pending(scope, deleted).start(Waiting(listOf(1)))
            scope.cancel()
            delay(200)
            assertEquals(emptyList<Long>(), deleted)
        }

    @Test
    fun aCleanUpGoesAsAWhole_andAtOnceWhenACodeIsDeletedAfterIt() =
        runBlocking {
            val deleted = mutableListOf<Long>()
            val pending = pending(this, deleted)
            pending.start(Waiting(listOf(1, 2, 3), cleanUp = true))
            assertEquals(emptyList<Long>(), deleted)
            pending.start(Waiting(listOf(4)))
            assertEquals(Waiting(listOf(4)), pending.waiting.value)
            delay(200)
            assertEquals(listOf(1L, 2L, 3L, 4L), deleted)
        }

    @Test
    fun undoComesTooLateOnceTheDeleteHasBegun() =
        runBlocking {
            val deleted = mutableListOf<Long>()
            val pending =
                PendingDelete(this, windowMs = 20) {
                    delay(300)
                    deleted += it.ids
                }
            pending.start(Waiting(listOf(1, 2), cleanUp = true))
            delay(150)
            // The bar is gone by now; a tap already under way must not claim the texts are back.
            pending.undo()
            assertEquals(true, pending.waiting.value?.going)
            // A code deleted meanwhile waits for its own Undo, and the clean up isn't sent twice.
            pending.start(Waiting(listOf(3)))
            pending.undo()
            delay(500)
            assertEquals(listOf(1L, 2L), deleted)
            assertNull(pending.waiting.value)
        }
}

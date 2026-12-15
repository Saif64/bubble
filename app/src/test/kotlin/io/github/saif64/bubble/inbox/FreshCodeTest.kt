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
        assertNull(freshCode(listOf(code(1, 1_000)), NOW, hidden = 1))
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
    ) = PendingDelete(scope, windowMs = 20) { deleted += it }

    @Test
    fun theDeleteHappensOnlyAfterTheUndoWindow() =
        runBlocking {
            val deleted = mutableListOf<Long>()
            val pending = pending(this, deleted)
            pending.start(1)
            assertEquals(1L, pending.id.value)
            assertEquals(emptyList<Long>(), deleted)
            delay(200)
            assertEquals(listOf(1L), deleted)
            assertNull(pending.id.value)
        }

    @Test
    fun undoKeepsTheText() =
        runBlocking {
            val deleted = mutableListOf<Long>()
            val pending = pending(this, deleted)
            pending.start(1)
            pending.undo()
            delay(200)
            assertEquals(emptyList<Long>(), deleted)
            assertNull(pending.id.value)
        }

    @Test
    fun aSecondDeleteSendsTheFirstAtOnce() =
        runBlocking {
            val deleted = mutableListOf<Long>()
            val pending = pending(this, deleted)
            pending.start(1)
            pending.start(2)
            delay(200)
            assertEquals(listOf(1L, 2L), deleted)
        }

    @Test
    fun aScopeCancelledInTheWindowDeletesNothing() =
        runBlocking {
            val deleted = mutableListOf<Long>()
            val scope = CoroutineScope(coroutineContext + Job())
            pending(scope, deleted).start(1)
            scope.cancel()
            delay(200)
            assertEquals(emptyList<Long>(), deleted)
        }
}

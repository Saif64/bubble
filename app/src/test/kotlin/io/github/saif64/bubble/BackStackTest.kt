package io.github.saif64.bubble

import androidx.compose.runtime.saveable.SaverScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackStackTest {
    @Test fun pushAndPop_followTheStack() {
        val stack = BackStack(listOf(Route.Inbox))
        assertFalse(stack.canPop)
        stack.push(Route.Chat(42))
        assertEquals(Route.Chat(42), stack.top)
        assertTrue(stack.canPop)
        stack.pop()
        assertEquals(Route.Inbox, stack.top)
        stack.pop()
        assertEquals(Route.Inbox, stack.top)
    }

    @Test fun saver_restoresTheSameStack() {
        val stack = BackStack(listOf(Route.Inbox, Route.Chat(7)))
        val saved = with(BackStack.Saver) { SaverScope { true }.save(stack) }!!
        val restored = BackStack.Saver.restore(saved)!!
        assertEquals(Route.Chat(7), restored.top)
        restored.pop()
        assertEquals(Route.Inbox, restored.top)
    }

    @Test fun unknownKeys_areDropped_andAnEmptyStackIsTheInbox() {
        assertEquals(Route.Chat(3), BackStack.Saver.restore(listOf("inbox", "nope", "chat/3"))!!.top)
        assertEquals(Route.Inbox, BackStack.Saver.restore(listOf("chat/x"))!!.top)
    }
}

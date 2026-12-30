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

    @Test fun show_goesBackToAScreenThatIsUnderneath() {
        val stack = BackStack(listOf(Route.Inbox, Route.Chat(42), Route.Profile(42)))
        stack.show(Route.Chat(42))
        assertEquals(Route.Chat(42), stack.top)
        assertEquals(Route.Inbox, stack.previous)
        stack.show(Route.Chat(7))
        assertEquals(Route.Chat(42), stack.previous)
        stack.show(Route.Inbox)
        assertFalse(stack.canPop)
    }

    @Test fun previous_isWhereBackGoes() {
        val stack = BackStack(listOf(Route.Inbox))
        assertEquals(null, stack.previous)
        stack.push(Route.Chat(42))
        stack.push(Route.Profile(42))
        assertEquals(Route.Chat(42), stack.previous)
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

    @Test fun theMoneyPages_comeBack() {
        listOf(Route.Fees, Route.PaidServices, Route.MoneyFile).forEach { assertEquals(it, Route.fromKey(it.key)) }
    }

    @Test fun newMessageKey_survivesCommasSlashesAndBangla() {
        val route = Route.NewMessage(listOf("01711000000", "+8801811000000"), "আজ রাতে/কাল, 10% off?")
        assertEquals(route, Route.fromKey(route.key))
        assertEquals(Route.NewMessage(), Route.fromKey(Route.NewMessage().key))
    }

    @Test fun replaceTop_swapsTheScreenSoBackSkipsIt() {
        val stack = BackStack(listOf(Route.Inbox, Route.NewMessage()))
        stack.replaceTop(Route.Chat(9))
        assertEquals(Route.Chat(9), stack.top)
        stack.pop()
        assertEquals(Route.Inbox, stack.top)
    }
}

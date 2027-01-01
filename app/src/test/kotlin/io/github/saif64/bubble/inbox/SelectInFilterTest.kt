package io.github.saif64.bubble.inbox

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Choosing chats inside a filter stays inside it (v2.10): Edit used to jump back to every chat. */
@RunWith(RobolectricTestRunner::class)
class SelectInFilterTest : InboxModelTest() {
    init {
        store.sms("bKash", "Hello", 1_000)
        store.sms("Daraz", "Hello again", 2_000, read = false)
        store.sms("Foodpanda", "One more", 3_000, read = false)
    }

    private fun InboxViewModel.until(check: (InboxUiState) -> Boolean) {
        val end = System.currentTimeMillis() + 10_000
        while (!check(state.value) && System.currentTimeMillis() < end) idle(20)
        assertTrue(check(state.value))
    }

    private val InboxViewModel.names get() = state.value.names()

    private fun InboxUiState.names() = conversations.map { it.title }

    @Test
    fun editAndSelectAllKeepToTheFilter() {
        val vm = inbox()
        vm.until { !it.loading }
        vm.onEvent(InboxEvent.PickFilter(Filters.UNREAD))
        vm.until { it.names() == listOf("Foodpanda", "Daraz") }

        vm.onEvent(InboxEvent.Edit)
        vm.until { it.selecting }
        assertEquals(listOf("Foodpanda", "Daraz"), vm.names)
        vm.onEvent(InboxEvent.SelectAll)
        vm.until { it.selected.size == 2 }

        vm.onEvent(InboxEvent.Done)
        vm.until { !it.selecting }
        assertEquals(Filters.UNREAD, vm.state.value.filter)
    }

    @Test
    fun aChatChosenInAFilterStaysInIt() {
        val vm = inbox()
        vm.until { !it.loading }
        vm.onEvent(InboxEvent.PickFilter(Filters.UNREAD))
        vm.until { it.names().size == 2 }
        val chat = store.thread("Daraz")
        vm.onEvent(InboxEvent.LongPress(chat))
        vm.until { it.selecting }
        assertEquals(setOf(chat), vm.state.value.selected)
        assertFalse("bKash" in vm.names)
    }
}

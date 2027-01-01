package io.github.saif64.bubble.inbox

import io.github.saif64.bubble.data.SwipeAction
import io.github.saif64.bubble.testing.PHONE
import io.github.saif64.bubble.testing.Stage
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = PHONE)
class ChatMenuTest {
    @get:Rule
    val stage = Stage()

    private val tanvir = ConversationItem(4, "Tanvir", "I will be at the station by 7", "Mon", unread = true)
    private val home =
        Home(
            date = "Sunday 13 December",
            sections = listOf(SectionRows(HomeSection.People, listOf(HomeRow(tanvir)), count = 1, unread = listOf(4))),
            // v2.4: Tanvir is pinned, so For you shows his face, and People lists him as unread.
            tabs = tabsOf(listOf(HomeChat(tanvir, unreadCount = 1, pinnedAt = 0))),
        )

    private fun show(state: InboxUiState) = mutableListOf<InboxEvent>().also { stage.inbox(state, events = it::add) }

    @Test
    fun aLongPressOnAHomeRowOpensItsMenu_notSelectMode() {
        val events = show(InboxUiState(home = home, conversations = listOf(tanvir), loading = false))
        stage.hold("Tanvir")
        assertEquals(listOf<InboxEvent>(InboxEvent.Menu(4)), events)
    }

    @Test
    fun theMenuPinsTheChat() {
        val menu = ChatMenu(tanvir, pinned = false)
        val events = show(InboxUiState(home = home, conversations = listOf(tanvir), loading = false, menu = menu))
        stage.tap("Pin")
        assertEquals(InboxEvent.Act(4, SwipeAction.Pin), events.last())
    }

    @Test
    fun aSectionsMarkReadCoversItsUnreadChats() {
        val events = show(InboxUiState(home = home, conversations = listOf(tanvir), loading = false))
        stage.tap("People")
        stage.tap("Mark read")
        assertEquals(InboxEvent.MarkRead(listOf(4)), events.last())
    }
}

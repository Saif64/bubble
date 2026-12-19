package io.github.saif64.bubble.inbox

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import io.github.saif64.bubble.data.SwipeAction
import io.github.saif64.bubble.design.BubbleTheme
import io.github.saif64.bubble.testing.PHONE
import io.github.saif64.bubble.testing.onShownNodeWithText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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
    val compose = createComposeRule()

    private val tanvir = ConversationItem(4, "Tanvir", "I will be at the station by 7", "Mon", unread = true)
    private val home =
        Home(
            date = "Sunday 13 December",
            sections = listOf(SectionRows(HomeSection.People, listOf(HomeRow(tanvir)), count = 1, unread = listOf(4))),
            // v2.4: Tanvir is pinned, so For you shows his face, and People lists him as unread.
            tabs = tabsOf(listOf(HomeChat(tanvir, unreadCount = 1, pinnedAt = 0))),
        )

    private fun show(state: InboxUiState): MutableList<InboxEvent> {
        val events = mutableListOf<InboxEvent>()
        compose.setContent { BubbleTheme { InboxScreen(state, events::add) } }
        return events
    }

    @Test
    fun aLongPressOnAHomeRowOpensItsMenu_notSelectMode() {
        val events = show(InboxUiState(home = home, conversations = listOf(tanvir), loading = false))
        compose.onShownNodeWithText("Tanvir").performTouchInput { longClick() }
        assertTrue(InboxEvent.Menu(4) in events)
        assertTrue(events.none { it is InboxEvent.LongPress })
    }

    @Test
    fun theMenuPinsTheChat() {
        val menu = ChatMenu(tanvir, pinned = false)
        val events = show(InboxUiState(home = home, conversations = listOf(tanvir), loading = false, menu = menu))
        compose.onNodeWithText("Pin").performClick()
        assertEquals(InboxEvent.Act(4, SwipeAction.Pin), events.last())
    }

    @Test
    fun aSectionsMarkReadCoversItsUnreadChats() {
        val events = show(InboxUiState(home = home, conversations = listOf(tanvir), loading = false))
        compose.onNodeWithText("People").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Mark read").performClick()
        assertEquals(InboxEvent.MarkRead(listOf(4)), events.last())
    }
}

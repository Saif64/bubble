package io.github.saif64.bubble

import android.app.role.RoleManager
import android.content.Intent
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import io.github.saif64.bubble.design.BubbleTheme
import io.github.saif64.bubble.inbox.ConversationItem
import io.github.saif64.bubble.inbox.Home
import io.github.saif64.bubble.inbox.HomeChat
import io.github.saif64.bubble.inbox.InboxScreen
import io.github.saif64.bubble.inbox.InboxUiState
import io.github.saif64.bubble.inbox.tabsOf
import io.github.saif64.bubble.testing.FakeContacts
import io.github.saif64.bubble.testing.FakeTelephony
import io.github.saif64.bubble.testing.PHONE
import io.github.saif64.bubble.testing.onShownNodeWithText
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The whole app over a made-up message store: what it opens on, and what a quick second tap does (v2.10). */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = PHONE)
class OpeningTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val app = RuntimeEnvironment.getApplication()
    private val store = FakeTelephony.install()
    private val people = FakeContacts.install()
    private val search = app.getString(R.string.inbox_search_messages)
    private val rafi = "01711000001"

    init {
        shadowOf(app.getSystemService(RoleManager::class.java)).addHeldRole(RoleManager.ROLE_SMS)
        people.names[rafi] = "Rafi"
        store.sms(rafi, "Kobe asba?", 1_000)
        store.sms(rafi, "Kal dekha hobe", 2_000, read = false)
    }

    private fun launch(
        intent: Intent = Intent(app, MainActivity::class.java),
        block: (ActivityScenario<MainActivity>) -> Unit,
    ) = ActivityScenario.launch<MainActivity>(intent).use(block)

    private fun ActivityScenario<MainActivity>.back() {
        onActivity { it.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
    }

    private fun shown(text: String) = compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun aSecondTapOnAChatDoesNotOpenItTwice() =
        launch { activity ->
            compose.waitUntilAtLeastOneExists(hasText("Kal dekha hobe"), 15_000)
            compose.waitForIdle()
            compose.mainClock.autoAdvance = false
            val card = compose.onShownNodeWithText("Kal dekha hobe")
            card.performClick()
            compose.mainClock.advanceTimeByFrame()
            card.performClick()
            compose.mainClock.autoAdvance = true
            compose.waitUntilAtLeastOneExists(hasText("Kobe asba?"), 15_000)
            compose.waitForIdle()
            assertFalse(shown(search))
            activity.back()
            compose.onNodeWithText(search).assertIsDisplayed()
        }

    @Test
    fun aNotificationsChatIsTheFirstScreen_withTheInboxBehindIt() =
        launch(MainActivity.openThread(app, store.thread(rafi))) { activity ->
            compose.waitUntilAtLeastOneExists(hasText("Kobe asba?"), 15_000)
            compose.waitForIdle()
            assertFalse(shown(search))
            activity.back()
            compose.onNodeWithText(search).assertIsDisplayed()
        }
}

/** The page is there while its cards are still being read: before, an older page showed and was swapped for this one. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = PHONE)
class FirstFrameTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun theTabsAndTheSearchBarAreThereBeforeTheChats() {
        compose.setContent { BubbleTheme { InboxScreen(InboxUiState(loading = true), {}) } }
        compose.onNodeWithText("For you").assertIsDisplayed()
        compose.onNodeWithText("Search messages").assertIsDisplayed()
        // Not "Nothing here yet" either: nobody knows that yet.
        compose.onNodeWithText("Nothing here yet.").assertDoesNotExist()
    }

    @Test
    fun thePageBesideIsMadeOnceTheFirstOneHasLanded() {
        val chat = ConversationItem(4, "Tanvir", "I will be at the station by 7", "Mon", unread = true)
        val home = Home(date = "Sunday 13 December", tabs = tabsOf(listOf(HomeChat(chat, unreadCount = 1, pinnedAt = 0))))
        compose.mainClock.autoAdvance = false
        compose.setContent { BubbleTheme { InboxScreen(InboxUiState(home = home, loading = false), {}) } }
        repeat(3) { compose.mainClock.advanceTimeByFrame() }
        // Only the People page has it.
        compose.onNodeWithText("Mark read").assertDoesNotExist()
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        compose.onNodeWithText("Mark read").assertExists()
    }
}

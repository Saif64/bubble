package io.github.saif64.bubble

import android.app.role.RoleManager
import io.github.saif64.bubble.inbox.InboxTab
import io.github.saif64.bubble.inbox.InboxUiState
import io.github.saif64.bubble.testing.FakeContacts
import io.github.saif64.bubble.testing.FakeTelephony
import io.github.saif64.bubble.testing.PHONE
import io.github.saif64.bubble.testing.Stage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The whole app over a made-up message store: what it opens on, and what a quick second tap does (v2.10). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = PHONE)
class OpeningTest {
    @get:Rule
    val stage = Stage()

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

    @Test
    fun aSecondTapOnAChatDoesNotOpenItTwice() {
        stage.launch()
        stage.waitFor("Kal dekha hobe")
        val card = stage.said("Kal dekha hobe")
        stage.press(card)
        stage.press(card)
        stage.waitFor("Kobe asba?")
        assertFalse(stage.shows(search))
        stage.back()
        assertTrue(stage.shows(search))
    }

    @Test
    fun aNotificationsChatIsTheFirstScreen_withTheInboxBehindIt() {
        stage.launch(MainActivity.openThread(app, store.thread(rafi)))
        stage.waitFor("Kobe asba?")
        assertFalse(stage.shows(search))
        stage.back()
        assertTrue(stage.shows(search))
    }

    /** A screen's text field goes with it, and is made again, with what was written, when the screen is opened again. */
    @Test
    fun aNewMessageOpenedTwiceCanBeTypedInBothTimes() {
        stage.launch()
        stage.waitFor("Kal dekha hobe")
        for (written in listOf("আসছি", "আসছি, রাত ৮টায়")) {
            stage.tap("New")
            val field = stage.field(app.getString(R.string.chat_field_sms))
            field.append(written.removePrefix(field.text))
            stage.settle()
            assertEquals(written, stage.field(written).text.toString())
            stage.back()
        }
    }
}

/** The page is there while its cards are still being read: before, an older page showed and was swapped for this one. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = PHONE)
class FirstFrameTest {
    @get:Rule
    val stage = Stage()

    @Test
    fun theTabsAndTheSearchBarAreThereBeforeTheChats() {
        stage.inbox(InboxUiState(loading = true), InboxTab.ForYou)
        assertTrue(stage.shows("For you"))
        assertTrue(stage.shows("Search messages"))
        // Not "Nothing here yet" either: nobody knows that yet.
        assertFalse(stage.shows("Nothing here yet."))
    }
}

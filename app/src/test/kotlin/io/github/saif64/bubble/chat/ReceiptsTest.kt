package io.github.saif64.bubble.chat

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.saif64.bubble.data.MessageStatus
import io.github.saif64.bubble.design.BubbleTheme
import io.github.saif64.bubble.testing.PHONE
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
class ReceiptsTest {
    @get:Rule
    val compose = createComposeRule()

    private val state =
        ChatUiState(
            title = "bKash",
            rows = listOf(ChatRow.Bubble(1, "Cash In Tk 2,500.00", false, tail = true, gap = false, status = MessageStatus.Received)),
            receipts =
                listOf(ReceiptItem(1, "Cash In", "Today", "+৳2,500", incoming = true, trxId = "BLC4J9K2QX", text = "Cash In Tk 2,500.00")),
        )

    @Test
    fun aMoneyChatOpensOnReceipts_whichTakeTaps_andTheSmsIsOneTabAway() {
        val events = mutableListOf<ChatEvent>()
        compose.setContent { BubbleTheme { ChatScreen(state, TextFieldState(), events::add) } }

        compose.onNodeWithText("Copy TrxID").performClick()
        assertEquals(ChatEvent.CopyText("BLC4J9K2QX"), events.last())

        compose.onNodeWithText("Original SMS").performClick()
        compose.onNodeWithText("Cash In Tk 2,500.00").assertIsDisplayed()
        compose.onNodeWithText("Text Message · SMS").assertIsDisplayed()

        compose.onNodeWithText("Receipts").performClick()
        compose.onNodeWithText("See the SMS").assertIsDisplayed()
    }

    private val sent =
        ReceiptItem(
            2,
            "Send Money",
            "Yesterday",
            "−৳3,000",
            incoming = false,
            fee = "৳5",
            balance = "৳11,710.40",
            trxId = "BLA0C7XW3P",
            party = "01552XXX087",
            text = "Send Money Tk 3,000.00 to 01552XXX087 successful. Fee Tk 5.00. Balance Tk 11,710.40.",
        )
    private val failed = ReceiptItem(3, "Payment", "Mon", "৳900", incoming = null, trxId = "BLA0C7XW4P", text = "Payment of Tk 900 failed.")
    private val older = state.copy(receipts = state.receipts.orEmpty() + sent + failed)

    @Test
    fun anOlderReceipt_opensInPlace_oneAtATime_andStaysOpenOnRotation() {
        val events = mutableListOf<ChatEvent>()
        val rotation = StateRestorationTester(compose)
        rotation.setContent { BubbleTheme { ChatScreen(older, TextFieldState(), events::add) } }
        compose.onAllNodesWithText("Copy TrxID").assertCountEquals(1)

        compose.onNodeWithText("Send Money").performClick()
        rotation.emulateSavedInstanceStateRestore()
        compose.onNodeWithText("BLA0C7XW3P").assertIsDisplayed()
        compose.onAllNodesWithText("Copy TrxID").onLast().performClick()
        assertEquals(ChatEvent.CopyText("BLA0C7XW3P"), events.last())

        compose.onNodeWithText("Payment").performClick()
        compose.onNodeWithText("BLA0C7XW4P").assertExists()
        compose.onNodeWithText("BLA0C7XW3P").assertDoesNotExist()
        compose.onNodeWithText("Payment").performClick()
        compose.onNodeWithText("BLA0C7XW4P").assertDoesNotExist()
    }

    @Test
    fun seeTheSms_ofAnOlderReceipt_showsThatText() {
        fun row(id: Long) = ChatRow.Bubble(id, "Text $id", false, tail = true, gap = false, status = MessageStatus.Received)
        compose.setContent { BubbleTheme { ChatScreen(older.copy(rows = (2L..60L).map(::row) + row(1)), TextFieldState(), {}) } }

        compose.onNodeWithText("Send Money").performClick()
        compose.onAllNodesWithText("See the SMS").onLast().performClick()
        compose.onNodeWithText("Text 2").assertIsDisplayed()

        // The latest receipt's text is the one shown next, not the older one still.
        compose.onNodeWithText("Receipts").performClick()
        compose.onNodeWithText("See the SMS").performClick()
        compose.onNodeWithText("Text 1").assertIsDisplayed()
        compose.onNodeWithText("Text 2").assertDoesNotExist()
    }
}

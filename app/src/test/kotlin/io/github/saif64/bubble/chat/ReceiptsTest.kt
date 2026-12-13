package io.github.saif64.bubble.chat

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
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
}

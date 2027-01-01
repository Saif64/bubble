package io.github.saif64.bubble.chat

import io.github.saif64.bubble.data.MessageStatus
import io.github.saif64.bubble.screen.Kind
import io.github.saif64.bubble.testing.PHONE
import io.github.saif64.bubble.testing.Stage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class ReceiptsTest {
    @get:Rule
    val stage = Stage()

    private val state =
        ChatUiState(
            title = "bKash",
            rows = listOf(ChatRow.Bubble(1, "Cash In Tk 2,500.00", false, tail = true, gap = false, status = MessageStatus.Received)),
            receipts =
                listOf(ReceiptItem(1, "Cash In", "Today", "+৳2,500", incoming = true, trxId = "BLC4J9K2QX", text = "Cash In Tk 2,500.00")),
        )

    private val heard = mutableListOf<Pair<Int, String?>>()

    private fun open(state: ChatUiState) = stage.open(Kind.Chat, *stage.chat(state)) { what, with -> heard += what to with.text() }

    @Test
    fun aMoneyChatOpensOnReceipts_whichTakeTaps_andTheSmsIsOneTabAway() {
        open(state)
        stage.tap("Copy TrxID")
        assertEquals(COPY_TEXT to "BLC4J9K2QX", heard.last())

        stage.tap("Original SMS")
        assertTrue(stage.shows("Cash In Tk 2,500.00"))
        assertTrue(stage.field("Text Message · SMS").isShown)

        stage.tap("Receipts")
        assertTrue(stage.shows("See the SMS"))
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
        open(older)
        assertEquals(1, stage.all.count { it.words == "Copy TrxID" })

        stage.tap("Send Money")
        stage.reopen()
        assertTrue(stage.shows("BLA0C7XW3P"))
        stage.tap(stage.all.last { it.words == "Copy TrxID" })
        assertEquals(COPY_TEXT to "BLA0C7XW3P", heard.last())

        stage.tap("Payment")
        assertTrue(stage.shows("BLA0C7XW4P"))
        assertFalse(stage.shows("BLA0C7XW3P"))
        stage.tap("Payment")
        assertFalse(stage.shows("BLA0C7XW4P"))
    }

    @Test
    fun seeTheSms_ofAnOlderReceipt_showsThatText() {
        fun row(id: Long) = ChatRow.Bubble(id, "Text $id", false, tail = true, gap = false, status = MessageStatus.Received)
        open(older.copy(rows = (2L..60L).map(::row) + row(1)))

        stage.tap("Send Money")
        stage.tap(stage.all.last { it.words == "See the SMS" })
        assertTrue(stage.shows("Text 2"))

        // The latest receipt's text is the one shown next, not the older one still.
        stage.tap("Receipts")
        stage.tap("See the SMS")
        assertTrue(stage.shows("Text 1"))
        assertFalse(stage.shows("Text 2"))
    }

    private companion object {
        /** As in `Said` in `rust/src/app/chat/mod.rs`. */
        const val COPY_TEXT = 37
    }
}

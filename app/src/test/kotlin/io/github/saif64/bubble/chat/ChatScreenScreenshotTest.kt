package io.github.saif64.bubble.chat

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.ui.test.junit4.v2.createComposeRule
import io.github.saif64.bubble.data.AppSettings
import io.github.saif64.bubble.data.MessageStatus
import io.github.saif64.bubble.data.ThemeMode
import io.github.saif64.bubble.design.taka
import io.github.saif64.bubble.sms.Sim
import io.github.saif64.bubble.sms.SmsParts
import io.github.saif64.bubble.testing.PHONE
import io.github.saif64.bubble.testing.PHONE_SMALL
import io.github.saif64.bubble.testing.snap
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The "Chat" mockup and screen 4's states, as fixed rows. */
object ChatFixtures {
    private fun bubble(
        id: Long,
        text: String,
        outgoing: Boolean,
        tail: Boolean = false,
        gap: Boolean = false,
        status: MessageStatus = if (outgoing) MessageStatus.Sent else MessageStatus.Received,
        reaction: String? = null,
    ) = ChatRow.Bubble(id, text, outgoing, tail, gap, status, reaction)

    val mockup =
        ChatUiState(
            title = "Rafi",
            callNumber = "01711000000",
            rows =
                listOf(
                    ChatRow.Stamp("Today 8:47 PM", first = true, key = "t1"),
                    bubble(1, "Are we still on for tonight? 🍕", outgoing = false, tail = true),
                    bubble(2, "Yes! 8pm at the usual place", outgoing = true, gap = true),
                    bubble(3, "Bringing Nusrat too", outgoing = true, tail = true, status = MessageStatus.Delivered, reaction = "❤️"),
                    ChatRow.Delivered(3, simSlot = null),
                    bubble(4, "Perfect", outgoing = false, gap = true),
                    bubble(5, "Can you send the bKash for the tickets?", outgoing = false, tail = true),
                ),
        )

    val states =
        ChatUiState(
            title = "Ammu",
            callNumber = "01711000001",
            rows =
                listOf(
                    ChatRow.Stamp("Today 6:10 PM", first = false, key = "t1"),
                    bubble(1, "Reached home safely", outgoing = true, tail = true, status = MessageStatus.Delivered),
                    ChatRow.Delivered(1, simSlot = 1),
                    bubble(2, "Buying the medicine now", outgoing = true, tail = true, gap = true, status = MessageStatus.Failed),
                    ChatRow.Failed(2),
                    ChatRow.Scheduled(3, "Happy birthday Ammu! 🎂", "tomorrow 8:00 AM"),
                    ChatRow.Info(
                        1,
                        outgoing = true,
                        listOf(
                            InfoEntry(InfoField.Sent, "6:10 PM"),
                            InfoEntry(InfoField.Delivered, "6:11 PM"),
                            InfoEntry(InfoField.From, "SIM 1 · GP"),
                            InfoEntry(InfoField.Parts, "1"),
                        ),
                    ),
                ),
        )

    val bangla =
        ChatUiState(
            title = "আম্মু",
            callNumber = "01711000001",
            rows =
                listOf(
                    ChatRow.Stamp("Today 9:40 PM", first = true, key = "t1"),
                    bubble(1, "বাসায় পৌঁছেছ? রাতের খাবার খেয়েছ?", outgoing = false, tail = true),
                    bubble(2, "হ্যাঁ আম্মু, পৌঁছে গেছি। চিন্তা করো না।", outgoing = true, gap = true),
                    bubble(
                        3,
                        "কাল সকালে ক্ষমা আর জ্ঞানের বইটা নিয়ে আসব ইনশাআল্লাহ",
                        outgoing = true,
                        tail = true,
                        status = MessageStatus.Delivered,
                    ),
                    ChatRow.Delivered(3, simSlot = null),
                    bubble(4, "আচ্ছা। সাবধানে থেকো ❤️", outgoing = false, tail = true, gap = true),
                ),
        )

    val composing =
        mockup.copy(
            sim = Sim(subId = 1, slot = 1, label = "SIM 1 · GP"),
            parts = SmsParts(parts = 2, used = 96, capacity = 134),
            canSend = true,
        )
    val longPress =
        mockup.copy(
            rows =
                listOf(
                    bubble(1, "Are we still on for tonight? 🍕", outgoing = false, tail = true),
                    bubble(2, "Yes! 8pm at the usual place", outgoing = true, tail = true, gap = true),
                    bubble(3, "Can you send the bKash for the tickets?", outgoing = false, tail = true, gap = true),
                ),
            menu = MessageMenu(3, "Can you send the bKash for the tickets?", outgoing = false),
        )

    const val COMPOSING_DRAFT = "আজ রাতে বাস ১০টায় ছাড়বে, তাই ৯:৩০-এর মধ্যে কাউন্টারে চলে এসো। টিকেটের টাকা bKash করে দিয়েছি।"
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ChatScreenScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    @Config(qualifiers = PHONE)
    fun chat_412x915() = compose.snap { ChatScreen(ChatFixtures.mockup, TextFieldState(), {}) }

    @Test
    @Config(qualifiers = PHONE_SMALL)
    fun chat_360x800_font130() = compose.snap(fontScale = 1.3f) { ChatScreen(ChatFixtures.mockup, TextFieldState(), {}) }

    @Test
    @Config(qualifiers = PHONE)
    fun chat_412x915_bangla() = compose.snap { ChatScreen(ChatFixtures.bangla, TextFieldState(), {}) }

    @Test
    @Config(qualifiers = PHONE)
    fun chat_412x915_states() = compose.snap { ChatScreen(ChatFixtures.states, TextFieldState(), {}) }

    @Test
    @Config(qualifiers = PHONE)
    fun chat_412x915_composing() = compose.snap { ChatScreen(ChatFixtures.composing, TextFieldState(ChatFixtures.COMPOSING_DRAFT), {}) }

    @Test
    @Config(qualifiers = PHONE)
    fun chat_412x915_longPress() = compose.snap { ChatScreen(ChatFixtures.longPress, TextFieldState(), {}) }

    @Test
    @Config(qualifiers = PHONE)
    fun chat_412x915_longPressCode() =
        compose.snap {
            ChatScreen(
                ChatFixtures.longPress.copy(
                    menu = MessageMenu(3, "Your code is 482913", outgoing = false, code = "482913", amount = "2500"),
                ),
                TextFieldState(),
                {},
            )
        }

    private val amounts =
        ChatFixtures.mockup.copy(
            rows =
                ChatFixtures.mockup.rows +
                    ChatRow.Bubble(
                        6,
                        "৳1,200 for both",
                        outgoing = false,
                        tail = true,
                        gap = true,
                        status = MessageStatus.Received,
                        amount = AmountSpan(0..5, 120_000),
                    ),
        )

    @Test
    @Config(qualifiers = PHONE)
    fun chat_412x915_lightAmountAndReplies() =
        compose.snap(settings = AppSettings(theme = ThemeMode.Light)) {
            ChatScreen(amounts, TextFieldState(), {}, quickReplies = listOf("On it", "How much each?", "Sent!"))
        }

    @Test
    @Config(qualifiers = PHONE)
    fun chat_412x915_deleteMessage() = compose.snap { ChatScreen(ChatFixtures.mockup.copy(deleting = 3), TextFieldState(), {}) }

    @Test fun amounts_copyAsPlainDigits() {
        org.junit.Assert.assertEquals("2500", plainAmount(250_000))
        org.junit.Assert.assertEquals("8140.50", plainAmount(814_050))
    }

    private val bkash =
        ChatUiState(
            title = "bKash",
            receipts =
                listOf(
                    ReceiptItem(
                        4,
                        "Cash In",
                        "Today 9:12 AM",
                        "+৳2,500",
                        incoming = true,
                        fee = "৳0",
                        balance = "৳14,210.40",
                        trxId = "BLC4J9K2QX",
                        party = "01712XXX512",
                        text = "Cash In Tk 2,500.00 successful.",
                        amountMinor = 250_000,
                        balanceMinor = 1_421_040,
                        name = "017••••512",
                        place = "Cash In",
                        day = "Today",
                        clock = "9:12 AM",
                    ),
                    ReceiptItem(
                        3,
                        "Send Money",
                        "Thu 7:48 PM",
                        "−৳3,000",
                        incoming = false,
                        balance = "৳11,710.40",
                        party = "01552XXX087",
                        text = "Send Money Tk 3,000.00 successful.",
                        amountMinor = 300_000,
                        balanceMinor = 1_171_040,
                        feeMinor = 0,
                        name = "015••••087",
                        place = "Send Money",
                        day = "Thursday",
                        clock = "7:48 PM",
                    ),
                    ReceiptItem(
                        2,
                        "Recharge",
                        "8 Dec 1:30 PM",
                        "−৳500",
                        incoming = false,
                        balance = "৳14,710.40",
                        text = "Recharge",
                        amountMinor = 50_000,
                        balanceMinor = 1_471_040,
                        place = "Recharge",
                        day = "8 December",
                        clock = "1:30 PM",
                    ),
                    ReceiptItem(
                        1,
                        "",
                        "2 Dec 6:05 PM",
                        "",
                        incoming = false,
                        text = "Dial *247# to check your account.",
                        day = "2 December",
                    ),
                ),
            money =
                MoneySummary(
                    balanceMinor = 1_421_040,
                    trail = listOf(BalancePoint(2, 1, 1_471_040), BalancePoint(3, 2, 1_171_040), BalancePoint(4, 3, 1_421_040)),
                    checked = 2,
                    monthOutMinor = 350_000,
                    monthInMinor = 250_000,
                    monthFeesMinor = 1_850,
                    places = listOf(Place("Send Money", 1, 300_000, null), Place("Recharge", 1, 50_000, null)),
                ),
        )

    private fun card(
        id: Long,
        name: String,
        amount: Long,
        balance: Long,
        day: String,
        clock: String,
        title: String = "",
    ) = ReceiptItem(
        id,
        title,
        "$day $clock",
        "−" + taka(amount),
        incoming = false,
        balance = taka(balance),
        party = name,
        text = "BDT $amount used at $name",
        amountMinor = amount,
        balanceMinor = balance,
        name = name,
        place = name,
        day = day,
        clock = clock,
        account = "••4412",
        addsUp = true,
    )

    /** The owner's bank: card texts that say no direction, read from their balances (v2.7). */
    private val brac =
        listOf(
            card(8, "Foodpanda", 38_200, 106_720, "Yesterday", "11:15 PM"),
            card(7, "Amana Funville", 30_000, 144_920, "Yesterday", "8:40 PM"),
            card(6, "", 500_000, 174_920, "Yesterday", "12:17 PM", title = "Withdrawal").copy(account = ""),
            card(5, "Foodpanda", 104_400, 674_920, "Sunday", "11:02 PM"),
            card(4, "Foodpanda", 66_850, 779_320, "Sunday", "7:31 PM"),
            card(3, "", 85_000, 846_170, "Sunday", "10:19 AM", title = "Transfer"),
            card(2, "Foodpanda", 33_400, 931_170, "Saturday", "10:05 PM"),
        )

    private val bracMoney =
        MoneySummary(
            balanceMinor = 106_720,
            trail = brac.reversed().mapIndexed { i, r -> BalancePoint(r.id, i * 3_600_000L, r.balanceMinor!!) },
            checked = 6,
            monthOutMinor = 2_457_000,
            monthFeesMinor = 0,
            lastMonthOutMinor = 2_247_000,
            places =
                listOf(
                    Place("Withdrawal", 3, 1_200_000, 900_000),
                    Place("Foodpanda", 9, 642_000, 518_000),
                    Place("Transfer", 4, 485_000, 700_000),
                    Place("Amana Funville", 1, 30_000, 0),
                ),
        )

    private val bank = ChatUiState(title = "BRAC BANK", receipts = brac, money = bracMoney)

    @Test
    @Config(qualifiers = PHONE)
    fun receipts_bank_412x915() = compose.snap { ChatScreen(bank, TextFieldState(), {}) }

    @Test
    @Config(qualifiers = PHONE)
    fun receipts_bank_412x915_light() =
        compose.snap(settings = AppSettings(theme = ThemeMode.Light)) { ChatScreen(bank, TextFieldState(), {}) }

    @Test
    @Config(qualifiers = PHONE)
    fun receipts_trail_412x915_light() =
        compose.snap(settings = AppSettings(theme = ThemeMode.Light)) {
            val gap = BalanceGap(5, "Sunday", 846_170, 674_920, 66_850)
            ReceiptPage(ReceiptPages.TRAIL, brac, bracMoney.copy(gaps = listOf(gap)), "BRAC BANK", {}, {}, {})
        }

    @Test
    @Config(qualifiers = PHONE)
    fun receipts_places_412x915() = compose.snap { ReceiptPage(ReceiptPages.PLACES, brac, bracMoney, "BRAC BANK", {}, {}, {}) }

    @Test
    @Config(qualifiers = PHONE)
    fun receipts_share_412x915_light() =
        compose.snap(settings = AppSettings(theme = ThemeMode.Light)) {
            ReceiptPage(ReceiptPages.share(8), brac, bracMoney, "BRAC BANK", {}, {}, {})
        }

    @Test
    @Config(qualifiers = PHONE)
    fun receipts_412x915() = compose.snap { ChatScreen(bkash, TextFieldState(), {}) }

    @Test
    @Config(qualifiers = PHONE)
    fun receipts_412x915_light() = compose.snap(settings = AppSettings(theme = ThemeMode.Light)) { ChatScreen(bkash, TextFieldState(), {}) }

    @Test
    @Config(qualifiers = PHONE_SMALL)
    fun receipts_360x800_font130() = compose.snap(fontScale = 1.3f) { ChatScreen(bkash, TextFieldState(), {}) }
}

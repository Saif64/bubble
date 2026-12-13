package io.github.saif64.bubble.inbox

import androidx.compose.ui.test.junit4.v2.createComposeRule
import io.github.saif64.bubble.testing.PHONE
import io.github.saif64.bubble.testing.PHONE_SMALL
import io.github.saif64.bubble.testing.snap
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class InboxScreenScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private val mockup =
        InboxUiState(
            pinned =
                listOf(
                    ConversationItem(1, "Ammu", "Reached home?", "8:02", unread = false),
                    ConversationItem(2, "Rafi", "Are we still on for tonight? 🍕", "8:47", unread = true),
                    ConversationItem(3, "Nusrat", "Sent you the photos from Cox's Bazar", "Yesterday", unread = false),
                ),
            conversations =
                listOf(
                    ConversationItem(10, "bKash", "Cash In Tk 2,500.00 successful. Balance Tk 8,140.50.", "9:12", unread = false),
                    ConversationItem(2, "Rafi", "Are we still on for tonight? 🍕", "8:47", unread = true),
                    ConversationItem(11, "16216", "Your verification code is 482913. Do not share it.", "8:30", unread = false),
                    ConversationItem(3, "Nusrat", "Sent you the photos from Cox's Bazar", "Yesterday", unread = false),
                ),
            loading = false,
        )

    private val bangla =
        mockup.copy(
            conversations =
                listOf(
                    ConversationItem(20, "আম্মু", "বাসায় পৌঁছে গেছি, চিন্তা করো না। রাতে কথা হবে ইনশাআল্লাহ।", "9:40", unread = true),
                    ConversationItem(
                        21,
                        "bKash",
                        "আপনার bKash অ্যাকাউন্টে ৳২,৫০০ ক্যাশ ইন সফল হয়েছে। ব্যালেন্স ৳৮,১৪০.৫০",
                        "9:12",
                        unread = false,
                    ),
                    ConversationItem(22, "16216", "আপনার ভেরিফিকেশন কোড ৪৮২৯১৩। কাউকে জানাবেন না।", "8:30", unread = false),
                ),
        )

    @Test
    @Config(qualifiers = PHONE)
    fun inbox_412x915() = compose.snap { InboxScreen(mockup, {}) }

    @Test
    @Config(qualifiers = PHONE_SMALL)
    fun inbox_360x800_font130() = compose.snap(fontScale = 1.3f) { InboxScreen(mockup, {}) }

    @Test
    @Config(qualifiers = PHONE)
    fun inbox_412x915_bangla() = compose.snap { InboxScreen(bangla, {}) }

    @Test
    @Config(qualifiers = PHONE)
    fun inbox_412x915_empty() = compose.snap { InboxScreen(InboxUiState(loading = false), {}) }

    private val selecting =
        mockup.copy(
            pinned = emptyList(),
            conversations =
                listOf(
                    ConversationItem(10, "bKash", "Cash In Tk 2,500.00 successful.", "9:12", unread = false),
                    ConversationItem(2, "Rafi", "Are we still on for tonight? 🍕", "8:47", unread = false),
                    ConversationItem(11, "16216", "Your verification code is 482913.", "8:30", unread = false),
                    ConversationItem(3, "Nusrat", "Sent you the photos", "Yest.", unread = false),
                ),
            selecting = true,
            selected = setOf(10, 11),
        )

    @Test
    @Config(qualifiers = PHONE)
    fun inbox_412x915_select() = compose.snap { InboxScreen(selecting, {}) }

    @Test
    @Config(qualifiers = PHONE)
    fun inbox_412x915_deleteSheet() = compose.snap { InboxScreen(selecting.copy(deleting = setOf(10, 11)), {}) }

    @Test
    @Config(qualifiers = PHONE)
    fun inbox_412x915_filterMenu() =
        compose.snap {
            InboxScreen(
                mockup.copy(
                    pinned = emptyList(),
                    filterOpen = true,
                    filters =
                        listOf(
                            FilterEntry(Filters.ALL, 48),
                            FilterEntry("People", 21),
                            FilterEntry("Codes", 6),
                            FilterEntry("Money", 9),
                            FilterEntry("Promos", 12),
                            FilterEntry("Unknown", 4),
                            FilterEntry("Blocked", 3),
                        ),
                ),
                {},
            )
        }

    @Test
    @Config(qualifiers = PHONE)
    fun inbox_412x915_selectFiltered() = compose.snap { InboxScreen(selecting.copy(filter = "Codes"), {}) }

    private val withTicket = mockup.copy(ticket = CodeTicketState(11, 11, "16216", "482913", 4 * 60_000L + 1, copied = false))

    @Test
    @Config(qualifiers = PHONE)
    fun inbox_412x915_codeTicket() = compose.snap { InboxScreen(withTicket, {}) }

    @Test
    @Config(qualifiers = PHONE)
    fun inbox_412x915_codeCopied() =
        compose.snap { InboxScreen(withTicket.copy(ticket = withTicket.ticket?.copy(copied = true, remainingMs = 40_000L)), {}) }

    @Test
    @Config(qualifiers = PHONE)
    fun inbox_412x915_codeDeleted() = compose.snap { InboxScreen(mockup.copy(undo = true), {}) }

    @Test
    @Config(qualifiers = PHONE_SMALL)
    fun inbox_360x800_font130_longCode() =
        compose.snap(fontScale = 1.3f) { InboxScreen(withTicket.copy(ticket = withTicket.ticket?.copy(code = "12345678")), {}) }
}

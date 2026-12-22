package io.github.saif64.bubble.search

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.ui.test.junit4.v2.createComposeRule
import io.github.saif64.bubble.data.AppSettings
import io.github.saif64.bubble.data.ThemeMode
import io.github.saif64.bubble.testing.PHONE
import io.github.saif64.bubble.testing.PHONE_SMALL
import io.github.saif64.bubble.testing.snap
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Screen 10 as mocked: "tickets", three messages. */
object SearchFixtures {
    val mockup =
        SearchUiState(
            messages =
                listOf(
                    SearchHit(1, "m1", "Rafi", "8:47", "Can you send the bKash for the tickets?", 31..37),
                    SearchHit(2, "m2", "Cox's Bazar Trip", "Mon", "Bus tickets are booked for Friday", 4..10),
                    SearchHit(3, "m3", "Shohoz", "Mon", "Your tickets PNR 8XK2 confirmed", 5..11),
                ),
            searched = "tickets",
        )
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SearchScreenScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    @Config(qualifiers = PHONE)
    fun search_412x915() = compose.snap { SearchScreen(SearchFixtures.mockup, TextFieldState("tickets"), {}, {}) }

    @Test
    @Config(qualifiers = PHONE_SMALL)
    fun search_360x800_font130() = compose.snap(fontScale = 1.3f) { SearchScreen(SearchFixtures.mockup, TextFieldState("tickets"), {}, {}) }

    @Test
    @Config(qualifiers = PHONE)
    fun search_412x915_bangla() =
        compose.snap {
            val (text, match) = snippet("আপনার টিকেটের PNR 8XK2 নিশ্চিত হয়েছে", "টিকেট")
            SearchScreen(
                SearchUiState(
                    messages = listOf(SearchHit(1, "m1", "Shohoz", "Mon", text, match)),
                    searched = "টিকেট",
                ),
                TextFieldState("টিকেট"),
                {},
                {},
            )
        }

    /** v2.8: "taka" also finds "টাকা", and marks it, behind long names and deep in a text. Names and amounts are made up. */
    private val banglish =
        listOf(
            Triple("bKash", "আপনার বিকাশ অ্যাকাউন্টে ৫০০ টাকা জমা হয়েছে", "9:12"),
            Triple("Dhaka Electric Supply Company Limited", "Your bill of 2,340 taka is due on 28 Dec", "Yesterday"),
            Triple("তিতাস গ্যাস ট্রান্সমিশন অ্যান্ড ডিস্ট্রিবিউশন কোম্পানি", "ডিসেম্বর মাসের বিল ১,০৮০ টাকার মধ্যে পরিশোধ করুন", "Mon"),
        ).mapIndexed { i, (sender, body, time) ->
            val (text, match) = snippet(body, "taka")
            SearchHit(i + 1L, "m$i", sender, time, text, match)
        }.let { SearchUiState(messages = it, searched = "taka") }

    @Test
    @Config(qualifiers = PHONE)
    fun search_412x915_banglish() = compose.snap { SearchScreen(banglish, TextFieldState("taka"), {}, {}) }

    @Test
    @Config(qualifiers = PHONE)
    fun search_412x915_lightBanglish() =
        compose.snap(settings = AppSettings(theme = ThemeMode.Light)) { SearchScreen(banglish, TextFieldState("taka"), {}, {}) }

    @Test
    @Config(qualifiers = PHONE_SMALL)
    fun search_360x800_font130_banglish() =
        compose.snap(fontScale = 1.3f) { SearchScreen(banglish, TextFieldState("taka"), {}, {}) }

    @Test
    @Config(qualifiers = PHONE)
    fun search_412x915_empty() = compose.snap { SearchScreen(SearchUiState(searched = "pizza"), TextFieldState("pizza"), {}, {}) }

    @Test fun snippet_marksTheMatch_andKeepsItVisible() {
        assertEquals("Bus tickets" to (4..10), snippet("Bus tickets", "TICKETS"))
        val (text, match) = snippet("a".repeat(40) + " code ৪৮২৯১৩ now", "482913")
        assertEquals("৪৮২৯১৩", text.substring(match!!))
        assertEquals('…', text.first())
    }
}

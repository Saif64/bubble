package io.github.saif64.bubble.smartinbox

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.saif64.bubble.data.AppSettings
import io.github.saif64.bubble.data.ThemeMode
import io.github.saif64.bubble.design.BubbleTheme
import io.github.saif64.bubble.smart.ChargePeriod
import io.github.saif64.bubble.smart.FeeKind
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

/** The pages Money opens (v2.8), with a long English and a long Bangla name. Names and amounts are made up. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MoneyPagesScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private val light = AppSettings(theme = ThemeMode.Light)

    private fun fee(
        id: Long,
        sender: String,
        amount: String,
        date: String,
    ) = MoneyRow(id, id, sender, amount, false, sender, date)

    private val fees =
        FeesYear(
            "2026",
            "৳1,02,398.50",
            listOf(
                FeeKind.Card to "৳575",
                FeeKind.Sms to "৳460",
                FeeKind.Excise to "৳1,00,150",
                FeeKind.Account to "৳1,150",
                FeeKind.Transfer to "৳63.50",
            ),
            listOf(
                fee(1, "bKash", "৳18.50", "9:12"),
                fee(2, "Dhaka Mercantile Cooperative Bank Limited", "৳1,00,150", "Sat"),
                fee(3, "সোনালী দিন সমবায় ব্যাংক লিমিটেড", "৳575", "4 Dec"),
                fee(4, "DBBL", "৳230", "30 Jun"),
            ),
        )

    @Test
    @Config(qualifiers = PHONE)
    fun fees_412x915() = compose.snap { FeesScreen(fees, {}, {}) }

    @Test
    @Config(qualifiers = PHONE)
    fun fees_412x915_light() = compose.snap(settings = light) { FeesScreen(fees, {}, {}) }

    @Test
    @Config(qualifiers = PHONE_SMALL)
    fun fees_360x800_font130() = compose.snap(fontScale = 1.3f) { FeesScreen(fees, {}, {}) }

    @Test
    @Config(qualifiers = PHONE)
    fun fees_412x915_empty() = compose.snap { FeesScreen(FeesYear("2026", "৳0", emptyList(), emptyList()), {}, {}) }

    private fun service(
        id: Long,
        sender: String,
        name: String,
        cost: String?,
        period: ChargePeriod?,
        stop: StopText? = StopText("21213", "STOP NA"),
    ) = PaidServiceRow(id, id, sender, name, cost, period, "12 Dec", stop)

    private val services =
        listOf(
            service(1, "21213", "News Alert", "৳2.78", ChargePeriod.Day),
            service(2, "Banglar Khobor", "Premier League Live Score and Commentary", "৳1,02,340.50", ChargePeriod.Month),
            service(3, "ডাক্তার", "প্রতিদিনের স্বাস্থ্য পরামর্শ ও জরুরি সেবা", "৳15", ChargePeriod.Week),
            service(4, "GP Info", "Welcome Tune", "৳30", ChargePeriod.Month, stop = null),
            service(5, "1234", "1234", null, null),
        )

    @Test
    @Config(qualifiers = PHONE)
    fun paid_412x915() = compose.snap { PaidServicesScreen(services, {}, {}, {}) }

    @Test
    @Config(qualifiers = PHONE)
    fun paid_412x915_light() = compose.snap(settings = light) { PaidServicesScreen(services, {}, {}, {}) }

    @Test
    @Config(qualifiers = PHONE_SMALL)
    fun paid_360x800_font130() = compose.snap(fontScale = 1.3f) { PaidServicesScreen(services, {}, {}, {}) }

    @Test
    @Config(qualifiers = PHONE)
    fun paid_412x915_empty() = compose.snap { PaidServicesScreen(emptyList(), {}, {}, {}) }

    @Test
    @Config(qualifiers = PHONE)
    fun stop_givesTheMessage_andTheRowOpensTheChat() {
        val events = mutableListOf<Any>()
        compose.setContent { BubbleTheme { PaidServicesScreen(services.take(1), events::add, events::add, {}) } }
        compose.onNodeWithText("Stop").performClick()
        compose.onNodeWithText("News Alert").performClick()
        assertEquals(listOf<Any>(StopText("21213", "STOP NA"), 1L), events)
    }
}

package io.github.saif64.bubble.smartinbox

import io.github.saif64.bubble.screen.Kind
import io.github.saif64.bubble.smart.ChargePeriod
import io.github.saif64.bubble.smart.FeeKind
import io.github.saif64.bubble.testing.LIGHT
import io.github.saif64.bubble.testing.PHONE
import io.github.saif64.bubble.testing.PHONE_SMALL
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
import java.time.LocalDate
import java.util.Locale

/** The pages Money opens (v2.8), with a long English and a long Bangla name. Names and amounts are made up. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MoneyPagesScreenshotTest {
    @get:Rule
    val stage = Stage()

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
    fun fees_412x915() = stage.snap(Kind.Fees, fees.packed())

    @Test
    @Config(qualifiers = PHONE)
    fun fees_412x915_light() = stage.snap(Kind.Fees, fees.packed(), settings = LIGHT)

    @Test
    @Config(qualifiers = PHONE_SMALL)
    fun fees_360x800_font130() = stage.snap(Kind.Fees, fees.packed(), fontScale = 1.3f)

    @Test
    @Config(qualifiers = PHONE)
    fun fees_412x915_empty() = stage.snap(Kind.Fees, FeesYear("2026", "৳0", emptyList(), emptyList()).packed())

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
    fun paid_412x915() = stage.snap(Kind.PaidServices, services.packed())

    @Test
    @Config(qualifiers = PHONE)
    fun paid_412x915_light() = stage.snap(Kind.PaidServices, services.packed(), settings = LIGHT)

    @Test
    @Config(qualifiers = PHONE_SMALL)
    fun paid_360x800_font130() = stage.snap(Kind.PaidServices, services.packed(), fontScale = 1.3f)

    @Test
    @Config(qualifiers = PHONE)
    fun paid_412x915_empty() = stage.snap(Kind.PaidServices, emptyList<PaidServiceRow>().packed())

    private val december = LocalDate.of(2026, 12, 1) to LocalDate.of(2026, 12, 22)

    private fun file(
        range: Pair<LocalDate, LocalDate> = december,
        count: Int? = 184,
    ) = FileDays(range.first, range.second).packed(count, today = december.second, locale = Locale.ENGLISH)

    @Test
    @Config(qualifiers = PHONE)
    fun file_412x915() = stage.snap(Kind.MoneyFile, file())

    @Test
    @Config(qualifiers = PHONE)
    fun file_412x915_light() = stage.snap(Kind.MoneyFile, file(), settings = LIGHT)

    @Test
    @Config(qualifiers = PHONE_SMALL)
    fun file_360x800_font130() = stage.snap(Kind.MoneyFile, file(), fontScale = 1.3f)

    @Test
    @Config(qualifiers = PHONE)
    fun file_412x915_none() = stage.snap(Kind.MoneyFile, file(LocalDate.of(2026, 9, 28) to LocalDate.of(2026, 9, 30), count = 0))

    @Test
    @Config(qualifiers = PHONE)
    fun save_isOffWithoutTexts() {
        val heard = mutableListOf<Int>()
        stage.open(Kind.MoneyFile, file(count = null)) { what, _ -> heard += what }
        assertTrue(stage.said("Save").disabled)
        stage.show(file(count = 0))
        assertTrue(stage.said("Save").disabled)
        stage.tap("Save")
        assertEquals(emptyList<Int>(), heard)
        stage.show(file(count = 1))
        assertFalse(stage.said("Save").disabled)
        stage.tap("Save")
        assertEquals(listOf(SAVE), heard)
    }

    @Test
    @Config(qualifiers = PHONE)
    fun stop_givesTheMessage_andTheRowOpensTheChat() {
        val heard = mutableListOf<Pair<Int, Long?>>()
        stage.open(Kind.PaidServices, services.take(1).packed()) { what, with -> heard += what to with.long() }
        stage.tap("Stop")
        stage.tap("News Alert")
        assertEquals(listOf<Pair<Int, Long?>>(STOP to 1, OPEN to 1), heard)
    }

    private companion object {
        // As in `Said` in `rust/src/app/smart.rs`.
        const val OPEN = 2
        const val STOP = 4
        const val SAVE = 8
    }
}

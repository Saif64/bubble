package io.github.saif64.bubble.smartinbox

import io.github.saif64.bubble.data.AppSettings
import io.github.saif64.bubble.data.SmartRepository
import io.github.saif64.bubble.screen.Kind
import io.github.saif64.bubble.settings.SettingsPageId
import io.github.saif64.bubble.settings.packed
import io.github.saif64.bubble.smart.SmartCategory
import io.github.saif64.bubble.testing.PHONE
import io.github.saif64.bubble.testing.PHONE_SMALL
import io.github.saif64.bubble.testing.Stage
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Screens 7, 8 and 17 as mocked. */
object SmartFixtures {
    val codes =
        listOf(
            CodeCard(1, 1, "482913", "16216 · Login code · 8:30 AM"),
            CodeCard(2, 2, "739204", "bKash · Verification · 7:58 AM"),
            CodeCard(3, 3, "5521", "Daraz · Yesterday", faded = true),
        )
    val month = MoneyMonth("December so far", "৳12,500", "৳4,320", 0.74f)
    val money =
        listOf(
            MoneyRow(1, 1, "Cash In", "+৳2,500", true, "bKash", "bKash · Today 9:12"),
            MoneyRow(2, 2, "Send Money", "−৳1,000", false, "Nagad", "Nagad · Yesterday"),
            MoneyRow(3, 3, "Card purchase", "−৳1,820", false, "Bank", "Bank · 4 Dec"),
        )
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SmartScreensScreenshotTest {
    @get:Rule
    val stage = Stage()

    @Test
    @Config(qualifiers = PHONE)
    fun codes_412x915() = stage.snap(Kind.Codes, codesRecord(SmartFixtures.codes, hours = 24))

    @Test
    @Config(qualifiers = PHONE_SMALL)
    fun codes_360x800_font130() = stage.snap(Kind.Codes, codesRecord(SmartFixtures.codes, hours = 24), fontScale = 1.3f)

    @Test
    @Config(qualifiers = PHONE)
    fun money_412x915() = stage.snap(Kind.Money, moneyRecord(SmartFixtures.month, SmartFixtures.money))

    private fun settings(saved: AppSettings) = stage.snap(Kind.Settings, saved.packed(SettingsPageId.SmartInbox))

    @Test
    @Config(qualifiers = PHONE)
    fun smartSettings_412x915() = settings(AppSettings())

    @Test
    @Config(qualifiers = PHONE)
    fun smartSettings_412x915_log() = settings(AppSettings(codeHours = 168, smartPromos = false, deletionLog = listOf("6 Dec · 6 codes")))

    @Test fun switchedOffCategories_countAsPeople() {
        val off = AppSettings(smartCodes = false)
        assertEquals("People", SmartRepository.effective(SmartCategory.Codes.name, off))
        assertEquals("Money", SmartRepository.effective(SmartCategory.Money.name, off))
        assertEquals(SmartRepository.BLOCKED, SmartRepository.effective(SmartRepository.BLOCKED, off))
    }
}

package io.github.saif64.bubble.design

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale

class FormatTest {
    private val zone = ZoneId.of("Asia/Dhaka")
    private val now = ZonedDateTime.of(2026, 12, 6, 10, 0, 0, 0, zone)

    private fun at(
        day: Int,
        hour: Int,
        minute: Int = 0,
    ) = ZonedDateTime.of(2026, 12, day, hour, minute, 0, 0, zone).toInstant().toEpochMilli()

    private fun time(millis: Long) = listTime(millis, now.toInstant().toEpochMilli(), zone, Locale.UK)

    @Test fun today_showsClockTime() = assertEquals("09:12", time(at(6, 9, 12)))

    @Test fun yesterday_showsYesterday() = assertEquals("Yesterday", time(at(5, 23, 59)))

    @Test fun thisWeek_showsWeekday() = assertEquals("Wed", time(at(2, 8)))

    @Test fun older_showsDayAndMonth() =
        assertEquals(
            "29 Nov",
            time(ZonedDateTime.of(2026, 11, 29, 9, 0, 0, 0, zone).toInstant().toEpochMilli()),
        )

    @Test fun initial_letterIsUppercased() = assertEquals("R", initialOf("rafi"))

    @Test fun initial_banglaLetterIsKept() = assertEquals("র", initialOf("রাফি"))

    @Test fun initial_numbersAndShortCodesUseHash() {
        assertEquals("#", initialOf("16216"))
        assertEquals("#", initialOf("+8801711000000"))
        assertEquals("#", initialOf("   "))
    }

    private fun stamp(millis: Long) = chatStamp(millis, now.toInstant().toEpochMilli(), zone, Locale.UK)

    @Test fun stamp_today() = assertEquals("Today 20:47", stamp(at(6, 20, 47)))

    @Test fun stamp_yesterday() = assertEquals("Yesterday 18:10", stamp(at(5, 18, 10)))

    @Test fun stamp_thisWeek() = assertEquals("Wed 09:30", stamp(at(2, 9, 30)))

    @Test fun taka_wholeAmountsHaveNoPoisha() = assertEquals("৳2,500", taka(250_000))

    @Test fun taka_groupsInLakhs() {
        assertEquals("৳999", taka(99_900))
        assertEquals("৳1,00,000", taka(10_000_000))
        assertEquals("৳12,34,56,789", taka(123_456_789_00))
    }

    @Test fun taka_keepsPoisha() {
        assertEquals("৳8,140.50", taka(814_050))
        assertEquals("৳0.05", taka(5))
    }

    @Test fun maskedNumber_hidesTheMiddle() {
        assertEquals("+880 1••• ••• 456", maskedNumber("01711000456"))
        assertEquals("+880 1••• ••• 456", maskedNumber("+8801811000456"))
    }

    @Test fun maskedNumber_leavesOthersAlone() {
        assertEquals("16216", maskedNumber("16216"))
        assertEquals("bKash", maskedNumber("bKash"))
    }
}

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
}

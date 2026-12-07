package io.github.saif64.bubble.schedule

import io.github.saif64.bubble.data.Repeat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class NextSendTest {
    private val dhaka = ZoneId.of("Asia/Dhaka")

    private fun at(
        day: Int,
        hour: Int,
        zone: ZoneId = dhaka,
    ) = ZonedDateTime.of(2026, 12, day, hour, 0, 0, 0, zone).toInstant().toEpochMilli()

    @Test fun oneOff_hasNoNext() = assertNull(nextSend(at(6, 8), Repeat.None, dhaka))

    @Test fun daily_andWeekly_keepTheClockTime() {
        assertEquals(at(7, 8), nextSend(at(6, 8), Repeat.Daily, dhaka))
        assertEquals(at(11, 18), nextSend(at(4, 18), Repeat.Weekly, dhaka))
    }

    @Test fun weekly_staysAt6pmAcrossDaylightSaving() {
        val london = ZoneId.of("Europe/London")
        val before = ZonedDateTime.of(2026, 3, 27, 18, 0, 0, 0, london).toInstant().toEpochMilli()
        val after = ZonedDateTime.of(2026, 4, 3, 18, 0, 0, 0, london).toInstant().toEpochMilli()
        assertEquals(after, nextSend(before, Repeat.Weekly, london))
    }
}

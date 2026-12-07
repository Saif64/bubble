package io.github.saif64.bubble.schedule

import io.github.saif64.bubble.data.Repeat
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale

class ScheduleFormatTest {
    private val zone = ZoneId.of("Asia/Dhaka")
    private val words = ScheduleWords("Today", "Tomorrow", "Every %1\$s", "Every day %1\$s")
    private val now = ZonedDateTime.of(2026, 12, 6, 22, 0, 0, 0, zone).toInstant().toEpochMilli()

    private fun label(
        day: Int,
        hour: Int,
        minute: Int = 0,
        repeat: Repeat = Repeat.None,
    ) = scheduleLabel(
        ZonedDateTime.of(2026, 12, day, hour, minute, 0, 0, zone).toInstant().toEpochMilli(),
        repeat,
        words,
        now,
        zone,
        Locale.US,
    )

    @Test fun oneOff_saysWhichDay() {
        assertEquals("Today 11:00 PM", label(6, 23))
        assertEquals("Tomorrow 8:00 AM", label(7, 8))
        assertEquals("Wed 9:30 AM", label(9, 9, 30))
        assertEquals("15 Dec 9:00 AM", label(15, 9))
    }

    @Test fun repeats_sayHowOften() {
        assertEquals("Every Fri 6:00 PM", label(11, 18, repeat = Repeat.Weekly))
        assertEquals("Every day 8:00 AM", label(7, 8, repeat = Repeat.Daily))
    }
}

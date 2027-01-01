package io.github.saif64.bubble.schedule

import io.github.saif64.bubble.data.Repeat
import io.github.saif64.bubble.screen.Kind
import io.github.saif64.bubble.testing.PHONE
import io.github.saif64.bubble.testing.PHONE_SMALL
import io.github.saif64.bubble.testing.Stage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScheduledScreenshotTest {
    @get:Rule
    val stage = Stage()

    // Fixed, so the sheet doesn't change with the time of day the test runs.
    private val times = listOf(1L, 2L, 3L)

    private fun label(time: Long) = listOf("Tonight 8:00 PM", "Tomorrow 8:00 AM", "Tomorrow 6:00 PM")[time.toInt() - 1]

    private val items =
        listOf(
            ScheduledItem(1, "Ammu", "Tomorrow 8:00 AM", "Happy birthday Ammu! 🎂", 0),
            ScheduledItem(2, "Office group", "Mon 9:30 AM", "Running late today, start without me", 0),
            ScheduledItem(3, "Rafi", "Every Fri 6 PM", "Football tonight?", 0, Repeat.Weekly),
        )

    private fun snap(
        items: List<ScheduledItem>,
        later: SendLater? = null,
        fontScale: Float = 1f,
    ) {
        val sheet = later?.packed(stage.res, times, ::label)
        stage.snap(Kind.Scheduled, scheduledRecord(items, sheet), fontScale = fontScale)
    }

    @Test
    @Config(qualifiers = PHONE)
    fun scheduled_412x915() = snap(items)

    @Test
    @Config(qualifiers = PHONE_SMALL)
    fun scheduled_360x800_font130() =
        snap(items + ScheduledItem(4, "আম্মু", "Not sent", "ওষুধ খেয়েছ?", 0, failed = true), fontScale = 1.3f)

    @Test
    @Config(qualifiers = PHONE)
    fun scheduled_412x915_empty() = snap(emptyList())

    @Test
    @Config(qualifiers = PHONE_SMALL)
    fun sendLater_360x800_font130() = snap(items, SendLater(1, Repeat.Weekly, editing = 1), fontScale = 1.3f)

    @Test
    @Config(qualifiers = PHONE)
    fun sendLater_412x915() = snap(items, SendLater(sendAt = 1))
}

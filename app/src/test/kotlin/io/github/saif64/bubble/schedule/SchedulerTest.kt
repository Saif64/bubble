package io.github.saif64.bubble.schedule

import androidx.room.Room
import io.github.saif64.bubble.data.BubbleDatabase
import io.github.saif64.bubble.data.Repeat
import io.github.saif64.bubble.data.ScheduleStatus
import io.github.saif64.bubble.data.ScheduledMessage
import io.github.saif64.bubble.sms.SmsSender
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** Robolectric has no SMS store, so every send fails: the case that must never lose a text. */
@RunWith(RobolectricTestRunner::class)
class SchedulerTest {
    private val context = RuntimeEnvironment.getApplication()
    private val db = Room.inMemoryDatabaseBuilder(context, BubbleDatabase::class.java).allowMainThreadQueries().build()
    private val now = 1_800_000_000_000L
    private val scheduler =
        Scheduler(context, db.scheduled(), SmsSender(context), Dispatchers.Unconfined, deliveryReports = { true }, clock = { now })

    @After fun close() = db.close()

    private fun message(
        sendAt: Long,
        repeat: Repeat = Repeat.None,
    ) = ScheduledMessage(recipients = "+8801700000000", body = "হ্যালো", subId = 1, sendAt = sendAt, repeat = repeat, threadId = 7)

    @Test
    fun aTextThatCantBeStoredStaysAsNotSent() =
        runBlocking {
            val id = scheduler.schedule(message(now))
            scheduler.sendDue()
            assertEquals(ScheduleStatus.Failed, scheduler.get(id)?.status)
            assertEquals(
                listOf(id),
                db
                    .scheduled()
                    .waiting()
                    .first()
                    .map { it.id },
            )
        }

    @Test
    fun aRepeatSkipsMissedTimesAndStaysPending() =
        runBlocking {
            val id = scheduler.schedule(message(now - 3 * DAY, Repeat.Daily))
            scheduler.sendDue()
            val after = scheduler.get(id)!!
            assertEquals(ScheduleStatus.Pending, after.status)
            assertTrue(after.sendAt > now && after.sendAt <= now + DAY)
        }

    @Test
    fun aFutureTextWaits() =
        runBlocking {
            val id = scheduler.schedule(message(now + DAY))
            scheduler.sendDue()
            assertEquals(ScheduleStatus.Pending, scheduler.get(id)?.status)
        }

    private companion object {
        const val DAY = 86_400_000L
    }
}

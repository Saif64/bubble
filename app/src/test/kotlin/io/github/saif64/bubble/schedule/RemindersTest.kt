package io.github.saif64.bubble.schedule

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationManager
import io.github.saif64.bubble.BubbleApp
import io.github.saif64.bubble.testing.FakeTelephony
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class RemindersTest {
    private val app = RuntimeEnvironment.getApplication() as BubbleApp
    private val store = FakeTelephony.install()
    private val reminders = app.graph.reminders
    private val alarms = shadowOf(app.getSystemService(AlarmManager::class.java))

    @Test
    fun aDueReminderComesBackOnce_andTheNextOneKeepsItsAlarm() =
        runBlocking {
            shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
            val due = store.sms("DESCO", "Pay by 20 Dec", 1_000)
            val later = store.sms("Rafi", "Call me", 2_000)
            val gone = store.sms("Ammu", "Deleted before its time", 3_000)
            val soon = System.currentTimeMillis() + 3_600_000
            reminders.set(due, store.thread("DESCO"), 5_000)
            reminders.set(gone, store.thread("Ammu"), 5_000)
            reminders.set(later, store.thread("Rafi"), soon)
            app.graph.messages.delete(listOf(gone))
            reminders.remindDue()
            val shown = shadowOf(app.getSystemService(NotificationManager::class.java)).allNotifications
            assertEquals(listOf("Pay by 20 Dec"), shown.map { it.extras.getCharSequence(Notification.EXTRA_TEXT).toString() })
            assertEquals(setOf(later), reminders.ids().first())
            assertEquals(soon, alarms.scheduledAlarms.single().triggerAtMs)
            reminders.cancel(later)
            assertEquals(0, alarms.scheduledAlarms.size)
        }
}

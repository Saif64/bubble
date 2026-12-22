package io.github.saif64.bubble.schedule

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import io.github.saif64.bubble.data.MessageRepository
import io.github.saif64.bubble.data.Reminder
import io.github.saif64.bubble.data.ReminderDao
import io.github.saif64.bubble.notify.Notifier
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * "Remind me" on a message: brings its notification back at a chosen time. One exact alarm is set, for the next
 * reminder only, and again after a reboot or update.
 */
class Reminders(
    private val context: Context,
    private val dao: ReminderDao,
    private val messages: MessageRepository,
    private val notifier: Notifier,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val alarms = context.getSystemService(AlarmManager::class.java)

    /** The messages waiting for their reminder, and when each rings. */
    fun times(): Flow<Map<Long, Long>> = dao.observe().map { list -> list.associate { it.messageId to it.at } }.distinctUntilChanged()

    /** The messages waiting for their reminder. */
    fun ids(): Flow<Set<Long>> = times().map { it.keys }.distinctUntilChanged()

    suspend fun set(
        messageId: Long,
        threadId: Long,
        at: Long,
    ) {
        dao.upsert(Reminder(messageId, threadId, at))
        arm()
    }

    suspend fun cancel(messageId: Long) {
        dao.delete(messageId)
        arm()
    }

    /** Announces what is due and sets the alarm for the next one. */
    suspend fun remindDue() {
        val now = clock()
        dao.all().filter { it.at <= now + SLACK_MS }.forEach { due ->
            dao.delete(due.messageId)
            // Deleted since, or its id taken by a text in another chat: nothing to bring back.
            messages.find(due.messageId)?.takeIf { it.threadId == due.threadId }?.let { notifier.onReminder(it) }
        }
        arm()
    }

    private suspend fun arm() {
        val next = dao.all().firstOrNull()
        val pending =
            PendingIntent.getBroadcast(
                context,
                0,
                Intent(context, ScheduleReceiver::class.java).setAction(ACTION_REMIND),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        when {
            next == null -> alarms.cancel(pending)
            alarms.canScheduleExactAlarms() -> alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.at, pending)
            else -> alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.at, pending)
        }
    }

    companion object {
        const val ACTION_REMIND = "io.github.saif64.bubble.REMIND"
        private const val SLACK_MS = 30_000L
    }
}

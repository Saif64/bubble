package io.github.saif64.bubble.schedule

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.saif64.bubble.BubbleApp
import io.github.saif64.bubble.data.Repeat
import io.github.saif64.bubble.data.ScheduleStatus
import io.github.saif64.bubble.data.ScheduledDao
import io.github.saif64.bubble.data.ScheduledMessage
import io.github.saif64.bubble.sms.SmsSender
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId

/** The next time a repeating text goes out after [sendAt], or null for one-off texts. Calendar-aware across DST. */
fun nextSend(
    sendAt: Long,
    repeat: Repeat,
    zone: ZoneId = ZoneId.systemDefault(),
): Long? {
    val at = Instant.ofEpochMilli(sendAt).atZone(zone)
    return when (repeat) {
        Repeat.None -> null
        Repeat.Daily -> at.plusDays(1)
        Repeat.Weekly -> at.plusWeeks(1)
    }?.toInstant()?.toEpochMilli()
}

/**
 * Sends scheduled texts on time (spec §8): one exact alarm per text (`USE_EXACT_ALARM`), re-armed after reboot and
 * update. A text whose time passed while the phone was off goes once and is marked "sent late".
 */
class Scheduler(
    private val context: Context,
    private val dao: ScheduledDao,
    private val sender: SmsSender,
    private val io: CoroutineDispatcher,
    private val deliveryReports: suspend () -> Boolean,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val alarms = context.getSystemService(AlarmManager::class.java)

    // An alarm and a boot broadcast can arrive together; without this a text could go twice.
    private val sending = Mutex()

    /** Texts still waiting, and ones that couldn't be sent. */
    fun waiting(): Flow<List<ScheduledMessage>> = dao.waiting()

    suspend fun get(id: Long) = dao.get(id)

    suspend fun schedule(message: ScheduledMessage): Long {
        val id = dao.insert(message)
        arm(message.copy(id = id))
        return id
    }

    /** Saves a changed time or repeat; a failed text is armed again. */
    suspend fun update(message: ScheduledMessage) {
        val pending = message.copy(status = ScheduleStatus.Pending)
        dao.upsert(pending)
        arm(pending)
    }

    suspend fun cancel(message: ScheduledMessage) {
        alarms.cancel(alarm(message.id))
        dao.delete(message)
    }

    /** Sends one text now, whatever its time. A repeating one keeps its schedule. */
    suspend fun sendNow(id: Long) =
        sending.withLock {
            val m = dao.get(id) ?: return@withLock
            if (m.repeat == Repeat.None) send(m, late = false) else transmit(m)
        }

    /** Sends everything due, and re-arms the rest (the alarm and boot entry point). */
    suspend fun sendDue() =
        sending.withLock {
            val now = clock()
            dao.allPending().forEach { m -> if (m.sendAt <= now + SLACK_MS) send(m, late = now - m.sendAt > LATE_MS) else arm(m) }
        }

    private suspend fun send(
        m: ScheduledMessage,
        late: Boolean,
    ) {
        val stored = transmit(m)
        val first = nextSend(m.sendAt, m.repeat)
        if (first == null) {
            alarms.cancel(alarm(m.id))
            val status =
                if (!stored) {
                    ScheduleStatus.Failed
                } else if (late) {
                    ScheduleStatus.SentLate
                } else {
                    ScheduleStatus.Sent
                }
            dao.upsert(m.copy(status = status))
        } else {
            // Repeats skip any times missed while the phone was off, rather than sending a burst.
            var next: Long = first
            while (next <= clock()) next = nextSend(next, m.repeat) ?: break
            update(m.copy(sendAt = next))
        }
    }

    /** False if the text couldn't even be stored, so nothing was sent. */
    private suspend fun transmit(m: ScheduledMessage): Boolean {
        val reports = deliveryReports()
        return withContext(io) {
            m.recipients
                .split(',')
                .filter(String::isNotBlank)
                .map { sender.send(it, m.body, m.subId, reports) }
                .firstOrNull() != null
        }
    }

    private fun arm(m: ScheduledMessage) {
        val pending = alarm(m.id)
        // USE_EXACT_ALARM is granted to SMS apps; the check keeps us safe if a phone revokes it.
        if (alarms.canScheduleExactAlarms()) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, m.sendAt, pending)
        } else {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, m.sendAt, pending)
        }
    }

    private fun alarm(id: Long): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            id.toInt(),
            Intent(context, ScheduleReceiver::class.java).setAction(ACTION_SEND_DUE),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    companion object {
        const val ACTION_SEND_DUE = "io.github.saif64.bubble.SEND_DUE"
        private const val SLACK_MS = 30_000L
        private const val LATE_MS = 5 * 60_000L
    }
}

/** Alarm, boot and update entry point: sends and reminds of what's due and re-arms the rest. Not exported (system broadcasts only). */
class ScheduleReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        if (intent.action !in ACTIONS) return
        val graph = (context.applicationContext as BubbleApp).graph
        val pending = goAsync()
        graph.scope.launch {
            try {
                if (intent.action != Reminders.ACTION_REMIND) graph.scheduler.sendDue()
                if (intent.action != Scheduler.ACTION_SEND_DUE) graph.reminders.remindDue()
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        val ACTIONS =
            setOf(Scheduler.ACTION_SEND_DUE, Reminders.ACTION_REMIND, Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED)
    }
}

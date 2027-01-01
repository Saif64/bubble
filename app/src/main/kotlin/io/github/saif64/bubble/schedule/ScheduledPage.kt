package io.github.saif64.bubble.schedule

import android.content.res.Resources
import io.github.saif64.bubble.R
import io.github.saif64.bubble.Route
import io.github.saif64.bubble.data.Repeat
import io.github.saif64.bubble.data.ScheduleStatus
import io.github.saif64.bubble.data.ScheduledMessage
import io.github.saif64.bubble.rust.Answer
import io.github.saif64.bubble.rust.Record
import io.github.saif64.bubble.rust.maybe
import io.github.saif64.bubble.rust.record
import io.github.saif64.bubble.screen.Kind
import io.github.saif64.bubble.screen.Page
import io.github.saif64.bubble.screen.Screens
import io.github.saif64.bubble.screen.Shared
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** One text that waits to go out. */
data class ScheduledItem(
    val id: Long,
    val name: String,
    val time: String,
    val body: String,
    val sendAt: Long,
    val repeat: Repeat = Repeat.None,
    val failed: Boolean = false,
)

/** Every text waiting to go out: a tap edits one, a swipe asks before it is cancelled. Its look is `rust/src/app/scheduled.rs`. */
internal class ScheduledPage(
    screens: Screens,
) : Page(screens, Route.Scheduled, Kind.Scheduled) {
    private val words = scheduleWords(activity.resources)
    private val notSent = activity.getString(R.string.schedule_not_sent)

    /** Null until they are read. */
    private val items =
        graph
            .scheduled()
            .map { it.map(::item) }
            .flowOn(graph.io)
            .stateIn(scope, SharingStarted.WhileSubscribed(), null)

    /** The one that a swipe asked to cancel. */
    private val cancelling = MutableStateFlow<Long?>(null)
    private val later = LaterSheet(this, ::change, { id -> graph.scope.launch { graph.scheduler.sendNow(id) } }, ::cancel)

    private fun item(m: ScheduledMessage): ScheduledItem {
        val failed = m.status == ScheduleStatus.Failed
        return ScheduledItem(
            id = m.id,
            name = graph.contacts.find(m.recipients).name ?: m.recipients,
            time = if (failed) notSent else scheduleLabel(m.sendAt, m.repeat, words),
            body = m.body,
            sendAt = m.sendAt,
            repeat = m.repeat,
            failed = failed,
        )
    }

    override fun start() {
        show(combine(items, later.chosen, cancelling, ::Triple)) { (items, later, cancelling) ->
            scheduledRecord(activity.resources, items, later, cancelling != null)
        }
    }

    // On the app's scope, so leaving the screen can't drop a change half done.

    private fun change(to: SendLater) {
        graph.scope.launch {
            val m = to.editing?.let { graph.scheduler.get(it) } ?: return@launch
            graph.scheduler.update(m.copy(sendAt = to.sendAt ?: m.sendAt, repeat = to.repeat))
        }
    }

    private fun cancel(id: Long) {
        graph.scope.launch { graph.scheduler.get(id)?.let { graph.scheduler.cancel(it) } }
    }

    /** As `Said` in `rust/src/app/scheduled.rs`. */
    override fun said(
        what: Int,
        with: Answer,
    ) {
        Shared.of(what)?.let { return later.said(it, with).let {} }
        when (what) {
            0 -> {
                back()
            }

            1 -> {
                val id = with.long()
                items.value?.find { it.id == id }?.let { later.chosen.value = SendLater(it.sendAt, it.repeat, it.id) }
            }

            2 -> {
                cancelling.value = with.long()
            }

            3 -> {
                cancelling.value?.let(::cancel)
                cancelling.value = null
            }

            4 -> {
                cancelling.value = null
            }
        }
    }
}

/** As `Scheduled::read` in `rust/src/app/scheduled.rs` reads it. */
internal fun scheduledRecord(
    res: Resources,
    items: List<ScheduledItem>?,
    later: SendLater? = null,
    cancelling: Boolean = false,
): Record =
    record(
        maybe(items?.let { all -> record(all.map { record(it.id, it.name, it.time, it.body, it.failed) }) }),
        maybe(later?.packed(res)),
        cancelling,
    )

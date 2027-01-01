package io.github.saif64.bubble.schedule

import android.content.res.Resources
import io.github.saif64.bubble.data.Repeat
import io.github.saif64.bubble.rust.Answer
import io.github.saif64.bubble.rust.Record
import io.github.saif64.bubble.rust.record
import io.github.saif64.bubble.screen.Page
import io.github.saif64.bubble.screen.Shared
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** The Send later sheet of a screen: what is chosen on it, and its taps. Saving, sending and deleting close it. */
internal class LaterSheet(
    private val page: Page,
    private val save: (SendLater) -> Unit,
    private val sendNow: (Long) -> Unit = {},
    private val delete: (Long) -> Unit = {},
) {
    /** Null while the sheet is closed. */
    val chosen = MutableStateFlow<SendLater?>(null)

    /** Opens it for a new text, on the first quick time. */
    fun open() {
        chosen.value = SendLater(sendAt = quickTimes().first())
    }

    /** True when [what] happened on this sheet. */
    fun said(
        what: Shared,
        with: Answer,
    ): Boolean {
        val later = chosen.value
        when (what) {
            Shared.LaterTime -> with.long().let { at -> chosen.update { it?.copy(sendAt = at) } }
            Shared.LaterPick -> later?.let(::pick)
            Shared.LaterRepeat -> with.int()?.let { i -> chosen.update { it?.copy(repeat = Repeat.entries[i]) } }
            Shared.LaterSave -> if (later?.sendAt != null) close { save(later) }
            Shared.LaterNow -> close { later?.editing?.let(sendNow) }
            Shared.LaterDelete -> close { later?.editing?.let(delete) }
            Shared.LaterClose -> close {}
            else -> return false
        }
        return true
    }

    private fun close(act: () -> Unit) {
        act()
        chosen.value = null
    }

    private fun pick(later: SendLater) =
        pickDateTime(page.activity, later.sendAt ?: (System.currentTimeMillis() + HOUR_MS)) { at ->
            chosen.update { it?.copy(sendAt = at) }
        }
}

/** As `Later` in `rust/src/app/sheets.rs` reads it. */
internal fun SendLater.packed(
    res: Resources,
    times: List<Long> = quickTimes(),
): Record {
    val words = scheduleWords(res)

    fun label(at: Long) = scheduleLabel(at, Repeat.None, words)
    return record(
        times.map { record(it, label(it)) },
        sendAt,
        sendAt?.takeIf { it !in times }?.let(::label),
        repeat.ordinal,
        editing != null,
    )
}

internal const val HOUR_MS = 3_600_000L

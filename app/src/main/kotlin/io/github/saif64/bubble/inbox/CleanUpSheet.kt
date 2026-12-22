package io.github.saif64.bubble.inbox

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.saif64.bubble.R
import io.github.saif64.bubble.design.BottomSheet
import io.github.saif64.bubble.design.BubbleColors
import io.github.saif64.bubble.design.Group
import io.github.saif64.bubble.design.GroupRow
import io.github.saif64.bubble.design.Note
import io.github.saif64.bubble.design.PrimaryButton
import io.github.saif64.bubble.design.Toggle
import io.github.saif64.bubble.smart.SmartCategory

/** "12 old offers" or "8 expired codes". */
@Composable
private fun countOf(
    kind: SmartCategory,
    count: Int,
) = pluralStringResource(if (kind == SmartCategory.Codes) R.plurals.clean_up_codes else R.plurals.clean_up_offers, count, count)

/** Offers first: there are more of them. */
private fun Map<SmartCategory, Int>.inOrder() = toList().sortedBy { (kind, _) -> kind == SmartCategory.Codes }

/** "12 old offers · 8 expired codes". */
@Composable
internal fun cleanUpLine(counts: Map<SmartCategory, Int>): String =
    counts.inOrder().map { (kind, count) -> countOf(kind, count) }.joinToString(" · ")

/** v2.8: which old texts go. No second question after it: Undo waits on the inbox. */
@Composable
internal fun BoxScope.CleanUpSheet(
    counts: Map<SmartCategory, Int>,
    onEvent: (InboxEvent) -> Unit,
) {
    var off by rememberSaveable { mutableStateOf(emptySet<SmartCategory>()) }
    val chosen = counts - off
    BottomSheet(onDismiss = { onEvent(InboxEvent.Dismiss) }, title = stringResource(R.string.clean_up_title)) {
        Group(Modifier.padding(horizontal = 12.dp)) {
            val rows = counts.inOrder()
            rows.forEachIndexed { i, (kind, count) ->
                val label = countOf(kind, count)
                GroupRow(
                    label,
                    last = i == rows.lastIndex,
                    trailing = { Toggle(kind !in off, { on -> off = if (on) off - kind else off + kind }, label) },
                )
            }
        }
        Note(stringResource(R.string.clean_up_note))
        val total = chosen.values.sum()
        PrimaryButton(
            pluralStringResource(R.plurals.clean_up_delete, total, total),
            onClick = { onEvent(InboxEvent.CleanUp(chosen.keys)) },
            modifier = Modifier.padding(horizontal = 16.dp),
            color = BubbleColors.Destructive,
            textColor = Color.White,
            enabled = total > 0,
        )
    }
}

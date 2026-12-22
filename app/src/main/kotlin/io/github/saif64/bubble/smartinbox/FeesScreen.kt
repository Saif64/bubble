package io.github.saif64.bubble.smartinbox

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.saif64.bubble.R
import io.github.saif64.bubble.design.BubbleColors
import io.github.saif64.bubble.design.BubbleIcons
import io.github.saif64.bubble.design.BubbleType
import io.github.saif64.bubble.design.EmptyState
import io.github.saif64.bubble.design.Note
import io.github.saif64.bubble.smart.FeeKind

/** The fees of one calendar year (v2.8), already formatted for display. */
data class FeesYear(
    val year: String,
    val total: String,
    /** Each kind with its sum; kinds without a fee aren't listed. */
    val kinds: List<Pair<FeeKind, String>>,
    /** The texts the fees were read from, newest first. */
    val rows: List<MoneyRow>,
)

/** This year's fees: the total and its kinds, then the texts they came from. [fees] is null until they are read. */
@Composable
fun FeesScreen(
    fees: FeesYear?,
    onOpen: (Long) -> Unit,
    onBack: () -> Unit,
) {
    val emptyTitle = stringResource(R.string.fees_empty_title)
    val emptyBody = stringResource(R.string.fees_empty_body)
    SmartPage(stringResource(R.string.fees_title), onBack) {
        if (fees == null) return@SmartPage
        if (fees.rows.isEmpty()) {
            item(key = "empty") { EmptyState(BubbleIcons.Bill, emptyTitle, emptyBody) }
            return@SmartPage
        }
        item(key = "year") {
            SmartCard {
                Text(fees.year, style = SmallText, color = BubbleColors.TextSecondary)
                Text(
                    fees.total,
                    style = BubbleType.Default.copy(fontSize = 20.sp, fontWeight = FontWeight.Bold),
                    color = BubbleColors.TextPrimary,
                    modifier = Modifier.padding(top = 6.dp, bottom = 4.dp),
                )
                fees.kinds.forEach { (kind, amount) -> KindLine(stringResource(labelOf(kind)), amount) }
            }
        }
        items(fees.rows, key = { it.id }) { MoneyTextRow(it, onOpen) }
        item(key = "note") { Note(stringResource(R.string.fees_note), Modifier.padding(top = 8.dp).navigationBarsPadding()) }
    }
}

@Composable
private fun KindLine(
    label: String,
    amount: String,
) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, style = BubbleType.Default, color = BubbleColors.TextSecondary, modifier = Modifier.weight(1f))
        Text(amount, style = BubbleType.Default.copy(fontWeight = FontWeight.SemiBold), color = BubbleColors.TextPrimary)
    }
}

private fun labelOf(kind: FeeKind): Int =
    when (kind) {
        FeeKind.Card -> R.string.fees_card
        FeeKind.Sms -> R.string.fees_sms
        FeeKind.Excise -> R.string.fees_excise
        FeeKind.Account -> R.string.fees_account
        FeeKind.Transfer -> R.string.fees_transfer
    }

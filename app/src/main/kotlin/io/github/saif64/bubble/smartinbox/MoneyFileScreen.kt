package io.github.saif64.bubble.smartinbox

import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.saif64.bubble.R
import io.github.saif64.bubble.design.BubbleColors
import io.github.saif64.bubble.design.BubbleIcons
import io.github.saif64.bubble.design.Group
import io.github.saif64.bubble.design.GroupRow
import io.github.saif64.bubble.design.Note
import io.github.saif64.bubble.design.PrimaryButton
import io.github.saif64.bubble.smart.MoneyFile
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** Which money texts go into the file (v2.8): a quick choice or two days. [count] is null until the texts are read. */
@Composable
fun MoneyFileScreen(
    range: Pair<LocalDate, LocalDate>,
    count: Int?,
    onRange: (Pair<LocalDate, LocalDate>) -> Unit,
    onPickFrom: () -> Unit,
    onPickTo: () -> Unit,
    onSave: () -> Unit,
    onBack: () -> Unit,
    today: LocalDate = LocalDate.now(),
) {
    val day = DateTimeFormatter.ofPattern("d MMM yyyy", LocalConfiguration.current.locales[0])
    SmartPage(stringResource(R.string.file_title), onBack) {
        item(key = "quick") {
            val names = listOf(R.string.file_this_month, R.string.file_last_month, R.string.file_this_year, R.string.file_last_year)
            val ranges = MoneyFile.quickRanges(today)
            // In January this month and this year are the same days: the one tapped has the tick.
            var picked by rememberSaveable { mutableStateOf(names.first()) }
            Group {
                names.zip(ranges).forEach { (name, days) ->
                    GroupRow(
                        stringResource(name),
                        onClick = {
                            picked = name
                            onRange(days)
                        },
                        last = name == names.last(),
                        trailing = { if (days == range && (name == picked || ranges.count { it == range } == 1)) Check() },
                    )
                }
            }
        }
        item(key = "days") {
            Group {
                GroupRow(stringResource(R.string.file_from), onClick = onPickFrom, value = range.first.format(day), chevron = true)
                GroupRow(
                    stringResource(R.string.file_to),
                    onClick = onPickTo,
                    value = range.second.format(day),
                    chevron = true,
                    last = true,
                )
            }
        }
        item(key = "save") {
            Note(count?.let { pluralStringResource(R.plurals.file_texts, it, it) }.orEmpty())
            PrimaryButton(
                stringResource(R.string.schedule_save),
                onSave,
                Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                enabled = count != null && count > 0,
            )
            Note(stringResource(R.string.file_note), Modifier.navigationBarsPadding())
        }
    }
}

@Composable
private fun Check() = Icon(painterResource(BubbleIcons.Check), null, tint = BubbleColors.Accent, modifier = Modifier.size(18.dp))

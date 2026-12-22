package io.github.saif64.bubble.smartinbox

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.saif64.bubble.AppGraph
import io.github.saif64.bubble.R
import io.github.saif64.bubble.notify.copyText
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
private fun smartLists(graph: AppGraph): SmartListsViewModel {
    val resources = LocalResources.current
    val words =
        SmartWords(
            today = stringResource(R.string.time_today),
            yesterday = stringResource(R.string.time_yesterday),
            received = stringResource(R.string.money_received),
            paid = stringResource(R.string.money_paid),
            notice = stringResource(R.string.money_notice),
            monthSoFar = { resources.getString(R.string.money_month, it) },
            monthName = {
                Instant
                    .ofEpochMilli(
                        it,
                    ).atZone(ZoneId.systemDefault())
                    .format(DateTimeFormatter.ofPattern("MMMM", Locale.getDefault()))
            },
        )
    return viewModel { SmartListsViewModel(graph.smart, graph.settings, graph.contacts, words, graph.io) }
}

/** Screen 7. Copy puts the code on the clipboard as ASCII digits, marked sensitive. */
@Composable
fun CodesRoute(
    graph: AppGraph,
    onOpen: (Long) -> Unit,
    onBack: () -> Unit,
    onFilter: () -> Unit,
) {
    val vm = smartLists(graph)
    val cards by vm.codes.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val label = stringResource(R.string.notify_code_label)
    val note =
        if (settings.codeHours == 0) {
            stringResource(R.string.codes_note_never)
        } else {
            stringResource(R.string.codes_note, pluralStringResource(R.plurals.window_hours, settings.codeHours, settings.codeHours))
        }
    CodesScreen(cards, note, { copyText(context, label, it.code, sensitive = true) }, onOpen, onBack, onFilter)
}

/** What banks and wallets took this year, from the card at the end of Money (v2.8). */
@Composable
fun FeesRoute(
    graph: AppGraph,
    onOpen: (Long) -> Unit,
    onBack: () -> Unit,
) {
    val fees by smartLists(graph).fees.collectAsStateWithLifecycle()
    FeesScreen(fees, onOpen, onBack)
}

/** The services that charge, from the same card (v2.8). Stop only fills in a message: the user sends it. */
@Composable
fun PaidServicesRoute(
    graph: AppGraph,
    onOpen: (Long) -> Unit,
    onStop: (StopText) -> Unit,
    onBack: () -> Unit,
) {
    val yesterday = stringResource(R.string.time_yesterday)
    val vm =
        viewModel {
            PaidServicesViewModel(
                graph.messages,
                graph.hidden,
                graph.blocks,
                graph.contacts,
                yesterday,
                graph.io,
                graph::paidServices,
            )
        }
    val rows by vm.rows.collectAsStateWithLifecycle()
    PaidServicesScreen(rows, onOpen, onStop, onBack)
}

/** Screen 8. */
@Composable
fun MoneyRoute(
    graph: AppGraph,
    onOpen: (Long) -> Unit,
    onBack: () -> Unit,
    onFilter: () -> Unit,
) {
    val vm = smartLists(graph)
    val money by vm.money.collectAsStateWithLifecycle()
    MoneyScreen(money.first, money.second, onOpen, onBack, onFilter)
}

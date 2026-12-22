package io.github.saif64.bubble.smartinbox

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.saif64.bubble.data.BlockRepository
import io.github.saif64.bubble.data.ContactLookup
import io.github.saif64.bubble.data.HiddenRepository
import io.github.saif64.bubble.data.MessageRepository
import io.github.saif64.bubble.data.PaidServiceText
import io.github.saif64.bubble.design.listTime
import io.github.saif64.bubble.design.taka
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn

/** The services that charge (v2.8), read again when a text comes or goes and when something is hidden or blocked. */
class PaidServicesViewModel(
    messages: MessageRepository,
    hidden: HiddenRepository,
    blocks: BlockRepository,
    private val contacts: ContactLookup,
    private val yesterday: String,
    io: CoroutineDispatcher,
    paidServices: suspend () -> List<PaidServiceText>,
) : ViewModel() {
    /** Null until read, so the page never says "none" too early. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val rows: StateFlow<List<PaidServiceRow>?> =
        combine(messages.counts(), hidden.items(), blocks.rules()) { _, _, _ -> }
            .mapLatest {
                try {
                    paidServices().map(::row)
                } catch (e: SecurityException) {
                    // Not the default SMS app: nothing to read.
                    emptyList()
                }
            }.flowOn(io)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private fun row(text: PaidServiceText): PaidServiceRow {
        val (m, service) = text
        val sender = contacts.find(m.address).name ?: m.address
        return PaidServiceRow(
            threadId = m.threadId,
            id = m.id,
            sender = sender,
            name = service.name ?: sender,
            cost = service.costMinor?.let(::taka),
            period = service.period,
            date = listTime(m.date, yesterday = yesterday),
            stop = if (service.canStop) StopText(service.stopNumber.orEmpty(), service.stopText.orEmpty()) else null,
        )
    }
}

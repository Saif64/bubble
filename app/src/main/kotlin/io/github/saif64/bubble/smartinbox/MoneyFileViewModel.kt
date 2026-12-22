package io.github.saif64.bubble.smartinbox

import android.content.ContentResolver
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.saif64.bubble.data.ContactLookup
import io.github.saif64.bubble.data.SmartMessage
import io.github.saif64.bubble.data.SmartRepository
import io.github.saif64.bubble.data.deliveredOnce
import io.github.saif64.bubble.smart.MoneyDirection
import io.github.saif64.bubble.smart.MoneyFile
import io.github.saif64.bubble.smart.MoneyFileRow
import io.github.saif64.bubble.smart.ReceiptParser
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** The money texts saved as a file (v2.8). Texts without an amount or a direction have nothing to add up and stay out. */
class MoneyFileViewModel(
    private val smart: SmartRepository,
    private val contacts: ContactLookup,
    private val resolver: ContentResolver,
    private val io: CoroutineDispatcher,
) : ViewModel() {
    /** The day of every text that can go into a file; null until they are read. */
    val days: StateFlow<List<LocalDate>?> =
        smart
            .money()
            .map { list -> forFile(list).map(::dayOf) }
            .flowOn(io)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Writes the texts of [from] to [to], both whole days, and tells [onDone] whether it worked. Leaving the page doesn't stop it. */
    fun save(
        uri: Uri,
        from: LocalDate,
        to: LocalDate,
        onDone: (Boolean) -> Unit,
    ) {
        viewModelScope.launch { onDone(write(uri, from, to)) }
    }

    suspend fun write(
        uri: Uri,
        from: LocalDate,
        to: LocalDate,
    ): Boolean =
        withContext(io) {
            val texts = forFile(smart.money().first()).filter { dayOf(it) in from..to }
            // Oldest first, as a statement reads.
            val csv = MoneyFile.csv(texts.asReversed().map(::row))
            try {
                // "t": a longer file that is overwritten leaves nothing behind.
                val out = resolver.openOutputStream(uri, "wt")
                out?.use { it.write(csv.toByteArray()) }
                out != null
            } catch (e: IOException) {
                false
            } catch (e: SecurityException) {
                false
            }
        }

    private fun forFile(texts: List<SmartMessage>) =
        texts.filter { it.meta.amountMinor != null && it.meta.direction != null }.deliveredOnce { it.message }

    private fun dayOf(s: SmartMessage): LocalDate = Instant.ofEpochMilli(s.message.date).atZone(ZoneId.systemDefault()).toLocalDate()

    private fun row(s: SmartMessage): MoneyFileRow {
        val m = s.message
        val receipt = ReceiptParser.parse(m.body)
        return MoneyFileRow(
            date = m.date,
            from = contacts.find(m.address).name ?: m.address,
            what = moneyKind(m.body),
            amountMinor = s.meta.amountMinor ?: 0,
            incoming = s.meta.direction == MoneyDirection.In.name,
            feeMinor = receipt.feeMinor,
            balanceMinor = receipt.balanceMinor,
            party = receipt.party,
            trxId = receipt.trxId,
        )
    }
}

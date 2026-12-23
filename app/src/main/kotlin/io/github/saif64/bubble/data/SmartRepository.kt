package io.github.saif64.bubble.data

import io.github.saif64.bubble.smart.Fee
import io.github.saif64.bubble.smart.Fees
import io.github.saif64.bubble.smart.MoneyDirection
import io.github.saif64.bubble.smart.Senders
import io.github.saif64.bubble.smart.SmartCategory
import io.github.saif64.bubble.smart.Upcoming
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** A classified SMS with its message: one row of Codes or Money. */
data class SmartMessage(
    val meta: MessageMeta,
    val message: Message,
)

/** One line of Coming up (v2.6): what a sender's texts say of a day ahead. */
data class UpcomingText(
    /** The newest of the texts. */
    val message: Message,
    val what: Upcoming,
    /** Every text the line is read from, newest first: a reminder may be on any of them. */
    val ids: List<Long> = listOf(message.id),
    /** When the first of them came: a payment since then settles the bill. */
    val since: Long = message.date,
)

/**
 * Texts of one sender about the same day are one line, led by the newest: a second notice often leaves the amount out.
 * Two different amounts are two bills. [newestFirst] keeps its order.
 */
fun oneLineEach(newestFirst: List<UpcomingText>): List<UpcomingText> =
    newestFirst.fold(emptyList()) { lines, older ->
        val same =
            lines.find {
                it.message.address == older.message.address && it.what.kind == older.what.kind && it.what.day == older.what.day &&
                    (it.what.amountMinor == null || older.what.amountMinor == null || it.what.amountMinor == older.what.amountMinor)
            } ?: return@fold lines + older
        val merged =
            same.copy(
                what = same.what.copy(amountMinor = same.what.amountMinor ?: older.what.amountMinor),
                ids = same.ids + older.ids,
                since = older.since,
            )
        lines.map { if (it === same) merged else it }
    }

/** A money text and the fees it says were taken (v2.8). */
data class FeeText(
    val message: Message,
    val fees: List<Fee>,
)

/** Operators sometimes deliver a text twice on a day; its money moved once (v2.8). */
internal fun <T> List<T>.deliveredOnce(message: (T) -> Message): List<T> =
    distinctBy {
        val m = message(it)
        Triple(m.address, m.body, Instant.ofEpochMilli(m.date).atZone(ZoneId.systemDefault()).toLocalDate())
    }

/** This month's money in and out, in poisha. */
data class MoneyTotals(
    val moneyIn: Long = 0,
    val moneyOut: Long = 0,
)

/** The smart inbox (spec §10) over what the indexer filed in `message_meta`. */
class SmartRepository(
    private val dao: MessageMetaDao,
    private val overrides: CategoryOverrideDao,
    private val messages: MessageRepository,
    private val settings: SettingsRepository,
    private val io: CoroutineDispatcher,
) {
    /** Each chat's category: its newest received text's, with switched-off categories counted as People. */
    fun threadCategories(): Flow<Map<Long, String>> =
        combine(dao.newestCategories().distinctUntilChanged(), settings.settings) { newest, s ->
            newest.associate { it.threadId to effective(it.category, s) }
        }.distinctUntilChanged().flowOn(io)

    /** Each chat's newest payment, by thread. */
    fun latestPayments(): Flow<Map<Long, ThreadPayment>> =
        dao
            .newestPayments()
            .distinctUntilChanged()
            .map { list -> list.associateBy { it.threadId } }
            .flowOn(io)

    /** This calendar month's money in and out. */
    fun thisMonth(): Flow<MoneyTotals> =
        flow { emitAll(dao.moneySince(monthStart(System.currentTimeMillis()))) }
            .distinctUntilChanged()
            .map { list ->
                fun total(d: MoneyDirection) = list.find { it.direction == d.name }?.total ?: 0
                MoneyTotals(total(MoneyDirection.In), total(MoneyDirection.Out))
            }.flowOn(io)

    /**
     * Money today (ADR-016): every bank text filed today, with its words from Android's store, and [newest] added when
     * the index doesn't have it yet. A text whose words can't be read still gets its row, with its sender and amount.
     */
    suspend fun moneyDay(
        now: Long,
        newest: MoneyItem? = null,
    ): MoneyDay =
        withContext(io) {
            val filed = dao.moneyTextsSince(dayStart(now)).filter { newest == null || it.providerId != newest.providerId }
            val texts = runCatching { messages.byIds(filed.map { it.providerId }) }.getOrDefault(emptyList()).associateBy { it.id }
            val items =
                filed.map { f ->
                    val m = texts[f.providerId]
                    MoneyItem(
                        providerId = f.providerId,
                        threadId = f.threadId,
                        address = m?.address ?: f.counterparty.orEmpty(),
                        body = m?.body.orEmpty(),
                        date = f.date,
                        amountMinor = f.amountMinor,
                        direction = MoneyDirection.entries.find { it.name == f.direction },
                        counterparty = f.counterparty,
                    )
                }
            MoneyDay.of(items, newest)
        }

    /** The chats with a bank text today, for Mark read on Money today. */
    suspend fun moneyThreadsToday(now: Long = System.currentTimeMillis()): List<Long> =
        withContext(io) { dao.moneyThreadsSince(dayStart(now)) }

    /** True when exactly this amount has gone out since: the bill that asked for it is paid. */
    suspend fun paidSince(
        amountMinor: Long,
        since: Long,
    ): Boolean = dao.paidSince(amountMinor, since)

    /** Those of [texts] filed under Money, which leaves hidden and blocked ones out. */
    suspend fun moneyAmong(texts: List<Message>): List<Message> =
        texts.filter { dao.get("sms", it.id)?.category == SmartCategory.Money.name }

    /** The few newest codes, for the inbox's ticket. */
    fun newestCodes(): Flow<List<SmartMessage>> = withMessages(dao.newestCodes())

    /** Codes, newest first. */
    fun codes(): Flow<List<SmartMessage>> = withMessages(dao.filedUnder(SmartCategory.Codes.name))

    /** Money texts, newest first. */
    fun money(): Flow<List<SmartMessage>> = withMessages(dao.filedUnder(SmartCategory.Money.name))

    /** The texts of this calendar year that say a fee was taken, newest first (v2.8). */
    fun feesThisYear(): Flow<List<FeeText>> =
        money()
            .map { list ->
                val zone = ZoneId.systemDefault()

                fun day(m: Message) = Instant.ofEpochMilli(m.date).atZone(zone).toLocalDate()
                val year = LocalDate.now(zone).year
                list
                    .map { it.message }
                    .filter { day(it).year == year }
                    .deliveredOnce { it }
                    .map { FeeText(it, Fees.read(it.body)) }
                    .filter { it.fees.isNotEmpty() }
            }.flowOn(io)

    private fun withMessages(filed: Flow<List<MessageMeta>>): Flow<List<SmartMessage>> =
        filed
            .distinctUntilChanged()
            .map { metas ->
                val wanted = metas.associateBy { it.providerId }
                messages.byIds(wanted.keys).sortedByDescending { it.date }.mapNotNull { m -> wanted[m.id]?.let { SmartMessage(it, m) } }
            }.flowOn(io)

    /** Goes off whenever a text is filed, moved, hidden or gone: time to read [expired] again. */
    fun filed(): Flow<Int> = dao.filed()

    /** Codes and promos past their deletion window (spec §12), by kind; with [only], just the texts it picks. */
    suspend fun expired(
        s: AppSettings,
        now: Long,
        only: (SmartCategory, Message) -> Boolean = { _, _ -> true },
    ): Map<SmartCategory, List<Long>> =
        withContext(io) {
            mapOf(
                SmartCategory.Codes to older(SmartCategory.Codes, s.codeHours * HOUR_MS, now, only),
                SmartCategory.Promos to older(SmartCategory.Promos, s.promoDays * 24 * HOUR_MS, now, only),
            ).filterValues { it.isNotEmpty() }
        }

    private suspend fun older(
        category: SmartCategory,
        windowMs: Long,
        now: Long,
        only: (SmartCategory, Message) -> Boolean,
    ): List<Long> {
        if (windowMs <= 0) return emptyList()
        // MMS (negative ids) are never deleted automatically: on some phones that is years of imported history.
        val ids = dao.inCategory(category.name).map { it.providerId }.filter { it > 0 }
        return messages
            .byIds(ids)
            .filter { now - it.date > windowMs }
            // A person's "gate code 4821" is filed as a code, and is theirs to keep.
            .filter { category != SmartCategory.Codes || Senders.isAlphanumeric(it.address) || Senders.isShortCode(it.address) }
            .filter { only(category, it) }
            .map { it.id }
    }

    /** "Move to …": this sender's texts are filed under [category] from now on. The caller refiles the earlier ones. */
    suspend fun move(
        addresses: Collection<String>,
        category: SmartCategory,
    ) = addresses.forEach { overrides.upsert(CategoryOverride(it, category.name)) }

    /** The senders the user has filed with "Move to …". */
    fun movedSenders(): Flow<Set<String>> = overrides.observe().map { list -> list.mapTo(HashSet()) { it.address } }

    /** The user's categories by sender, which win over the classifier. */
    suspend fun overrides(): Map<String, String> = overrides.all().associate { it.address to it.category }

    companion object {
        /** Texts from blocked numbers or with blocked words: filed under Spam & blocked, never announced. */
        const val BLOCKED = "Blocked"

        /** Hidden texts (ADR-014): in no list, ticket or total. */
        const val HIDDEN = "Hidden"
        private const val HOUR_MS = 60 * 60 * 1000L

        /** Midnight at the start of the day [now] falls in. */
        fun dayStart(
            now: Long,
            zone: ZoneId = ZoneId.systemDefault(),
        ): Long =
            Instant
                .ofEpochMilli(now)
                .atZone(zone)
                .toLocalDate()
                .atStartOfDay(zone)
                .toInstant()
                .toEpochMilli()

        /** Midnight on the first of the month [now] falls in. */
        fun monthStart(
            now: Long,
            zone: ZoneId = ZoneId.systemDefault(),
        ): Long =
            Instant
                .ofEpochMilli(now)
                .atZone(zone)
                .toLocalDate()
                .withDayOfMonth(1)
                .atStartOfDay(zone)
                .toInstant()
                .toEpochMilli()

        fun effective(
            category: String,
            s: AppSettings,
        ): String =
            when (category) {
                SmartCategory.Codes.name -> if (s.smartCodes) category else SmartCategory.People.name
                SmartCategory.Money.name -> if (s.smartMoney) category else SmartCategory.People.name
                SmartCategory.Promos.name -> if (s.smartPromos) category else SmartCategory.People.name
                SmartCategory.Unknown.name -> if (s.smartUnknown) category else SmartCategory.People.name
                else -> category
            }
    }
}

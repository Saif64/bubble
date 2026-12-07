package io.github.saif64.bubble.data

import io.github.saif64.bubble.smart.SmartCategory
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/** A classified SMS with its message: one row of Codes or Money. */
data class SmartMessage(
    val meta: MessageMeta,
    val message: Message,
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
        combine(dao.classified(), settings.settings) { metas, s ->
            val byId = metas.associateBy { it.providerId }
            val result = HashMap<Long, String>()
            for ((id, thread) in messages.incomingThreads()) {
                if (thread in result) continue
                byId[id]?.category?.let { result[thread] = effective(it, s) }
            }
            result
        }.flowOn(io)

    /** Codes, newest first. */
    fun codes(): Flow<List<SmartMessage>> = category(SmartCategory.Codes.name)

    /** Money texts, newest first. */
    fun money(): Flow<List<SmartMessage>> = category(SmartCategory.Money.name)

    private fun category(name: String): Flow<List<SmartMessage>> =
        dao
            .classified()
            .map { metas ->
                val wanted = metas.filter { it.category == name }.associateBy { it.providerId }
                messages.byIds(wanted.keys).sortedByDescending { it.date }.mapNotNull { m -> wanted[m.id]?.let { SmartMessage(it, m) } }
            }.flowOn(io)

    /** Codes and promos past their deletion window (spec §12), by kind. */
    suspend fun expired(
        s: AppSettings,
        now: Long,
    ): Map<SmartCategory, List<Long>> =
        withContext(io) {
            mapOf(
                SmartCategory.Codes to older(SmartCategory.Codes, s.codeHours * HOUR_MS, now),
                SmartCategory.Promos to older(SmartCategory.Promos, s.promoDays * 24 * HOUR_MS, now),
            ).filterValues { it.isNotEmpty() }
        }

    private suspend fun older(
        category: SmartCategory,
        windowMs: Long,
        now: Long,
    ): List<Long> {
        if (windowMs <= 0) return emptyList()
        // MMS (negative ids) are never deleted automatically: on some phones that is years of imported history.
        val ids = dao.inCategory(category.name).map { it.providerId }.filter { it > 0 }
        return messages.byIds(ids).filter { now - it.date > windowMs }.map { it.id }
    }

    /** "Move to People": this sender's texts, past and future, are People from now on. */
    suspend fun moveToPeople(addresses: Collection<String>) =
        addresses.forEach {
            overrides.upsert(CategoryOverride(it, SmartCategory.People.name))
            dao.refile(it, SmartCategory.People.name)
        }

    /** The user's categories by sender, which win over the classifier. */
    suspend fun overrides(): Map<String, String> = overrides.all().associate { it.address to it.category }

    /** Deletes [ids] from the provider and the smart inbox. */
    suspend fun delete(ids: List<Long>) {
        ids.forEach { messages.delete(it) }
        dao.delete(ids)
    }

    companion object {
        /** Texts from blocked numbers or with blocked words: filed under Spam & blocked, never announced. */
        const val BLOCKED = "Blocked"
        private const val HOUR_MS = 60 * 60 * 1000L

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

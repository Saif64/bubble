package io.github.saif64.bubble.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Per-message extras in Room: reactions kept on this phone (slice 8), smart categories later. */
class MessageMetaRepository(
    private val dao: MessageMetaDao,
) {
    /** Reactions kept on this phone, by SMS id. */
    fun localReactions(): Flow<Map<Long, String>> =
        dao.reactions().map { list ->
            list.filter { it.kind == SMS }.associate {
                it.providerId to
                    it.reaction.orEmpty()
            }
        }

    /** The smart category the indexer filed an SMS under, or null. */
    suspend fun category(smsId: Long): String? = dao.get(SMS, smsId)?.category

    suspend fun setReaction(
        smsId: Long,
        emoji: String,
    ) = dao.upsert((dao.get(SMS, smsId) ?: MessageMeta(SMS, smsId)).copy(reaction = emoji))

    private companion object {
        const val SMS = "sms"
    }
}

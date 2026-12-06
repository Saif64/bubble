package io.github.saif64.bubble.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Pins, mute and per-person colour for each thread, stored in Room. */
class ThreadPrefsRepository(
    private val dao: ThreadPrefsDao,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    fun observe(threadId: Long): Flow<ThreadPrefs> = dao.observe(threadId).map { it ?: ThreadPrefs(threadId) }

    /** Pinned thread ids, in the order they were pinned. */
    fun pinned(): Flow<List<Long>> = dao.pinned()

    /** Muted thread ids. */
    fun muted(): Flow<List<Long>> = dao.muted()

    suspend fun isMuted(threadId: Long): Boolean = dao.get(threadId)?.mutedUntil?.let { it > clock() } ?: false

    suspend fun setPinned(
        threadId: Long,
        pinned: Boolean,
    ) = update(threadId) { it.copy(pinnedAt = if (pinned) clock() else null) }

    /** Mutes until switched back on (the profile's Mute toggles it). */
    suspend fun setMuted(
        threadId: Long,
        muted: Boolean,
    ) = update(threadId) { it.copy(mutedUntil = if (muted) Long.MAX_VALUE else null) }

    suspend fun setBubbleColor(
        threadId: Long,
        argb: Int?,
    ) = update(threadId) { it.copy(bubbleColor = argb) }

    private suspend fun update(
        threadId: Long,
        change: (ThreadPrefs) -> ThreadPrefs,
    ) = dao.upsert(change(dao.get(threadId) ?: ThreadPrefs(threadId)))
}

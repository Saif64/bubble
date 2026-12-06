package io.github.saif64.bubble.data

import androidx.room.Room
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class PrefsRepositoryTest {
    private val db =
        Room
            .inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), BubbleDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    private var now = 1_000L
    private val prefs = ThreadPrefsRepository(db.threadPrefs()) { now++ }
    private val blocks = BlockRepository(db.blockRules())

    @After fun close() = db.close()

    @Test fun pins_keepTheOrderTheyWerePinnedIn() =
        runBlocking {
            prefs.setPinned(3, true)
            prefs.setPinned(1, true)
            prefs.setPinned(2, true)
            prefs.setPinned(3, false)
            assertEquals(listOf(1L, 2L), prefs.pinned().first())
        }

    @Test fun mute_isRememberedAndUndone() =
        runBlocking {
            prefs.setMuted(5, true)
            assertTrue(prefs.isMuted(5))
            prefs.setMuted(5, false)
            assertFalse(prefs.isMuted(5))
            assertFalse(prefs.isMuted(6))
        }

    @Test fun settingOnePref_keepsTheOthers() =
        runBlocking {
            prefs.setPinned(7, true)
            prefs.setBubbleColor(7, 0xFF0A84FF.toInt())
            val saved = prefs.observe(7).first()
            assertEquals(0xFF0A84FF.toInt(), saved.bubbleColor)
            assertTrue(saved.pinnedAt != null)
        }

    @Test fun blockedNumber_matchesOtherSpellings_andUnblocks() =
        runBlocking {
            blocks.block(BlockType.Number, "01711000456")
            blocks.block(BlockType.Word, "লটারি")
            assertTrue(blocks.isBlocked("+8801711000456", "hi"))
            assertTrue(blocks.isBlocked("01811000000", "আপনি লটারি জিতেছেন"))
            blocks.unblockNumber("+880 1711 000456")
            assertFalse(blocks.isNumberBlocked("01711000456"))
            assertEquals(1, blocks.rules().first().size)
        }

    @Test fun moveToPeople_refilesPastTexts_andIsRemembered() =
        runBlocking {
            val meta = db.messageMeta()
            meta.upsertAll(
                listOf(
                    MessageMeta("sms", 1, category = "Codes", counterparty = "01711000456"),
                    MessageMeta("sms", 2, category = "Promos", counterparty = "Daraz"),
                ),
            )
            val smart =
                SmartRepository(
                    meta,
                    db.categoryOverrides(),
                    MessageRepository(RuntimeEnvironment.getApplication().contentResolver, kotlinx.coroutines.Dispatchers.Unconfined),
                    SettingsRepository(RuntimeEnvironment.getApplication()),
                    kotlinx.coroutines.Dispatchers.Unconfined,
                )
            smart.moveToPeople(listOf("01711000456"))
            assertEquals(
                listOf("People", "Promos"),
                meta
                    .classified()
                    .first()
                    .sortedBy { it.providerId }
                    .map { it.category },
            )
            assertEquals(mapOf("01711000456" to "People"), smart.overrides())
        }
}

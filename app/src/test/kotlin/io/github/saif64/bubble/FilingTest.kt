package io.github.saif64.bubble

import io.github.saif64.bubble.smart.SmartCategory
import io.github.saif64.bubble.testing.FakeTelephony
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** Where the app files a chat, through the real classifier, index and database. */
@RunWith(RobolectricTestRunner::class)
class FilingTest {
    private val store = FakeTelephony.install()
    private val graph = (RuntimeEnvironment.getApplication() as BubbleApp).graph

    private suspend fun category(address: String) = graph.smart.threadCategories().first()[store.thread(address)]

    @Test fun moveToPeople_refilesPastTexts_andIsRemembered() =
        runBlocking {
            store.sms("26969", "You have won a free 1GB pack!", 1_000)
            store.sms("Shwapno", "Shop above Tk 1000 and win a gift voucher! Offer till 15 Dec.", 1_000)
            graph.search.sync()
            assertEquals("Promos", category("26969"))
            graph.smart.move(listOf("26969"), SmartCategory.People)
            graph.search.refile(listOf(store.thread("26969")))
            assertEquals("People", category("26969"))
            assertEquals("Promos", category("Shwapno"))
            assertEquals(mapOf("26969" to "People"), graph.smart.overrides())
            // And the next one too.
            store.sms("26969", "You have won another free pack!", 2_000)
            graph.search.sync()
            assertEquals("People", category("26969"))
        }
}

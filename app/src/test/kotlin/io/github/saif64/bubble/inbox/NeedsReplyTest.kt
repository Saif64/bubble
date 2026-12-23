package io.github.saif64.bubble.inbox

import io.github.saif64.bubble.data.BlockType
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.concurrent.TimeUnit

/** Which chats Needs a reply lists, through the app's own objects. */
@RunWith(RobolectricTestRunner::class)
class NeedsReplyTest : InboxModelTest() {
    private val now = System.currentTimeMillis()

    /** Waits for the list to read [names], and checks it stays so. */
    private fun InboxViewModel.lists(vararg names: String) {
        fun shown() = state.value.questions.map { it.name }
        val until = System.currentTimeMillis() + 10_000
        while ((state.value.loading || shown() != names.toList()) && System.currentTimeMillis() < until) idle(20)
        idle(300)
        assertEquals(names.toList(), shown())
    }

    /** People are saved or answered before: a number nobody ever wrote to is filed as unknown. */
    private fun person(
        number: String,
        text: String,
        at: Long,
        read: Boolean = true,
    ): Long {
        store.sms(number, "Hi", at - 60_000, sent = true)
        return store.sms(number, text, at, read = read)
    }

    @Test
    fun onlyReadQuestionsFromPeople_ofThisWeek() {
        person("01711000001", "Kobe asba", now - 9_000)
        person("01711000002", "Dinner at 8?", now - 8_000)
        person("01711000003", "Kothay tumi", now - 7_000, read = false)
        person("01711000004", "Kalke dekha hobe", now - 6_000)
        person("01711000005", "Kobe asba", now - 5_000)
        store.sms("01711000005", "Kalke", now - 4_000, sent = true)
        person("01711000006", "Kobe asba", now - TimeUnit.DAYS.toMillis(8))
        store.sms("SHWAPNO", "Need groceries? Shop today", now - 3_000)
        store.sms("01711000007", "Are you looking for a loan?", now - 2_000)
        inbox().lists("01711000002", "01711000001")
    }

    @Test
    fun hiddenBlockedAndMutedChatsStayOut() {
        person("01711000001", "Kobe asba", now - 9_000)
        person("01711000002", "Kobe asba", now - 8_000)
        person("01711000003", "Kobe asba", now - 7_000)
        person("01711000004", "Kobe asba, lotari jitle", now - 6_000)
        val secret = person("01711000005", "Kothay lukiye rekhecho", now - 5_000)
        inbox().lists("01711000005", "01711000004", "01711000003")
        io {
            graph.threadPrefs.setMuted(store.thread("01711000002"), true)
            graph.hidden.hide(graph.conversations.loadConversations().first { it.title == "01711000003" })
            graph.blocks.block(BlockType.Word, "lotari")
            graph.hidden.hide(graph.messages.find(secret)!!)
        }
        inbox().lists("01711000001")
    }

    @Test
    fun theTickTakesAQuestionOffForGood_untilANewOneComes() {
        person("01711000001", "Kobe asba", now - 9_000)
        person("01711000002", "Kobe asba", now - 8_000)
        val vm = inbox()
        vm.lists("01711000002", "01711000001")
        vm.onEvent(
            InboxEvent.ReplyDone(
                vm.state.value.questions
                    .first(),
            ),
        )
        vm.lists("01711000001")
        assertEquals(1, io { graph.settings.settings.first() }.repliesDone.size)
        inbox().lists("01711000001")

        store.sms("01711000002", "Bolo na kobe asba", now - 1_000)
        inbox().lists("01711000002", "01711000001")
    }
}

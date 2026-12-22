package io.github.saif64.bubble.chat

import android.content.ContentProvider
import android.content.ContentValues
import android.net.Uri
import android.os.Looper
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import io.github.saif64.bubble.BubbleApp
import io.github.saif64.bubble.data.Attachment
import io.github.saif64.bubble.data.BlockType
import io.github.saif64.bubble.newmessage.NewMessageViewModel
import io.github.saif64.bubble.schedule.ScheduleWords
import io.github.saif64.bubble.smart.CodePurpose
import io.github.saif64.bubble.testing.FakeTelephony
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowContentResolver

/** A code that has just come is asked about before it goes out, through the app's own objects. */
@RunWith(RobolectricTestRunner::class)
class SentCodeTest {
    private val app = RuntimeEnvironment.getApplication() as BubbleApp
    private val store = FakeTelephony.install()
    private val graph = app.graph
    private val now = System.currentTimeMillis()
    private val body = "482913 is your OTP for BDT 25,000.00 at DARAZ. Do not share it."

    /** Room must be read off the main thread, as in the app. */
    private fun <T> io(block: suspend () -> T): T {
        var result: Result<T>? = null
        val worker = Thread { result = runCatching { runBlocking { block() } } }.apply { start() }
        while (worker.isAlive) {
            shadowOf(Looper.getMainLooper()).idle()
            worker.join(5)
        }
        return result!!.getOrThrow()
    }

    private fun codeIn(text: String) = io { graph.codeIn(text) }

    @Test
    fun aFreshCode_isFound_withWhoSentItAndWhatItIsFor() {
        store.sms("CITY BANK", body, now - 60_000)
        assertEquals(SentCode("CITY BANK", CodePurpose(2_500_000, "Daraz")), codeIn("here it is: ৪৮২ ৯১৩"))
        assertNull(codeIn("call me at 01711482913"))
        assertNull(codeIn("see you at 1030"))
    }

    @Test
    fun anOldCode_orABlockedSenders_isNotAskedAbout() {
        store.sms("CITY BANK", body, now - 16 * 60_000)
        assertNull(codeIn("482913"))
        store.sms("SPAMMER", "Your code is 771204", now)
        io { graph.blocks.block(BlockType.Number, "SPAMMER") }
        assertNull(codeIn("771204"))
    }

    @Test
    fun aHiddenChatsCode_isAskedAbout_withoutItsName() {
        store.sms("CITY BANK", body, now)
        io { graph.hidden.hide(graph.conversations.loadConversations().first { store.thread("CITY BANK") in it.threadIds }) }
        assertEquals(SentCode(), codeIn("482913"))
    }

    private val to = "01712345678"
    private val screen = CoroutineScope(Dispatchers.Main)

    @After
    fun close() = screen.cancel()

    private fun chat(): ChatViewModel {
        store.sms(to, "What is the code?", now - 1_000)
        val chat =
            ChatViewModel(
                store.thread(to),
                graph.conversations,
                graph.messages,
                graph.sender,
                graph.sims,
                graph.settings,
                graph.meta,
                graph.scheduler,
                graph.drafts,
                graph.reminders,
                graph.hidden,
                ScheduleWords("Today", "Tomorrow", "Every", "Every day"),
                graph.mms,
                app.contentResolver,
                Dispatchers.IO,
                graph::codeIn,
                "Today",
                "Yesterday",
            )
        // The screen's own part: the state only updates while someone reads it.
        screen.launch { chat.state.collect {} }
        until {
            chat.state.value.rows
                .isNotEmpty()
        }
        return chat
    }

    /** Waits for the view model's work on other threads. */
    private fun until(done: () -> Boolean) {
        val end = System.currentTimeMillis() + 5_000
        while (!done()) {
            check(System.currentTimeMillis() < end) { "Still waiting" }
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(5)
        }
    }

    /** Gives anything that mustn't happen the time to happen. */
    private fun settle() {
        val end = System.currentTimeMillis() + 200
        until { System.currentTimeMillis() > end }
    }

    private fun sentTexts() =
        graph.messages
            .load(listOf(store.thread(to)))
            .filter { it.outgoing }
            .map { it.body }

    @Test
    fun cancelKeepsTheDraft_andSendAnywaySendsItOnce() {
        store.sms("CITY BANK", body, now)
        val chat = chat()
        val photo = Attachment("content://media/1", "image/jpeg")
        chat.attach(photo)
        chat.draft.setTextAndPlaceCursorAtEnd("It's 482913 ")
        chat.onEvent(ChatEvent.Send)
        until { chat.codes.asking.value != null }
        chat.codes.cancel()
        settle()
        assertNull(chat.codes.asking.value)
        assertEquals("It's 482913 ", chat.draft.text.toString())
        assertEquals(photo, chat.state.value.attachment)
        assertEquals(emptyList<String>(), sentTexts())

        chat.onEvent(ChatEvent.RemoveAttachment)
        // Two quick taps on each button.
        repeat(2) { chat.onEvent(ChatEvent.Send) }
        until { chat.codes.asking.value != null }
        repeat(2) { chat.codes.confirm() }
        until { sentTexts().isNotEmpty() }
        settle()
        assertEquals(listOf("It's 482913"), sentTexts())
        assertEquals("", chat.draft.text.toString())
    }

    @Test
    fun aTextWithoutTheCode_goesOutUnasked() {
        store.sms("CITY BANK", body, now)
        val chat = chat()
        for (text in listOf("On my way", "Call 01898765432")) {
            chat.draft.setTextAndPlaceCursorAtEnd(text)
            chat.onEvent(ChatEvent.Send)
            until { text in sentTexts() }
        }
        assertNull(chat.codes.asking.value)
        assertEquals(2, sentTexts().size)
    }

    @Test
    fun aNewMessage_asksToo() {
        store.sms("CITY BANK", body, now)
        val message =
            NewMessageViewModel(
                graph.contacts,
                graph.messages,
                graph.sender,
                graph.sims,
                graph.scheduler,
                graph.mms,
                app.contentResolver,
                graph.settings,
                Dispatchers.IO,
                graph::codeIn,
                listOf(to),
                "482913",
            )
        screen.launch { message.state.collect {} }
        until { message.state.value.canSend }
        message.send {}
        until { message.codes.asking.value != null }
        assertEquals("482913", message.draft.text.toString())
        assertEquals(emptyList<String>(), sentTexts())
        message.sendAnyway {}
        until { sentTexts().isNotEmpty() }
        assertEquals(listOf("482913"), sentTexts())
    }

    @Test
    fun aLookupThatFails_holdsNothingBack() {
        store.sms("CITY BANK", body, now)
        val refusing =
            object : ContentProvider() {
                override fun onCreate() = true

                override fun getType(uri: Uri) = null

                override fun query(
                    uri: Uri,
                    projection: Array<String>?,
                    selection: String?,
                    selectionArgs: Array<String>?,
                    sortOrder: String?,
                ) = throw SecurityException("No SMS permission")

                override fun insert(
                    uri: Uri,
                    values: ContentValues?,
                ) = null

                override fun update(
                    uri: Uri,
                    values: ContentValues?,
                    selection: String?,
                    selectionArgs: Array<String>?,
                ) = 0

                override fun delete(
                    uri: Uri,
                    selection: String?,
                    selectionArgs: Array<String>?,
                ) = 0
            }
        ShadowContentResolver.registerProviderInternal("sms", refusing)
        assertNull(codeIn("482913"))
    }
}

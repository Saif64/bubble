package io.github.saif64.bubble.notify

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.content.Intent
import android.os.Bundle
import android.os.Looper
import androidx.core.app.RemoteInput
import io.github.saif64.bubble.BubbleApp
import io.github.saif64.bubble.sms.IncomingSms
import io.github.saif64.bubble.testing.FakeTelephony
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowContentResolver

/** A notification goes when its text is read or deleted, on any screen, and a typed reply is never lost. */
@RunWith(RobolectricTestRunner::class)
class NotificationClearsTest {
    private val app = RuntimeEnvironment.getApplication() as BubbleApp
    private val store = FakeTelephony.install()
    private val manager = shadowOf(app.getSystemService(NotificationManager::class.java))

    @Before fun grant() = shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)

    private fun receive(body: String): Long {
        val id = store.sms("01711000456", body, 1_000, read = false)
        runBlocking { app.graph.onSmsReceived(IncomingSms("01711000456", body, 1_000, 1_000, 1), saved = true, id = id) }
        return id
    }

    private fun posted(): Notification? = manager.getNotification(Notifier.TAG_THREAD, store.thread("01711000456").toInt())

    @Test
    fun readingInTheAppClearsIt() =
        runBlocking {
            receive("hi")
            assertNotNull(posted())
            app.graph.messages.markRead(store.thread("01711000456"))
            assertNull(posted())
        }

    @Test
    fun deletingTheTextOrTheChatClearsIt() =
        runBlocking {
            val id = receive("Your code is 482913")
            app.graph.messages.delete(listOf(id))
            assertNull(posted())
            receive("Your code is 771204")
            app.graph.conversations.delete(listOf(store.thread("01711000456")))
            assertNull(posted())
        }

    @Test
    fun aReplyThatCantBeStored_comesBackWithItsWords() {
        // No message store at all: every insert fails.
        ShadowContentResolver.reset()
        val intent =
            Intent(app, NotificationActionReceiver::class.java)
                .setAction(NotificationActionReceiver.ACTION_REPLY)
                .putExtra(NotificationActionReceiver.EXTRA_THREAD_ID, 7L)
                .putExtra(NotificationActionReceiver.EXTRA_ADDRESS, "01711000456")
        val input = RemoteInput.Builder(NotificationActionReceiver.KEY_REPLY).build()
        RemoteInput.addResultsToIntent(
            arrayOf(input),
            intent,
            Bundle().apply { putCharSequence(NotificationActionReceiver.KEY_REPLY, "On my way") },
        )
        app.sendBroadcast(intent)
        shadowOf(Looper.getMainLooper()).idle()
        val deadline = System.currentTimeMillis() + 5_000
        while (manager.size() == 0 && System.currentTimeMillis() < deadline) Thread.sleep(20)
        val shown = manager.allNotifications.single()
        assertEquals("On my way", shown.extras.getCharSequence(Notification.EXTRA_TEXT).toString())
    }
}

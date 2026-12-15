package io.github.saif64.bubble.notify

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.ClipDescription
import android.content.ClipboardManager
import androidx.core.app.NotificationCompat
import io.github.saif64.bubble.BubbleApp
import io.github.saif64.bubble.smart.MoneyDirection
import io.github.saif64.bubble.smart.SmartCategory
import io.github.saif64.bubble.smart.SmartResult
import io.github.saif64.bubble.sms.IncomingSms
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
class NotifierTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private val notifier get() = (app as BubbleApp).graph.notifier
    private val manager get() = shadowOf(app.getSystemService(NotificationManager::class.java))

    @Before fun grant() = shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)

    private fun sms(
        address: String,
        body: String,
    ) = IncomingSms(address, body, sentAt = 1_000, receivedAt = 2_000, subId = 1)

    private fun posted(
        tag: String = Notifier.TAG_THREAD,
        id: Int = 7,
    ): Notification? = manager.getNotification(tag, id)

    private fun Notification.actionTitles() = actions.orEmpty().map { it.title.toString() }

    private fun Notification.lastText() =
        NotificationCompat.MessagingStyle
            .extractMessagingStyleFromNotification(this)!!
            .messages
            .last()
            .text
            .toString()

    @Test fun code_goesToCodesWithCopyAndMarkRead() {
        notifier.onReceived(
            sms("16216", "Your verification code is 482913."),
            7,
            saved = true,
            SmartResult(SmartCategory.Codes, code = "482913"),
        )
        val n = posted()!!
        assertEquals(Notifier.CODES, n.channelId)
        assertEquals(listOf("Copy 482913", "Mark read"), n.actionTitles())
        assertEquals("Your verification code is 482913.", n.lastText())
    }

    @Test fun chat_canBeRepliedToInline() {
        notifier.onReceived(
            sms("01711000000", "Can you send the bKash for the tickets?"),
            7,
            saved = true,
            SmartResult(SmartCategory.People),
        )
        val n = posted()!!
        assertEquals(Notifier.MESSAGES, n.channelId)
        assertEquals(listOf("Reply", "Mark read"), n.actionTitles())
        assertEquals(
            "Reply to 01711000000…",
            n.actions[0]
                .remoteInputs
                .single()
                .label,
        )
    }

    @Test fun money_leadsWithTheAmount() {
        val smart = SmartResult(SmartCategory.Money, amountMinor = 250_000, direction = MoneyDirection.In)
        notifier.onReceived(sms("bKash", "Cash In Tk 2,500.00 successful."), 7, saved = true, smart)
        val n = posted()!!
        assertEquals(Notifier.MONEY, n.channelId)
        assertEquals("Received ৳2,500 · Cash In Tk 2,500.00 successful.", n.lastText())
        assertEquals(listOf("Mark read"), n.actionTitles())
    }

    @Test fun lockedPhone_seesOnlyACount() {
        notifier.onReceived(sms("01711000000", "Secret"), 7, saved = true, SmartResult(SmartCategory.People))
        val public = posted()!!.publicVersion
        assertEquals("1 new message", public.extras.getCharSequence(Notification.EXTRA_TEXT).toString())
        assertEquals(Notification.VISIBILITY_PRIVATE, posted()!!.visibility)
    }

    @Test fun unsavedSms_stillShowsItsFullText() {
        notifier.onReceived(sms("16216", "Your code is 482913"), 7, saved = false, SmartResult(SmartCategory.Codes, code = "482913"))
        val n = posted(tag = "unsaved", id = 2_000)!!
        assertEquals(Notifier.CODES, n.channelId)
        assertEquals("Message couldn't be saved", n.extras.getCharSequence(Notification.EXTRA_TITLE).toString())
        assertEquals("16216: Your code is 482913", n.extras.getCharSequence(Notification.EXTRA_TEXT).toString())
        assertEquals(listOf("Copy 482913"), n.actionTitles())
    }

    @Test fun openChat_isNotAnnounced() {
        // A merged chat (ADR-008) is on screen: a text in any of its threads stays quiet.
        notifier.visibleThreads = setOf(7, 9)
        notifier.onReceived(sms("CITYAMEX", "Hi"), 9, saved = true, SmartResult(SmartCategory.People))
        notifier.visibleThreads = emptySet()
        assertNull(posted())
    }

    @Test fun copy_putsASensitiveCodeOnTheClipboard() {
        notifier.onReceived(
            sms("16216", "Your verification code is 482913."),
            7,
            saved = true,
            SmartResult(SmartCategory.Codes, code = "482913"),
        )
        posted()!!.actions[0].actionIntent.send()
        shadowOf(android.os.Looper.getMainLooper()).idleFor(1, TimeUnit.SECONDS)
        val clip = app.getSystemService(ClipboardManager::class.java).primaryClip!!
        assertEquals("482913", clip.getItemAt(0).text.toString())
        assertTrue(clip.description.extras!!.getBoolean(ClipDescription.EXTRA_IS_SENSITIVE))
    }

    @Test fun categories_pickTheirChannels() {
        assertEquals(Notifier.PROMOS, Notifier.channelFor(SmartCategory.Promos))
        assertEquals(Notifier.DELIVERIES, Notifier.channelFor(SmartCategory.Deliveries))
        assertEquals(Notifier.UPDATES, Notifier.channelFor(SmartCategory.Bills))
        assertEquals(Notifier.UNKNOWN, Notifier.channelFor(SmartCategory.Unknown))
        assertEquals(
            setOf("messages", "codes", "money", "deliveries", "updates", "promos", "unknown", "other"),
            app
                .getSystemService(NotificationManager::class.java)
                .notificationChannels
                .map { it.id }
                .toSet(),
        )
    }
}

package io.github.saif64.bubble.notify

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ClipDescription
import android.content.ClipboardManager
import io.github.saif64.bubble.BubbleApp
import io.github.saif64.bubble.data.MoneyDay
import io.github.saif64.bubble.data.MoneyItem
import io.github.saif64.bubble.smart.MoneyDirection
import io.github.saif64.bubble.smart.SmartCategory
import io.github.saif64.bubble.smart.SmartResult
import io.github.saif64.bubble.sms.IncomingSms
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.GraphicsMode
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

    private fun Notification.lastText() = extras.getCharSequence(Notification.EXTRA_TEXT).toString()

    private fun Notification.style() = extras.getString(Notification.EXTRA_TEMPLATE).orEmpty().substringAfter('$')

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

    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Test
    fun codesAndReceipts_areDrawnByBubble_chatsStayConversations() {
        for (category in SmartCategory.entries) {
            notifier.onReceived(
                sms("01711000000", "Tk 500 and 482913"),
                7,
                saved = true,
                SmartResult(category, code = "482913", amountMinor = 50_000),
            )
            val n = posted()!!
            // No text is ever a floating bubble.
            assertNull("$category", n.bubbleMetadata)
            // Mark read on every text, Reply on chats from a number.
            assertTrue("$category", "Mark read" in n.actionTitles())
            if (category == SmartCategory.People || category == SmartCategory.Unknown) {
                assertTrue("$category", "Reply" in n.actionTitles())
            }
            if (category == SmartCategory.Codes || category == SmartCategory.Money) {
                assertEquals("$category", "DecoratedCustomViewStyle", n.style())
                assertTrue("$category", n.contentView != null && n.headsUpContentView != null && n.bigContentView != null)
            } else {
                // ADR-016: Android's conversation, which keeps the Conversations section, bubbles and priority.
                assertEquals("$category", "MessagingStyle", n.style())
                assertNull("$category", n.bigContentView)
            }
        }
    }

    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Test
    fun code_countsDown_andLeavesWhenItsTextSaysItExpires() {
        val now = System.currentTimeMillis()
        notifier.onReceived(
            IncomingSms("16216", "Your code is 482913. Valid for 5 minutes.", sentAt = now, receivedAt = now, subId = 1),
            7,
            saved = true,
            SmartResult(SmartCategory.Codes, code = "482913"),
        )
        val n = posted()!!
        assertTrue(n.timeoutAfter in 4 * 60_000L..5 * 60_000L)
        assertEquals(listOf("Copy 482913", "Mark read"), n.actionTitles())
    }

    @Test fun bankTexts_foldIntoMoneyToday_oneLinePerText() {
        val smart = SmartResult(SmartCategory.Money, amountMinor = 64_000, direction = MoneyDirection.Out)
        val newest =
            MoneyItem(12, 8, "CITYBANK", "BDT 640.00 debited from A/C **4821 on 23/12/2026.", 2_000, 64_000, MoneyDirection.Out, "CITYBANK")
        val day =
            MoneyDay.of(
                listOf(
                    MoneyItem(
                        11,
                        7,
                        "bKash",
                        "You have received Tk 1,000.00 from 01XXXXXXXXX.",
                        1_000,
                        100_000,
                        MoneyDirection.In,
                        "bKash",
                    ),
                    MoneyItem(10, 9, "EBL", "Your card has been blocked. Call 16230.", 500),
                ),
                newest,
            )
        notifier.onReceived(sms("CITYBANK", newest.body), 8, saved = true, smart, today = day)
        assertNull(posted(id = 8))
        val n = posted(tag = Notifier.TAG_MONEY_TODAY, id = 0)!!
        assertEquals(Notifier.MONEY, n.channelId)
        assertEquals(
            listOf("CITYBANK · Sent ৳640", "bKash · Received ৳1,000", "EBL · Your card has been blocked."),
            n.extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)!!.map { it.toString() },
        )
        // The newest text leads; the totals leave out a side with nothing on it.
        assertEquals("CITYBANK · Sent ৳640", n.extras.getCharSequence(Notification.EXTRA_TITLE).toString())
        assertEquals("In ৳1,000 · Out ৳640", n.extras.getCharSequence(Notification.EXTRA_SUMMARY_TEXT).toString())
        assertNotNull(n.contentIntent)
        assertTrue(n.flags and Notification.FLAG_ONLY_ALERT_ONCE != 0)
        assertEquals(listOf("Mark read"), n.actionTitles())
        assertNull(n.bubbleMetadata)
    }

    @Test fun moneyToday_namesTheBank_whoseBalanceIsLow() {
        val smart = SmartResult(SmartCategory.Money, amountMinor = 64_000, direction = MoneyDirection.Out)
        val body = "BDT 640.00 debited from A/C **4821. Avl Bal BDT 12.30"
        val day = MoneyDay.of(listOf(MoneyItem(12, 8, "CITYBANK", body, 2_000, 64_000, MoneyDirection.Out, "CITYBANK")))
        notifier.onReceived(sms("CITYBANK", body), 8, saved = true, smart, today = day)
        val n = posted(tag = Notifier.TAG_MONEY_TODAY, id = 0)!!
        assertEquals("CITYBANK balance low, ৳12.30", n.lastText())
        assertTrue(n.flags and Notification.FLAG_ONLY_ALERT_ONCE == 0)
    }

    @Test fun aBusyDay_saysHowManyMore() {
        val items = (1..9).map { MoneyItem(it.toLong(), 7, "bKash", "Payment", it * 1_000L, 10_000, MoneyDirection.Out, "bKash") }
        val smart = SmartResult(SmartCategory.Money, amountMinor = 10_000, direction = MoneyDirection.Out)
        notifier.onReceived(sms("bKash", "Payment"), 7, saved = true, smart, today = MoneyDay.of(items))
        val lines = posted(tag = Notifier.TAG_MONEY_TODAY, id = 0)!!.extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)!!
        assertEquals(Notifier.MONEY_LINES + 1, lines.size)
        assertEquals("and 4 more", lines.last().toString())
    }

    @Test fun untilMidnight_endsAtTheNextDay() {
        val zone = java.time.ZoneId.of("Asia/Dhaka")
        val tenPm =
            java.time.LocalDate
                .of(2026, 12, 22)
                .atTime(22, 0)
                .atZone(zone)
                .toInstant()
                .toEpochMilli()
        assertEquals(2 * 60 * 60_000L, Notifier.untilMidnight(tenPm, zone))
    }

    @Test fun aPriorityPerson_staysAConversation_soTheyRingThroughDoNotDisturb() {
        app.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel("messages-7", "Rafi", NotificationManager.IMPORTANCE_HIGH).apply {
                setConversationId(Notifier.MESSAGES, "thread/7")
                // Only Android's settings can set it, so the setter is hidden.
                javaClass.getMethod("setImportantConversation", Boolean::class.javaPrimitiveType).invoke(this, true)
            },
        )
        notifier.onReceived(sms("01711000000", "Hi"), 7, saved = true, SmartResult(SmartCategory.People))
        val n = posted()!!
        assertEquals("MessagingStyle", n.style())
        assertEquals(listOf("Reply", "Mark read"), n.actionTitles())
        // Custom content would take the buttons away.
        assertNull(n.bigContentView)
        assertNull(n.headsUpContentView)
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

package io.github.saif64.bubble.notify

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import io.github.saif64.bubble.BubbleApp
import io.github.saif64.bubble.sms.IncomingSms
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import java.time.LocalDate
import java.time.ZoneId

/**
 * Money today from the receiver to the card (2.9.1): a wallet's money in and a bank's money out a few minutes apart
 * both show, and neither half of the user's own transfer counts as earned or spent. Amounts and numbers are made up.
 */
@RunWith(RobolectricTestRunner::class)
class MoneyTodayReceiveTest {
    private val app = RuntimeEnvironment.getApplication() as BubbleApp
    private val graph = app.graph
    private val noon =
        LocalDate
            .now()
            .atTime(12, 0)
            .atZone(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()

    @Before fun grant() = shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)

    private fun card() = shadowOf(app.getSystemService(NotificationManager::class.java)).getNotification(Notifier.TAG_MONEY_TODAY, 0)!!

    private fun lines() = card().extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)!!.map { it.toString() }

    private fun wallet(
        amount: String,
        at: Long,
    ) = IncomingSms(
        "bKash",
        "You have received Tk $amount from 01XXXXXXXXX. Ref Test. Fee Tk 0.00. Balance Tk 3,245.50. TrxID BFM8N3PZ7K at 23/12/2026 09:03",
        at,
        at,
        1,
    )

    private fun bank(
        amount: String,
        at: Long,
    ) = IncomingSms("EBL", "BDT $amount debited from A/C **4821 by ATM withdrawal on 23/12/2026. Bal BDT 9,000.00", at, at, 1)

    @Test fun ownTransfer_showsBothTexts_andCountsNeither() =
        runBlocking {
            graph.onSmsReceived(wallet("640.00", noon - 2 * MINUTE), saved = true, knownThread = 21, id = 101)
            graph.onSmsReceived(bank("640.00", noon), saved = true, knownThread = 22, id = 102)
            assertEquals(listOf("EBL · Sent ৳640", "bKash · Received ৳640"), lines())
            // Before 2.9.1 this card read +৳0 with ৳640 out: only the wallet's half was left out.
            assertEquals(
                "",
                card()
                    .extras
                    .getCharSequence(Notification.EXTRA_SUMMARY_TEXT)
                    ?.toString()
                    .orEmpty(),
            )
        }

    @Test fun moneyInAndOut_bothShow_andBothCount() =
        runBlocking {
            graph.onSmsReceived(wallet("2,500.00", noon - 60 * MINUTE), saved = true, knownThread = 21, id = 201)
            graph.onSmsReceived(bank("700.00", noon), saved = true, knownThread = 22, id = 202)
            assertEquals(listOf("EBL · Sent ৳700", "bKash · Received ৳2,500"), lines())
            assertEquals("In ৳2,500 · Out ৳700", card().extras.getCharSequence(Notification.EXTRA_SUMMARY_TEXT).toString())
        }

    @Test fun twoTextsAtOnce_bothEndUpOnTheCard() =
        runBlocking {
            listOf(
                async(Dispatchers.Default) { graph.onSmsReceived(wallet("1,000.00", noon), saved = true, knownThread = 21, id = 301) },
                async(Dispatchers.Default) { graph.onSmsReceived(bank("300.00", noon), saved = true, knownThread = 22, id = 302) },
            ).awaitAll()
            assertEquals(setOf("bKash · Received ৳1,000", "EBL · Sent ৳300"), lines().toSet())
        }

    private companion object {
        const val MINUTE = 60_000L
    }
}

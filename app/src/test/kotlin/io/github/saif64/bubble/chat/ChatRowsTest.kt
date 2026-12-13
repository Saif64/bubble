package io.github.saif64.bubble.chat

import io.github.saif64.bubble.data.Message
import io.github.saif64.bubble.data.MessageStatus
import io.github.saif64.bubble.sms.Sim
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale

// Robolectric only for SmsMessage.calculateLength in the info card's part count.
@RunWith(RobolectricTestRunner::class)
class ChatRowsTest {
    private val zone = ZoneId.of("Asia/Dhaka")
    private val now = ZonedDateTime.of(2026, 12, 6, 22, 0, 0, 0, zone).toInstant().toEpochMilli()
    private val gp = Sim(subId = 1, slot = 1, label = "SIM 1 · GP")
    private val robi = Sim(subId = 2, slot = 2, label = "SIM 2 · Robi")

    private fun at(
        hour: Int,
        minute: Int,
    ) = ZonedDateTime.of(2026, 12, 6, hour, minute, 0, 0, zone).toInstant().toEpochMilli()

    private fun msg(
        id: Long,
        outgoing: Boolean,
        date: Long,
        status: MessageStatus = if (outgoing) MessageStatus.Sent else MessageStatus.Received,
        body: String = "m$id",
        subId: Int = 1,
        dateSent: Long = 0,
    ) = Message(id, threadId = 7, address = "01711000000", body, date, dateSent, outgoing, status, subId)

    private fun rows(
        messages: List<Message>,
        sims: List<Sim> = emptyList(),
        infoFor: Long? = null,
        local: Map<Long, String> = emptyMap(),
    ) = chatRows(messages, sims, infoFor, now, "Today", "Yesterday", zone, Locale.US, local)

    @Test fun mockupThread_matchesTheApprovedChatScreen() {
        val thread =
            listOf(
                msg(1, false, at(20, 47), body = "Are we still on for tonight? 🍕"),
                msg(2, true, at(20, 48), body = "Yes! 8pm at the usual place"),
                msg(3, true, at(20, 48), MessageStatus.Delivered, body = "Bringing Nusrat too"),
                msg(4, false, at(20, 50), body = "Perfect"),
                msg(5, false, at(20, 51), body = "Can you send the bKash for the tickets?"),
            )
        assertEquals(
            listOf(
                ChatRow.Stamp("Today 8:47 PM", first = true, key = "t1"),
                ChatRow.Bubble(1, "Are we still on for tonight? 🍕", false, tail = true, gap = false, MessageStatus.Received),
                ChatRow.Bubble(2, "Yes! 8pm at the usual place", true, tail = false, gap = true, MessageStatus.Sent),
                ChatRow.Bubble(3, "Bringing Nusrat too", true, tail = true, gap = false, MessageStatus.Delivered),
                ChatRow.Delivered(3, simSlot = null),
                ChatRow.Bubble(4, "Perfect", false, tail = false, gap = true, MessageStatus.Received),
                ChatRow.Bubble(5, "Can you send the bKash for the tickets?", false, tail = true, gap = false, MessageStatus.Received),
            ),
            rows(thread),
        )
    }

    @Test fun anHourApart_startsANewStampAndEndsTheRun() {
        val result = rows(listOf(msg(1, true, at(8, 0)), msg(2, true, at(9, 1))))
        assertEquals(
            listOf(
                ChatRow.Stamp("Today 8:00 AM", first = true, key = "t1"),
                ChatRow.Bubble(1, "m1", true, tail = true, gap = false, MessageStatus.Sent),
                ChatRow.Stamp("Today 9:01 AM", first = false, key = "t2"),
                ChatRow.Bubble(2, "m2", true, tail = true, gap = false, MessageStatus.Sent),
            ),
            result,
        )
    }

    @Test fun failedMessage_isARunOfItsOwnWithARetryLine() {
        val result = rows(listOf(msg(1, true, at(9, 0)), msg(2, true, at(9, 1), MessageStatus.Failed), msg(3, true, at(9, 2))))
        assertEquals(
            listOf(
                ChatRow.Bubble(1, "m1", true, tail = true, gap = false, MessageStatus.Sent),
                ChatRow.Bubble(2, "m2", true, tail = true, gap = true, MessageStatus.Failed),
                ChatRow.Failed(2),
                ChatRow.Bubble(3, "m3", true, tail = true, gap = true, MessageStatus.Sent),
            ),
            result.drop(1),
        )
    }

    @Test fun delivered_onlyUnderTheLatestDelivered_withTheSimOnDualSim() {
        val thread = listOf(msg(1, true, at(9, 0), MessageStatus.Delivered), msg(2, true, at(9, 1), MessageStatus.Delivered, subId = 2))
        assertEquals(listOf(ChatRow.Delivered(2, simSlot = null)), rows(thread, listOf(gp)).filterIsInstance<ChatRow.Delivered>())
        assertEquals(listOf(ChatRow.Delivered(2, simSlot = 2)), rows(thread, listOf(gp, robi)).filterIsInstance<ChatRow.Delivered>())
    }

    @Test fun info_forSentMessage_showsSentDeliveredSimAndParts() {
        val thread = listOf(msg(1, true, at(18, 10), MessageStatus.Delivered, dateSent = at(18, 11)), msg(2, false, at(18, 20)))
        val info = rows(thread, listOf(gp), infoFor = 1).filterIsInstance<ChatRow.Info>().single()
        assertEquals(
            ChatRow.Info(
                1,
                outgoing = true,
                listOf(
                    InfoEntry(InfoField.Sent, "6:10 PM"),
                    InfoEntry(InfoField.Delivered, "6:11 PM"),
                    InfoEntry(InfoField.From, "SIM 1 · GP"),
                    InfoEntry(InfoField.Parts, "1"),
                ),
            ),
            info,
        )
        // The card ends the run, so the message above it gets its tail.
        assertEquals(true, rows(thread, listOf(gp), infoFor = 1).filterIsInstance<ChatRow.Bubble>().first().tail)
    }

    @Test fun info_forReceivedBanglaMessage_countsUcs2Parts() {
        val info = rows(listOf(msg(1, false, at(9, 0), body = "ক".repeat(71), subId = 2)), listOf(gp, robi), infoFor = 1)
        assertEquals(
            listOf(InfoEntry(InfoField.Received, "9:00 AM"), InfoEntry(InfoField.To, "SIM 2 · Robi"), InfoEntry(InfoField.Parts, "2")),
            info.filterIsInstance<ChatRow.Info>().single().entries,
        )
    }

    @Test fun olderMessages_keepTheDayInTheInfoCard() {
        val info = rows(listOf(msg(1, false, at(9, 0) - 24 * 3600_000L)), infoFor = 1).filterIsInstance<ChatRow.Info>().single()
        assertEquals(InfoEntry(InfoField.Received, "Yesterday 9:00 AM"), info.entries.first())
    }

    @Test fun simFor_singleSim_hidesThePill() = assertNull(simFor(listOf(gp), emptyList(), null, 1))

    @Test fun simFor_remembersTheLastSimUsedInTheThread() =
        assertEquals(robi, simFor(listOf(gp, robi), listOf(msg(1, true, at(9, 0), subId = 2), msg(2, false, at(9, 1), subId = 1)), null, 1))

    @Test fun simFor_choiceInThisChatWins() = assertEquals(gp, simFor(listOf(gp, robi), listOf(msg(1, true, at(9, 0), subId = 2)), 1, 2))

    @Test fun simFor_newThreadOrRemovedSim_usesTheDefault() {
        assertEquals(robi, simFor(listOf(gp, robi), emptyList(), null, 2))
        assertEquals(robi, simFor(listOf(gp, robi), listOf(msg(1, true, at(9, 0), subId = 9)), null, 2))
        assertEquals(gp, simFor(listOf(gp, robi), emptyList(), null, -1))
    }

    @Test fun reactionTexts_becomeBadgesOnTheMessageTheyQuote() {
        val thread =
            listOf(
                msg(1, true, at(20, 47), body = "Bringing Nusrat too"),
                msg(2, false, at(20, 48), body = "Loved “Bringing Nusrat too”"),
                msg(3, false, at(20, 49), body = "Perfect"),
                msg(4, true, at(20, 50), body = "Reacted 🔥 to “Perfect”"),
            )
        val bubbles = rows(thread).filterIsInstance<ChatRow.Bubble>()
        assertEquals(listOf(1L, 3L), bubbles.map { it.id })
        assertEquals(listOf("❤️", "🔥"), bubbles.map { it.reaction })
    }

    @Test fun reactionToAnUnknownMessage_staysAnOrdinaryText() =
        assertEquals(
            "Liked “something old”",
            rows(listOf(msg(1, false, at(9, 0), body = "Liked “something old”"))).filterIsInstance<ChatRow.Bubble>().single().text,
        )

    @Test fun reactionText_usesIosWording_andShortenedQuotesMatch() {
        assertEquals("Laughed at “Hi”", reactionText("😂", "Hi"))
        assertEquals("Reacted 🎉 to “Hi”", reactionText("🎉", "Hi"))
        assertEquals(Reaction("‼️", "Hi"), reactionOf("Emphasized \"Hi\""))
        assertEquals(true, quotes("Can you send the bKash…", "Can you send the bKash for the tickets?"))
    }

    @Test fun localReactions_showToo() =
        assertEquals(
            "👍",
            rows(listOf(msg(1, false, at(9, 0))), local = mapOf(1L to "👍")).filterIsInstance<ChatRow.Bubble>().single().reaction,
        )

    @Test fun onlyAReceivedTextCarriesAnAmount_banglaDigitsIncluded() {
        val amounts =
            rows(listOf(msg(1, false, at(20, 0), body = "৫০০ টাকা পাঠাও"), msg(2, true, at(20, 1), body = "Tk 500 sent")))
                .filterIsInstance<ChatRow.Bubble>()
                .map { it.amount }
        assertEquals(listOf(AmountSpan(0..7, 50_000), null), amounts)
    }
}

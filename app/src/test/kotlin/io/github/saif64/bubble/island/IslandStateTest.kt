package io.github.saif64.bubble.island

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which island shows for the texts waiting, and how it opens (design of 16 Dec 2026). */
class IslandStateTest {
    private fun text(
        thread: Long,
        name: String,
        at: Long,
        unread: Int = 1,
        code: String? = null,
    ) = IslandText(thread, "0171100000$thread", name, null, "Hi from $name", at, unread, code)

    private val rafi = text(1, "Rafi", at = 1_000, unread = 2)
    private val ammu = text(2, "Ammu", at = 2_000)
    private val nusrat = text(3, "Nusrat", at = 3_000)
    private val bank = text(4, "16216", at = 4_000, code = "482913")

    @Test fun nothingWaiting_showsNothing() = assertEquals(IslandView.None, islandView(emptyList()))

    @Test fun oneChat_showsItsText() {
        val view = islandView(listOf(rafi))
        assertEquals(IslandView.One(rafi), view)
        assertEquals(2, view.unread())
        assertEquals(listOf(rafi), view.faces())
    }

    @Test fun severalChats_newestFirst_countingEveryUnreadText() {
        val view = islandView(listOf(rafi, nusrat, ammu))
        assertEquals(IslandView.Several(listOf(nusrat, ammu, rafi)), view)
        assertEquals(4, view.unread())
    }

    @Test fun theFacesStack_upToThree() {
        val view = islandView(listOf(rafi, ammu, nusrat, text(5, "Tanvir", at = 500)))
        assertEquals(listOf("Nusrat", "Ammu", "Rafi"), view.faces().map { it.name })
    }

    @Test fun aNewCode_keepsItsOwnIsland() {
        assertEquals(IslandView.Code(bank), islandView(listOf(rafi, ammu, bank)))
    }

    @Test fun anOlderCode_givesWayToNewerTexts() {
        val older = bank.copy(at = 500)
        assertEquals(IslandView.Several(listOf(ammu, rafi)), islandView(listOf(older, rafi, ammu)))
        assertEquals(IslandView.One(rafi), islandView(listOf(older, rafi)))
    }

    @Test fun aNewTextFromTheSameChat_takesItsPlace() {
        val again = rafi.copy(body = "Are you there?", at = 5_000, unread = 3)
        val pending = listOf(rafi, ammu).with(again)
        assertEquals(listOf(ammu, again), pending)
        assertEquals(listOf(again), pending.without(ammu.threadId))
    }

    @Test fun aNewText_opensCollapsed_orWholeWhenAsked() {
        assertEquals(IslandPhase.Collapsed, phaseOnArrival(IslandPhase.Dot, showing = true, wholeText = false))
        assertEquals(IslandPhase.Expanded, phaseOnArrival(IslandPhase.Collapsed, showing = false, wholeText = true))
    }

    @Test fun aReplyBeingTyped_isNeverInterrupted() {
        assertEquals(IslandPhase.Replying, phaseOnArrival(IslandPhase.Replying, showing = true, wholeText = true))
        assertEquals(IslandPhase.Sent, phaseOnArrival(IslandPhase.Sent, showing = true, wholeText = false))
        // A window that went away left nothing to keep.
        assertEquals(IslandPhase.Collapsed, phaseOnArrival(IslandPhase.Replying, showing = false, wholeText = false))
    }

    @Test fun theWindowStays_whileAReplyIsUnderWay() {
        assertFalse(keepsWindow(emptyList(), IslandPhase.Dot))
        assertTrue(keepsWindow(emptyList(), IslandPhase.Replying))
        assertTrue(keepsWindow(emptyList(), IslandPhase.Sent))
        assertTrue(keepsWindow(listOf(rafi), IslandPhase.Collapsed))
    }

    @Test fun thePill_wrapsTheCamera_withRoomForTheFaces() {
        assertEquals(MIN_PILL_DP, pillWidth(cameraDp = 16f, faces = 1), 0f)
        // A wide notch: the faces and the count sit either side of it.
        assertEquals(120f + 2 * (24f + 12f), pillWidth(cameraDp = 120f, faces = 1), 0f)
        assertEquals(120f + 2 * (24f + 2 * 12f + 12f), pillWidth(cameraDp = 120f, faces = 3), 0f)
        assertEquals(MIN_PILL_HEIGHT_DP, pillHeight(16f), 0f)
        assertEquals(40f, pillHeight(30f), 0f)
    }

    @Test fun age_isWholeMinutes() {
        assertEquals(0, minutesSince(at = 10_000, now = 69_999))
        assertEquals(2, minutesSince(at = 0, now = 120_000))
        assertEquals(0, minutesSince(at = 5_000, now = 1_000))
    }
}

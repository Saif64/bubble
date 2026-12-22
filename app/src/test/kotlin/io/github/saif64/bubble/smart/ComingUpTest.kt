package io.github.saif64.bubble.smart

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset

/** Texts in the shapes Bangladeshi senders use. Names, numbers and amounts are made up. */
class ComingUpTest {
    private val today = LocalDate.of(2026, 12, 22)

    private fun read(
        sender: String,
        body: String,
    ) = ComingUp.read(sender, body, today)

    private fun dec(day: Int) = LocalDate.of(2026, 12, day)

    @Test
    fun aBill_givesItsDayAndAmount() {
        val bill = Upcoming(UpcomingKind.Due, dec(28), 234_000)
        assertEquals(bill, read("DESCO", "Your bill for Nov-2026 is Tk 2,340.00. Last date of payment 28/12/2026."))
        assertEquals(bill, read("DESCO", "আপনার বিদ্যুৎ বিল ২,৩৪০ টাকা। পরিশোধের শেষ তারিখ ২৮/১২/২০২৬।"))
    }

    @Test
    fun aCardStatement_isDue_untilItIsPaid() {
        assertEquals(
            Upcoming(UpcomingKind.Due, dec(30), 4_523_000),
            read("CITY BANK", "Card statement: total due BDT 45,230.00. Payment due date 30 Dec 2026. Ignore if already paid."),
        )
        assertNull(read("CITY BANK", "Payment received BDT 45,230.00 for your card. Due date 30 Dec 2026."))
    }

    @Test
    fun aPackOfYours_ends_butAnOfferDoesnt() {
        assertEquals(Upcoming(UpcomingKind.Ends, dec(25), null), read("GP", "Your 10GB internet pack will expire on 25 Dec 2026."))
        assertNull(read("GP", "Offer for your number! 10GB at Tk 99, valid till 25 Dec 2026."))
        assertNull(read("Robi", "10GB at Tk 99. Dial *123#. Valid till 25 Dec 2026"))
    }

    @Test
    fun aBanglaPack_ends_inEitherSpelling() {
        val pack = "আপনার ইন্টারনেট প্যাকের মেয়াদ ২৫/১২/২০২৬ পর্যন্ত"
        listOf(pack, pack.replace("\u09AF\u09BC", "\u09DF")).forEach {
            assertEquals(Upcoming(UpcomingKind.Ends, dec(25), null), read("GP", it))
        }
    }

    @Test
    fun aJourney_isATrip_evenWhenItSaysWhatIsPaid() =
        assertEquals(
            Upcoming(UpcomingKind.Trip, dec(24), null),
            read("Shohoz", "Ticket confirmed. Dhaka to Sylhet, Journey Date: 24-Dec-2026 10:30 PM, Seat B2. Paid Tk 1,200."),
        )

    @Test
    fun withTwoDates_theLastDayToPayCounts() {
        val statement = "Your credit card total due as on 22 Dec 2026 is BDT 45,230.00. Min due BDT 2,261.50. Payment due date 05 Jan 2027."
        assertEquals(Upcoming(UpcomingKind.Due, LocalDate.of(2027, 1, 5), 4_523_000), read("CITY BANK", statement))
        listOf(
            "Bill Tk 2,340. Pay by bKash. Bill date 22/12/2026, last date 28/12/2026.",
            "Due bill for 01/11/2026-30/11/2026: Tk 2,340.00. Last date 28/12/2026.",
            "Bill Tk 2,340 due 28 Dec. 24 hour helpline 16496",
            "Bill Tk 2,340. Last date 28/12/2026. Toll free 16120.",
            "Your electricity bill of Tk 2,340 has not been paid yet. Last date 28/12/2026.",
            "যাত্রাবাড়ী ডিভিশন: আপনার বিল ২,৩৪০ টাকা, পরিশোধের শেষ তারিখ ২৮/১২/২০২৬।",
        ).forEach { assertEquals(it, Upcoming(UpcomingKind.Due, dec(28), 234_000), read("DESCO", it)) }
    }

    @Test
    fun aPaidBill_isntDue() {
        assertNull(read("DESCO", "আপনার বিদ্যুৎ বিল ২,৩৪০ টাকা পরিশোধ করা হয়েছে। শেষ তারিখ ছিল ২৮/১২/২০২৬।"))
        assertNull(read("DESCO", "Thank you for your payment of Tk 2,340 against bill due 28/12/2026."))
    }

    @Test
    fun aPack_endsOnItsLastDay_notItsFirst() {
        val end = Upcoming(UpcomingKind.Ends, dec(28), null)
        assertEquals(end, read("GP", "Your 5GB pack is valid from 22 Dec 2026 to 28 Dec 2026."))
        assertEquals(end, read("GP", "আপনার প্যাকের মেয়াদ ২২/১২/২০২৬ থেকে ২৮/১২/২০২৬ পর্যন্ত"))
        assertEquals(end, read("GP", "২৮/১২/২০২৬ তারিখে আপনার প্যাকের মেয়াদ শেষ হবে"))
        assertEquals(end, read("GP", "Your 5GB pack expires 28 Dec 11:59 PM"))
        assertNull(read("GP", "You bought 10GB on 22 Dec 2026. Your pack is valid for 30 days."))
    }

    @Test
    fun aTicket_isReadWithItsTime_andItsBookingNumber() {
        val trip = Upcoming(UpcomingKind.Trip, dec(24), null)
        listOf(
            "Ticket confirmed. Dhaka to Sylhet, Journey 24 Dec 10:30 PM, Seat B2",
            "Ticket confirmed. PNR: 482913, Journey Date: 24-Dec-2026 10:30 PM, Seat B2. Paid Tk 1,200.",
            "আপনার যাত্রার তারিখ ২৪/১২/২০২৬। বাস ছাড়বে রাত ১০:৩০ টায়।",
        ).forEach { assertEquals(it, trip, read("Shohoz", it)) }
    }

    @Test
    fun aPlaceOrASlogan_isntATrip() {
        assertNull(read("DPDC", "২৬/১২/২০২৬ তারিখে যাত্রাবাড়ী এলাকায় সকাল ৯টা থেকে বিদ্যুৎ সরবরাহ বন্ধ থাকবে।"))
        assertNull(read("Robi", "Start your journey with 4G! Visit our store before 31 Dec 2026."))
    }

    @Test
    fun whatIsntComingUp() {
        // Past, too far off, no date, a code, "due to", and a person.
        assertNull(read("DESCO", "Bill Tk 500. Last date 20/12/2026."))
        assertNull(read("City Bank", "Your card is valid till 31/12/2027."))
        assertNull(read("DESCO", "Your bill of Tk 500 is due soon."))
        assertNull(read("DBBL", "Your OTP is 482913, valid till 22 Dec 2026 10:05 PM."))
        assertNull(read("DESCO", "Power will be off due to maintenance on 26 Dec 2026."))
        assertNull(read("01700000000", "The rent is due 28 Dec, Tk 9,000"))
    }

    @Test
    fun theReminder_isNineTheDayBefore_thenThatMorning_thenNone() {
        fun at(
            day: Int,
            hour: Int,
        ) = LocalDateTime.of(2026, 12, day, hour, 0).toInstant(ZoneOffset.UTC).toEpochMilli()

        fun remind(now: Long) = ComingUp.remindAt(dec(24), now, ZoneOffset.UTC)?.let(Instant::ofEpochMilli)
        assertEquals(Instant.ofEpochMilli(at(23, 9)), remind(at(22, 12)))
        assertEquals(Instant.ofEpochMilli(at(24, 9)), remind(at(23, 12)))
        assertNull(remind(at(24, 12)))
    }
}

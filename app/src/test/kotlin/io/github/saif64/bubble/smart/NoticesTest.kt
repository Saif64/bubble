package io.github.saif64.bubble.smart

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

/** Courier and bill texts in the shapes Bangladeshi senders use. Names, numbers and amounts are made up. */
class NoticesTest {
    private val now = 1_800_000_000_000L
    private val hour = 3_600_000L
    private val today = LocalDate.of(2026, 12, 19)

    @Test
    fun steadfast_showsTheNewestTextFirst_andLiftsTheRiderCode() {
        val parcel =
            Notices.parcel(
                listOf(
                    Triple("Steadfast", "Your parcel from Shop Now has been picked up. Track: steadfast.com.bd/t/1234", now - 20 * hour),
                    Triple("Steadfast", "Your parcel is at the Mirpur hub. It will be delivered soon.", now - 3 * hour),
                    Triple("Steadfast", "Rider is on the way. Share OTP 5521 with the rider to receive your parcel.", now - hour),
                ),
                now,
            )!!
        assertEquals("5521", parcel.code)
        assertEquals(
            listOf("Rider is on the way.", "Your parcel is at the Mirpur hub.", "Your parcel from Shop Now has been picked up."),
            parcel.lines.map { it.text },
        )
    }

    @Test
    fun redx_banglaDigitsInTheCode() {
        val parcel = Notices.parcel(listOf(Triple("RedX", "আপনার পার্সেলটি আজ ডেলিভারি হবে। ডেলিভারি কোড: ৪৮২৯", now - hour)), now)!!
        assertEquals("4829", parcel.code)
        assertEquals("আপনার পার্সেলটি আজ ডেলিভারি হবে।", parcel.lines.single().text)
    }

    @Test
    fun anOldCode_isntShown_andATrackingNumberIsntACode() {
        val parcel =
            Notices.parcel(
                listOf(
                    Triple("Pathao Courier", "Your delivery code is 7731.", now - 5 * 24 * hour),
                    Triple("Pathao Courier", "Consignment ID 48291037 has been delivered. Thank you!", now - hour),
                ),
                now,
            )!!
        assertNull(parcel.code)
    }

    @Test
    fun aLongText_isCutAtNinetyCharacters() {
        val long = "Your parcel " + "is still travelling through the country ".repeat(4)
        assertEquals(90, Notices.firstSentence(long).length)
    }

    @Test
    fun aDateRightAfterAShortWord_isRead() {
        assertEquals(LocalDate.of(2026, 12, 28), Notices.bill("WASA bill Tk 850, due 28 Dec 2026.", today).due)
        assertEquals(LocalDate.of(2026, 12, 30), Notices.bill("Total due Tk 5 due date 30 Dec", today).due)
    }

    @Test
    fun noTexts_noParcel() = assertNull(Notices.parcel(emptyList(), now))

    @Test
    fun desco_amountAndNumericDueDate() {
        val bill = Notices.bill("DESCO: Your bill for Nov-2026 is Tk 2,340.00. Last date of payment 22/12/2026.", today)
        assertEquals(234_000L, bill.amountMinor)
        assertEquals(LocalDate.of(2026, 12, 22), bill.due)
    }

    @Test
    fun wasa_wordedDateWithoutYear() {
        val bill = Notices.bill("Dhaka WASA bill BDT 850 is due on 28 Dec. Pay with bKash.", today)
        assertEquals(85_000L, bill.amountMinor)
        assertEquals(LocalDate.of(2026, 12, 28), bill.due)
    }

    @Test
    fun aJanuaryDateInDecember_isNextYear() {
        assertEquals(LocalDate.of(2027, 1, 5), Notices.bill("Titas gas bill Tk 1080 due Jan 5.", today).due)
    }

    @Test
    fun bangla_dueDate() {
        val bill = Notices.bill("আপনার বিদ্যুৎ বিল ১,২০০ টাকা। পরিশোধের শেষ তারিখ ২৫/১২/২০২৬।", today)
        assertEquals(120_000L, bill.amountMinor)
        assertEquals(LocalDate.of(2026, 12, 25), bill.due)
    }

    @Test
    fun aMonthIsAWholeWord() = assertNull(Notices.bill("Bill due at 22 Market Road, Mirpur", today).due)

    @Test
    fun noDueWord_noDate() {
        val bill = Notices.bill("Thank you for paying Tk 500 on 10/12/2026.", today)
        assertEquals(50_000L, bill.amountMinor)
        assertNull(bill.due)
    }
}

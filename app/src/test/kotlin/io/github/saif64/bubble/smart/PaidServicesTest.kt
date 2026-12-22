package io.github.saif64.bubble.smart

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Service texts in the shapes Bangladeshi operators use. Names, codes and amounts are made up. */
class PaidServicesTest {
    private fun read(
        body: String,
        sender: String = "21213",
    ) = PaidServices.read(sender, body)

    private fun running(
        name: String?,
        cost: Long?,
        period: ChargePeriod?,
        stop: String? = null,
        to: String? = null,
    ) = PaidService(name, cost, period, stop, to, stopped = false)

    private fun ended(name: String?) = PaidService(name, null, null, null, null, stopped = true)

    @Test
    fun aStartedService_withItsCost_andHowToStopIt() {
        assertEquals(
            running("News Alert", 278, ChargePeriod.Day, "STOP NA", "21213"),
            read(
                "Dear Customer, News Alert service has been activated. Tk 2.78/day (incl. VAT, SD, SC), auto renewal. " +
                    "To deactivate send STOP NA to 21213.",
            ),
        )
        assertEquals(
            running("Cricket Update", 1_500, ChargePeriod.Week, "STOP CU", "1234"),
            read("You have successfully subscribed to Cricket Update at Tk 15 (with VAT+SD)/week. To cancel, SMS 'STOP CU' to 1234."),
        )
        assertEquals(
            running("Welcome Tune", 3_000, ChargePeriod.Month),
            read("Your Welcome Tune is now activated. Monthly charge: Tk 30.00. To stop dial *121*5#", "GP Info"),
        )
        assertEquals(
            running("Sports Alert", 255, ChargePeriod.Day, "STOP SA", "6464"),
            read("Dear User, Sports Alert has been auto-renewed. Charge Tk 2.55 (Inc VAT SD) daily. To stop: type STOP SA & send to 6464"),
        )
    }

    @Test
    fun aRenewal_andACharge() {
        assertEquals(
            running("Music Plus", 500, null, "STOP MP", "1234"),
            read("Your subscription to Music Plus has been renewed for Tk 5.00. To unsubscribe type STOP MP and send to 1234."),
        )
        assertEquals(
            running("News Alert", 278, null, "NA OFF", "21213"),
            read("Tk 2.78 has been charged for News Alert service. To stop send NA OFF to 21213. Your balance is Tk 20.10"),
        )
    }

    @Test
    fun bangla_inEitherSpelling_andMixed() {
        val texts =
            mapOf(
                "আপনার নিউজ এলার্ট সার্ভিসটি চালু হয়েছে। চার্জ প্রতিদিন ২.৭৮ টাকা। বন্ধ করতে STOP NA লিখে ২১২১৩ নম্বরে পাঠান।" to
                    running("নিউজ এলার্ট", 278, ChargePeriod.Day, "STOP NA", "21213"),
                "প্রিয় গ্রাহক, Music Plus সার্ভিসটি নবায়ন করা হয়েছে। চার্জ ৳৫.০০। বন্ধ করতে STOP MP লিখে পাঠিয়ে দিন 1234 নম্বরে" to
                    running("Music Plus", 500, null, "STOP MP", "1234"),
                "আপনার নিউজ এলার্ট সার্ভিসটি বন্ধ করা হয়েছে।" to ended("নিউজ এলার্ট"),
            )
        texts.forEach { (text, service) ->
            assertEquals(text, service, read(text))
            assertEquals(text, service, read(text.replace("\u09AF\u09BC", "\u09DF").replace("\u09A1\u09BC", "\u09DC")))
        }
    }

    @Test
    fun aStoppedService() {
        assertEquals(ended("Welcome Tune"), read("Welcome Tune has been deactivated successfully."))
        assertEquals(
            ended("Music Plus"),
            read("You have successfully unsubscribed from Music Plus. To activate again send START MP to 1234"),
        )
        assertEquals(ended(null), read("Your service has been stopped."))
        assertEquals(ended(null), read("Your auto-renewal of 5GB pack has been stopped."))
        assertEquals(null, read("Your order has been cancelled."))
        // The last charge beside it changes nothing.
        assertEquals(ended("News Alert"), read("Tk 2.78 was charged today. News Alert service has been cancelled."))
    }

    @Test
    fun anInvitation_orAPlan_isNotAService() {
        listOf(
            "Get News Alert at Tk 2.78/day! To subscribe send START NA to 21213.",
            "News Alert: Tk 2.78/day, auto renewed. Dial *123# to activate. To stop send STOP NA to 21213",
            "নিউজ এলার্ট চালু করতে START NA লিখে ২১২১৩ নম্বরে পাঠান। চার্জ প্রতিদিন ২.৭৮ টাকা।",
            "News Alert service will be renewed tomorrow at Tk 2.78/day. To stop send STOP NA to 21213.",
            "Once activated, News Alert service costs Tk 2.78/day.",
            "News Alert service could not be renewed due to insufficient balance. Tk 2.78/day. To stop send STOP NA to 21213.",
            "News Alert service has not been activated. Tk 2.78/day.",
            "যদি সার্ভিসটি চালু হয়েছে মনে করেন, বন্ধ করতে STOP NA লিখে 21213 নম্বরে পাঠান।",
        ).forEach { assertEquals(it, null, read(it)) }
    }

    @Test
    fun aPackBoughtOnce_aPurchase_orAPersonsText_isNot() {
        listOf(
            "Your 1GB pack has been activated for Tk 29. Validity 3 days. Dial *121# for balance.",
            "10GB internet at Tk 199/month has been activated. It will not be auto renewed.",
            "আপনার ২ জিবি প্যাক চালু হয়েছে। মূল্য ৪৯ টাকা।",
            "Your SIM has been activated. Welcome!",
            "Your coupon has been activated. To unsubscribe send STOP to 1234",
        ).forEach { assertEquals(it, null, read(it)) }
        assertEquals(null, read("Your card has been charged BDT 500 at SHWAPNO. To stop alerts send STOP to 16234", "DBBL"))
        assertEquals(null, read("News Alert service has been activated. Tk 2.78/day", "01711000000"))
        // Unless it renews by itself.
        assertEquals(
            "STOP 1GB",
            read("Your 1GB pack has been activated for Tk 29 with auto renewal. To stop send STOP 1GB to 1234")?.stopText,
        )
    }

    @Test
    fun theStopText_isNeverTheStartText_andACallsPriceIsNotTheCost() {
        val text = "News Alert service activated. Tk 0.50/min for calls. Send HELP NA to 21213 for help, send STOP NA to 21213 to stop"
        assertEquals(running("News Alert", null, null, "STOP NA", "21213"), read(text))
        // Two prices: neither is sure.
        assertEquals(null, read("News Alert service activated. Tk 2.78/day or Tk 15/week. To stop send STOP NA to 21213")?.costMinor)
    }

    @Test
    fun onlyAShortPlainTextToAShortCode_canBeStopped() {
        fun canStop(
            text: String,
            number: String,
        ) = read("News Alert service has been renewed. Tk 2.78/day. To stop send $text to $number")!!.canStop
        assertTrue(canStop("STOP NA", "21213"))
        assertTrue(canStop("STOP NA", "212134"))
        assertFalse(canStop("STOP NA", "01711000000"))
        assertFalse(canStop("STOP NEWS ALERT SERVICE NOW", "21213"))
        assertFalse(canStop("STOP=NA", "21213"))
        assertFalse(read("News Alert service has been renewed. Tk 2.78/day.")!!.canStop)
    }

    @Test
    fun aPackBoughtOnce_andAServiceThatCostsNothing_areLeftOut() {
        assertEquals(null, read("1GB pack activated at Tk 38 for 3 days. To renew dial *121#"))
        assertEquals(null, read("1GB pack activated at Tk 38 for 3 days. Auto renewal is off"))
        assertEquals(null, read("Missed Call Alert service has been activated for free. To stop dial *121*5#"))
        assertEquals(null, read("Your SMS alert service has been activated. To deactivate call 16234", "BRAC-BANK"))
        assertEquals(3_800L, read("1GB pack activated at Tk 38. It renews automatically every 3 days")?.costMinor)
        // Saying how to turn renewal off means that it is on.
        assertEquals(39_900L, read("Your 30GB pack has been activated at Tk 399. To cancel auto renewal dial *121*8*1#")?.costMinor)
        assertEquals(9_800L, read("আপনার ৫ জিবি প্যাক অটো রিনিউ হয়েছে। চার্জ ৯৮ টাকা। অটো রিনিউ বন্ধ করতে ডায়াল *121*৭#")?.costMinor)
        assertEquals(null, read("1GB pack activated at Tk 38 for 3 days, without automatic renewal"))
    }
}

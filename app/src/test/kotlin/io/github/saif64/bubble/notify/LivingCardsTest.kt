package io.github.saif64.bubble.notify

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LivingCardsTest {
    @Test fun codeLife_readsTheMinutesItsTextStates() {
        assertEquals(5, CodeLife.minutesIn("Your OTP is 482913. Valid for 5 minutes. Do not share."))
        assertEquals(3, CodeLife.minutesIn("Code 4821 expires in 3 min"))
        assertEquals(2, CodeLife.minutesIn("আপনার কোড ৪৮২১, মেয়াদ ২ মিনিট"))
    }

    @Test fun codeLife_isTenMinutes_whenTheTextDoesntSay() {
        assertEquals(CodeLife.DEFAULT_MINUTES, CodeLife.minutesIn("Your verification code is 482913."))
        // Minutes that aren't about the code's life don't count.
        assertEquals(CodeLife.DEFAULT_MINUTES, CodeLife.minutesIn("Code 482913. Your ride is 5 min away."))
    }

    @Test fun codeLife_isAtMostAnHour() {
        assertEquals(60, CodeLife.minutesIn("Code 482913, valid for 1440 minutes"))
    }

    @Test fun deliveryStage_readsOnlyWhatTheTextStates() {
        assertEquals(DeliveryStage.OnTheWay, DeliveryStage.of("Your parcel is out for delivery. Rider: 01711000000, code 4821"))
        assertEquals(DeliveryStage.OnTheWay, DeliveryStage.of("Your order is on the way!"))
        assertEquals(DeliveryStage.Delivered, DeliveryStage.of("Your parcel has been delivered. Thank you."))
        assertEquals(DeliveryStage.Delivered, DeliveryStage.of("Your rider was on the way and the parcel is delivered"))
        // "Will be delivered" is a promise, not a delivery.
        assertNull(DeliveryStage.of("Your parcel will be delivered within 3 days"))
        assertNull(DeliveryStage.of("Your parcel has been booked with Steadfast"))
    }
}

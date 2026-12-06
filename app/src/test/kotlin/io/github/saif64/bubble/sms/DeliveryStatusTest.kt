package io.github.saif64.bubble.sms

import android.provider.Telephony.Sms
import org.junit.Assert.assertEquals
import org.junit.Test

/** TP-Status ranges from 3GPP TS 23.040 §9.2.3.15. */
class DeliveryStatusTest {
    @Test fun received_isComplete() = assertEquals(Sms.STATUS_COMPLETE, SentStatusReceiver.deliveryStatus(0x00))

    @Test fun forwardedUnconfirmed_isComplete() = assertEquals(Sms.STATUS_COMPLETE, SentStatusReceiver.deliveryStatus(0x01))

    @Test fun congestionStillTrying_isPending() = assertEquals(Sms.STATUS_PENDING, SentStatusReceiver.deliveryStatus(0x20))

    @Test fun permanentError_isFailed() = assertEquals(Sms.STATUS_FAILED, SentStatusReceiver.deliveryStatus(0x41))

    @Test fun temporaryErrorGivenUp_isFailed() = assertEquals(Sms.STATUS_FAILED, SentStatusReceiver.deliveryStatus(0x60))
}

package io.github.saif64.bubble.data

import android.provider.Telephony.Sms
import org.junit.Assert.assertEquals
import org.junit.Test

class StatusTest {
    @Test fun inbox_isReceived() = assertEquals(MessageStatus.Received, statusOf(Sms.MESSAGE_TYPE_INBOX, Sms.STATUS_NONE))

    @Test fun outboxAndQueued_arePending() {
        assertEquals(MessageStatus.Pending, statusOf(Sms.MESSAGE_TYPE_OUTBOX, Sms.STATUS_NONE))
        assertEquals(MessageStatus.Pending, statusOf(Sms.MESSAGE_TYPE_QUEUED, Sms.STATUS_NONE))
    }

    @Test fun failedType_isFailed() = assertEquals(MessageStatus.Failed, statusOf(Sms.MESSAGE_TYPE_FAILED, Sms.STATUS_NONE))

    @Test fun sentWithoutReport_isSent() {
        assertEquals(MessageStatus.Sent, statusOf(Sms.MESSAGE_TYPE_SENT, Sms.STATUS_NONE))
        assertEquals(MessageStatus.Sent, statusOf(Sms.MESSAGE_TYPE_SENT, Sms.STATUS_PENDING))
    }

    @Test fun sentWithCompleteReport_isDelivered() =
        assertEquals(
            MessageStatus.Delivered,
            statusOf(Sms.MESSAGE_TYPE_SENT, Sms.STATUS_COMPLETE),
        )

    @Test fun sentWithFailedReport_isFailed() = assertEquals(MessageStatus.Failed, statusOf(Sms.MESSAGE_TYPE_SENT, Sms.STATUS_FAILED))
}

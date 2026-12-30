package io.github.saif64.bubble.sms.mms

import io.github.saif64.bubble.rust.Answer
import io.github.saif64.bubble.rust.Call
import io.github.saif64.bubble.rust.ask

/**
 * Parses the MMS PDUs Bubble receives (OMA-TS-MMS_ENC §6, `mms/parse.rs`): `m-notification-ind` from the WAP push and
 * `m-retrieve-conf` from `SmsManager.downloadMultimediaMessage`. Behaviour follows AOSP's `PduParser` (ADR-006).
 */
object MmsPduParser {
    /** The parsed PDU, or `null` when [pdu] is malformed or of another message type. Never throws. */
    fun parse(pdu: ByteArray): MmsPdu? =
        ask(Call.ReadMms, pdu) {
            if (isEmpty()) return@ask null
            val location = text()
            if (location != null) NotificationInd(text().orEmpty(), location, text(), text(), long()) else retrieved()
        }

    private fun Answer.retrieved() =
        RetrieveConf(
            transactionId = text(),
            messageId = text(),
            from = text(),
            to = list { text().orEmpty() },
            cc = list { text().orEmpty() },
            subject = text(),
            date = long(),
            contentType = text().orEmpty(),
            parts = list { MmsPart(text().orEmpty(), bytes() ?: ByteArray(0), int() ?: 0, text(), text(), text()) },
        )
}

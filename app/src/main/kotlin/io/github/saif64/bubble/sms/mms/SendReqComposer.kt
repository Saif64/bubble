package io.github.saif64.bubble.sms.mms

import io.github.saif64.bubble.rust.Call
import io.github.saif64.bubble.rust.ask

/**
 * Builds `m-send-req` PDUs (OMA-TS-MMS_ENC §6.1.1, `mms/compose.rs`) for `SmsManager.sendMultimediaMessage`. Encoding
 * choices follow AOSP's `PduComposer` (ADR-006).
 */
object SendReqComposer {
    /**
     * @param transactionId unique for each send, e.g. "T" plus random hex; the MMSC echoes it in `m-send-conf`.
     * @param to phone numbers or e-mail addresses; two or more make a group MMS.
     * @param parts text and media in display order. A SMIL part that lays them out is added first.
     * @throws IllegalArgumentException when [to] or [parts] is empty, or an address has no digits and no "@".
     */
    fun compose(
        transactionId: String,
        to: List<String>,
        parts: List<MmsPart>,
        subject: String? = null,
    ): ByteArray {
        require(to.isNotEmpty()) { "An MMS needs at least one recipient" }
        require(parts.isNotEmpty()) { "An MMS needs at least one part" }
        val sent = parts.map { arrayOf<Any?>(it.contentType, it.data, it.charset, it.name, it.contentId, it.contentLocation) }
        val pdu = ask(Call.WriteMms, transactionId, to, sent, subject) { bytes() }
        return requireNotNull(pdu) { "Recipient is not a phone number or e-mail address" }
    }
}

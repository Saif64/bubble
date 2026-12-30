package io.github.saif64.bubble.sms.mms

import io.github.saif64.bubble.rust.Call
import io.github.saif64.bubble.rust.ask

/**
 * One part of an MMS: text, an image, SMIL or anything else.
 *
 * @property charset the IANA MIBenum of [data]'s text encoding (106 = UTF-8), or 0 when not given.
 * @property name the file name; also used as Content-Location and in the SMIL when sending.
 * @property contentId the Content-ID, with its angle brackets, e.g. `<image_0>`.
 */
class MmsPart(
    val contentType: String,
    val data: ByteArray,
    val charset: Int = 0,
    val name: String? = null,
    val contentId: String? = null,
    val contentLocation: String? = null,
) {
    /** [data] decoded with [charset]; UTF-8 when the charset is missing or unknown. */
    fun text(): String = ask(Call.MmsText, charset, data) { text() }.orEmpty()

    companion object {
        private const val UTF_8 = 106

        /** A UTF-8 text/plain part. */
        fun text(text: String): MmsPart = MmsPart("text/plain", text.toByteArray(), charset = UTF_8)
    }
}

/** A PDU Bubble reads. Anything else parses to `null`. */
sealed interface MmsPdu

/** `m-notification-ind`: a new MMS is waiting at [contentLocation] for `SmsManager.downloadMultimediaMessage`. */
data class NotificationInd(
    val transactionId: String,
    val contentLocation: String,
    val from: String?,
    val subject: String?,
    val messageSize: Long?,
) : MmsPdu

/**
 * `m-retrieve-conf`: a downloaded MMS. Group members are [from] plus [to] and [cc] (one of them is
 * this phone's own number). Addresses have their `/TYPE=PLMN` suffix removed.
 *
 * @property date seconds since the epoch, as the MMSC stamped it.
 * @property contentType the root content type, e.g. `application/vnd.wap.multipart.related`.
 */
data class RetrieveConf(
    val transactionId: String?,
    val messageId: String?,
    val from: String?,
    val to: List<String>,
    val cc: List<String>,
    val subject: String?,
    val date: Long?,
    val contentType: String,
    val parts: List<MmsPart>,
) : MmsPdu

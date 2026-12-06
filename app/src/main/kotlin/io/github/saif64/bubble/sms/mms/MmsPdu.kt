package io.github.saif64.bubble.sms.mms

import java.nio.charset.Charset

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
    fun text(): String = String(data, MmsCharsets.forMibEnum(charset))

    companion object {
        /** A UTF-8 text/plain part. */
        fun text(text: String): MmsPart = MmsPart("text/plain", text.toByteArray(), charset = MmsCharsets.UTF_8)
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

/** Character sets by IANA MIBenum, as used in MMS headers. */
internal object MmsCharsets {
    const val UTF_8 = 106

    fun forMibEnum(mib: Int): Charset =
        when (mib) {
            3 -> Charsets.US_ASCII
            4 -> Charsets.ISO_8859_1
            1000, 1013 -> Charsets.UTF_16BE
            1015 -> Charsets.UTF_16
            else -> Charsets.UTF_8
        }
}

/** MMS and WSP constants (OMA-TS-MMS_ENC §7, WAP-230-WSP Appendix A), matching AOSP's `PduHeaders` and `PduPart`. */
internal object Pdu {
    const val CC = 0x82
    const val CONTENT_LOCATION = 0x83
    const val CONTENT_TYPE = 0x84
    const val DATE = 0x85
    const val FROM = 0x89
    const val MESSAGE_CLASS = 0x8A
    const val MESSAGE_ID = 0x8B
    const val MESSAGE_TYPE = 0x8C
    const val MMS_VERSION = 0x8D
    const val MESSAGE_SIZE = 0x8E
    const val SUBJECT = 0x96
    const val TO = 0x97
    const val TRANSACTION_ID = 0x98

    const val TYPE_SEND_REQ = 0x80
    const val TYPE_NOTIFICATION_IND = 0x82
    const val TYPE_RETRIEVE_CONF = 0x84

    const val VERSION_1_2 = 0x92
    const val CLASS_PERSONAL = 0x80
    const val ADDRESS_PRESENT = 0x80
    const val INSERT_ADDRESS = 0x81

    // Content-Type parameters and part headers.
    const val P_CHARSET = 0x81
    const val P_NAME = 0x85
    const val P_FILENAME = 0x86
    const val P_TYPE = 0x89
    const val P_START = 0x8A
    const val P_NAME_V14 = 0x97
    const val P_FILENAME_V14 = 0x98
    const val H_CONTENT_LOCATION = 0x8E
    const val H_CONTENT_ID = 0xC0

    const val MULTIPART_RELATED = "application/vnd.wap.multipart.related"
    const val MULTIPART_MIXED = "application/vnd.wap.multipart.mixed"

    /** WSP well-known content types, indexed by their short-integer code. */
    val contentTypes =
        listOf(
            "*/*",
            "text/*",
            "text/html",
            "text/plain",
            "text/x-hdml",
            "text/x-ttml",
            "text/x-vCalendar",
            "text/x-vCard",
            "text/vnd.wap.wml",
            "text/vnd.wap.wmlscript",
            "text/vnd.wap.wta-event",
            "multipart/*",
            "multipart/mixed",
            "multipart/form-data",
            "multipart/byteranges",
            "multipart/alternative",
            "application/*",
            "application/java-vm",
            "application/x-www-form-urlencoded",
            "application/x-hdmlc",
            "application/vnd.wap.wmlc",
            "application/vnd.wap.wmlscriptc",
            "application/vnd.wap.wta-eventc",
            "application/vnd.wap.uaprof",
            "application/vnd.wap.wtls-ca-certificate",
            "application/vnd.wap.wtls-user-certificate",
            "application/x-x509-ca-cert",
            "application/x-x509-user-cert",
            "image/*",
            "image/gif",
            "image/jpeg",
            "image/tiff",
            "image/png",
            "image/vnd.wap.wbmp",
            "application/vnd.wap.multipart.*",
            MULTIPART_MIXED,
            "application/vnd.wap.multipart.form-data",
            "application/vnd.wap.multipart.byteranges",
            "application/vnd.wap.multipart.alternative",
            "application/xml",
            "text/xml",
            "application/vnd.wap.wbxml",
            "application/x-x968-cross-cert",
            "application/x-x968-ca-cert",
            "application/x-x968-user-cert",
            "text/vnd.wap.si",
            "application/vnd.wap.sic",
            "text/vnd.wap.sl",
            "application/vnd.wap.slc",
            "text/vnd.wap.co",
            "application/vnd.wap.coc",
            MULTIPART_RELATED,
            "application/vnd.wap.sia",
            "text/vnd.wap.connectivity-xml",
            "application/vnd.wap.connectivity-wbxml",
            "application/pkcs7-mime",
            "application/vnd.wap.hashed-certificate",
            "application/vnd.wap.signed-certificate",
            "application/vnd.wap.cert-response",
            "application/xhtml+xml",
            "application/wml+xml",
            "text/css",
            "application/vnd.wap.mms-message",
            "application/vnd.wap.rollover-certificate",
            "application/vnd.wap.locc+wbxml",
            "application/vnd.wap.loc+xml",
            "application/vnd.syncml.dm+wbxml",
            "application/vnd.syncml.dm+xml",
            "application/vnd.syncml.notification",
            "application/vnd.wap.xhtml+xml",
            "application/vnd.wv.csp.cir",
            "application/vnd.oma.dd+xml",
            "application/vnd.oma.drm.message",
            "application/vnd.oma.drm.content",
            "application/vnd.oma.drm.rights+xml",
            "application/vnd.oma.drm.rights+wbxml",
            "application/vnd.wv.csp+xml",
            "application/vnd.wv.csp+wbxml",
            "application/vnd.syncml.ds.notification",
            "audio/*",
            "video/*",
            "application/vnd.oma.dd2+xml",
            "application/mikey",
        )
}

package io.github.saif64.bubble.sms

import android.content.ContentResolver
import android.content.ContentValues
import android.net.Uri
import android.provider.Telephony.Sms

/** One incoming SMS after its PDUs are joined. */
data class IncomingSms(
    val address: String,
    val body: String,
    val sentAt: Long,
    val receivedAt: Long,
    val subId: Int,
)

/**
 * The write-first step of the OTP path (spec §8): stores the SMS in Android's message store before anything
 * else runs. Retries once; the caller must still notify if both attempts fail.
 */
object SmsInbox {
    fun insertIncoming(
        resolver: ContentResolver,
        sms: IncomingSms,
    ): Uri? {
        val values =
            ContentValues().apply {
                put(Sms.ADDRESS, sms.address)
                put(Sms.BODY, sms.body)
                put(Sms.DATE, sms.receivedAt)
                put(Sms.DATE_SENT, sms.sentAt)
                put(Sms.READ, 0)
                put(Sms.SEEN, 0)
                put(Sms.TYPE, Sms.MESSAGE_TYPE_INBOX)
                put(Sms.SUBSCRIPTION_ID, sms.subId)
            }
        return runCatching { resolver.insert(Sms.Inbox.CONTENT_URI, values) }.getOrNull()
            ?: runCatching { resolver.insert(Sms.Inbox.CONTENT_URI, values) }.getOrNull()
    }
}

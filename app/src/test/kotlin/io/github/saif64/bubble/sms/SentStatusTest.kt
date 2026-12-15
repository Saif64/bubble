package io.github.saif64.bubble.sms

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Looper
import android.provider.Telephony.Sms
import io.github.saif64.bubble.testing.FakeTelephony
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class SentStatusTest {
    private val app = RuntimeEnvironment.getApplication()
    private val store = FakeTelephony.install()

    /** The radio's report for one part of a two-part text. */
    private fun report(
        id: Long,
        part: Int,
        result: Int,
    ) {
        val intent =
            Intent(app, SentStatusReceiver::class.java)
                .setAction(SentStatusReceiver.ACTION_SENT)
                .setData(Uri.parse("content://sms/$id"))
                .putExtra(SentStatusReceiver.EXTRA_PART, part)
                .putExtra(SentStatusReceiver.EXTRA_PARTS, 2)
        app.sendOrderedBroadcast(intent, null, null, null, result, null, null)
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun type(id: Long) =
        app.contentResolver.query(Uri.parse("content://sms/$id"), arrayOf(Sms.TYPE), null, null, null)!!.use {
            it.moveToFirst()
            it.getInt(0)
        }

    @Test
    fun aFailedPartIsNotHiddenByALaterOneThatWent() {
        val id = store.sms("01700000001", "a long text", 1_000, sent = true)
        report(id, 0, 1)
        report(id, 1, Activity.RESULT_OK)
        assertEquals(Sms.MESSAGE_TYPE_FAILED, type(id))
    }

    @Test
    fun everyPartSent_isSent() {
        val id = store.sms("01700000001", "a long text", 1_000, sent = true)
        report(id, 0, Activity.RESULT_OK)
        report(id, 1, Activity.RESULT_OK)
        assertEquals(Sms.MESSAGE_TYPE_SENT, type(id))
    }

    @Test
    fun deliveryReportsOff_asksForNone() {
        val sender = SmsSender(app)

        fun status(uri: Uri) =
            app.contentResolver.query(uri, arrayOf(Sms.STATUS), null, null, null)!!.use {
                it.moveToFirst()
                it.getInt(0)
            }
        assertEquals(Sms.STATUS_NONE, status(sender.send("01700000001", "hi", 1, deliveryReports = false)!!))
        assertEquals(Sms.STATUS_PENDING, status(sender.send("01700000001", "hi", 1, deliveryReports = true)!!))
    }
}

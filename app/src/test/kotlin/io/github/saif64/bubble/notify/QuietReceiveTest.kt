package io.github.saif64.bubble.notify

import android.Manifest
import android.app.NotificationManager
import io.github.saif64.bubble.BubbleApp
import io.github.saif64.bubble.data.BlockType
import io.github.saif64.bubble.sms.IncomingSms
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

/** Blocked senders and words are stored but never announced (spec §7.18); everything else is. */
@RunWith(RobolectricTestRunner::class)
class QuietReceiveTest {
    private val app = RuntimeEnvironment.getApplication() as BubbleApp
    private val graph = app.graph

    private fun posted() = shadowOf(app.getSystemService(NotificationManager::class.java)).allNotifications.size

    private fun sms(
        address: String,
        body: String,
    ) = IncomingSms(address, body, 1, 2, 1)

    @Test fun blockedNumbersAndWords_stayQuiet() =
        runBlocking {
            shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
            graph.blocks.block(BlockType.Number, "01711000456")
            graph.blocks.block(BlockType.Word, "লটারি")
            graph.onSmsReceived(sms("+8801711000456", "hi"), saved = true)
            graph.onSmsReceived(sms("01811000000", "আপনি লটারি জিতেছেন"), saved = true)
            assertEquals(0, posted())
            graph.onSmsReceived(sms("01911000000", "Your code is 482913"), saved = true)
            assertEquals(1, posted())
        }
}

package io.github.saif64.bubble

import android.content.Intent
import android.net.Uri
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class IntentRouteTest {
    private fun route(intent: Intent) = MainActivity.routeOf(intent)

    @Test fun sendTo_prefillsRecipientsAndLinkBody() =
        assertEquals(
            Route.NewMessage(listOf("01711000000", "01811000000"), "See you at 8"),
            route(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:01711000000,01811000000?body=See%20you%20at%208"))),
        )

    @Test fun smsBodyExtra_winsOverTheLink() =
        assertEquals(
            Route.NewMessage(listOf("16216"), "STOP"),
            route(Intent(Intent.ACTION_VIEW, Uri.parse("sms:16216")).putExtra("sms_body", "STOP")),
        )

    @Test fun sharedText_opensAnEmptyToField() =
        assertEquals(
            Route.NewMessage(emptyList(), "Look at this"),
            route(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "Look at this")),
        )

    @Test fun ownChatLinks_openTheChat() =
        assertEquals(
            Route.Chat(42),
            route(MainActivity.openThread(RuntimeEnvironment.getApplication(), 42)),
        )

    @Test fun launcherIntent_opensNothingExtra() = assertNull(route(Intent(Intent.ACTION_MAIN)))
}

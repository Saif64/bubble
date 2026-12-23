package io.github.saif64.bubble.notify

import android.widget.FrameLayout
import android.widget.RemoteViews
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import io.github.saif64.bubble.smart.MoneyDirection
import io.github.saif64.bubble.smart.SmartCategory
import io.github.saif64.bubble.smart.SmartResult
import io.github.saif64.bubble.testing.PHONE
import io.github.saif64.bubble.testing.snap
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import androidx.compose.ui.graphics.Color as ComposeColor

/** Bubble's own part of the code and bank notifications, inflated as Android does, on the shade's colour (ADR-016). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NotificationViewsScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private fun all(): List<RemoteViews> {
        val artist = NotificationArtist(RuntimeEnvironment.getApplication())
        val code = SmartResult(SmartCategory.Codes, code = "482913")
        val moneyIn = SmartResult(SmartCategory.Money, amountMinor = 250_000, direction = MoneyDirection.In)
        val moneyOut = SmartResult(SmartCategory.Money, amountMinor = 125_000, direction = MoneyDirection.Out)
        val drawn =
            listOf(
                artist.draw("My Bank", "Your OTP is 482913 for Tk 1,250 at SHWAPNO. Never share it.", code, codeLeftMs = 4 * 60_000L),
                artist.draw("bKash", "Cash In Tk 2,500.00 from 01712345678 successful. Balance Tk 18,450.40.", moneyIn),
                artist.draw("My Bank", "Your card was charged Tk 1,250.00.", moneyOut),
                artist.moneyToday(
                    1_250_000,
                    324_000,
                    listOf("bKash · Received ৳2,500", "My Bank · Sent ৳1,250", "EBL · Your card has been blocked"),
                    more = 2,
                    text = "Cash In Tk 2,500.00 successful.",
                ),
                // Nothing came in: only the out total shows, and the low balance names its bank.
                artist.moneyToday(0, 64_000, listOf("My Bank · Sent ৳640"), more = 0, text = "My Bank balance low, ৳12.30"),
            ).filterNotNull()
        return drawn.flatMap { listOf(it.small, it.big) }
    }

    private fun show(
        shade: ComposeColor,
        fontScale: Float = 1f,
    ) = compose.snap(fontScale) {
        Column(
            Modifier.fillMaxWidth().background(shade).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            all().forEach { views ->
                AndroidView({ context -> FrameLayout(context).apply { addView(views.apply(context, this)) } }, Modifier.fillMaxWidth())
            }
        }
    }

    @Test
    @Config(qualifiers = PHONE)
    fun notifications_night() = show(ComposeColor(0xFF1A1B21))

    @Test
    @Config(qualifiers = "w412dp-h915dp-notnight-xxhdpi")
    fun notifications_day() = show(ComposeColor(0xFFEFEDF6))

    @Test
    @Config(qualifiers = "w412dp-h1400dp-night-xxhdpi")
    fun notifications_night_font200() = show(ComposeColor(0xFF1A1B21), fontScale = 2f)
}

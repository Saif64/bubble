package io.github.saif64.bubble.notify

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.ContextThemeWrapper
import android.view.View
import android.widget.FrameLayout
import android.widget.RemoteViews
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.saif64.bubble.R
import io.github.saif64.bubble.smart.MoneyDirection
import io.github.saif64.bubble.smart.SmartCategory
import io.github.saif64.bubble.smart.SmartResult
import io.github.saif64.bubble.testing.PHONE
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.roundToInt

/** Bubble's own part of the code and bank notifications, inflated as Android does, on the shade's colour (ADR-016). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NotificationViewsScreenshotTest {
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

    /** All of them under one another on the shade's colour, as wide as the phone. */
    private fun show(
        shade: Int,
        fontScale: Float = 1f,
    ) {
        RuntimeEnvironment.setFontScale(fontScale)
        val app = RuntimeEnvironment.getApplication()
        val context = ContextThemeWrapper(app, R.style.Theme_Bubble)
        val metrics = app.resources.displayMetrics
        val (edge, apart) = (EDGE * metrics.density).roundToInt() to (APART * metrics.density).roundToInt()
        // What no longer fits the phone is left out, as in a list that doesn't scroll.
        var left = metrics.heightPixels - 2 * edge
        val rows =
            all().map { views ->
                FrameLayout(context).apply {
                    addView(views.apply(context, this))
                    measure(
                        View.MeasureSpec.makeMeasureSpec(metrics.widthPixels - 2 * edge, View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(maxOf(left, 0), View.MeasureSpec.AT_MOST),
                    )
                    layout(0, 0, measuredWidth, measuredHeight)
                    left -= measuredHeight + apart
                }
            }
        val high = 2 * edge + rows.sumOf { it.height } + (rows.size - 1) * apart
        val picture = Bitmap.createBitmap(metrics.widthPixels, minOf(high, metrics.heightPixels), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(picture)
        canvas.drawColor(shade)
        canvas.translate(edge.toFloat(), edge.toFloat())
        rows.forEach {
            it.draw(canvas)
            canvas.translate(0f, (it.height + apart).toFloat())
        }
        picture.captureRoboImage()
    }

    @Test
    @Config(qualifiers = PHONE)
    fun notifications_night() = show(0xFF1A1B21.toInt())

    @Test
    @Config(qualifiers = "w412dp-h915dp-notnight-xxhdpi")
    fun notifications_day() = show(0xFFEFEDF6.toInt())

    @Test
    @Config(qualifiers = "w412dp-h1400dp-night-xxhdpi")
    fun notifications_night_font200() = show(0xFF1A1B21.toInt(), fontScale = 2f)

    private companion object {
        /** Room round them and between them, in dp. */
        const val EDGE = 15.6f
        const val APART = 13f
    }
}

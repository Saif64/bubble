package io.github.saif64.bubble.notify

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.SystemClock
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.core.graphics.createBitmap
import io.github.saif64.bubble.R
import io.github.saif64.bubble.design.taka
import io.github.saif64.bubble.smart.MoneyDirection
import io.github.saif64.bubble.smart.ReceiptParser
import io.github.saif64.bubble.smart.SmartCategory
import io.github.saif64.bubble.smart.SmartResult
import io.github.saif64.bubble.smart.maskParty
import io.github.saif64.bubble.smartinbox.moneyKind
import io.github.saif64.bubble.smartinbox.signedTaka
import io.github.saif64.bubble.smartinbox.spacedCode
import kotlin.math.ceil

/** A notification's own content: [small] when collapsed and as a pop-up, [big] when opened. */
class NotificationViews(
    val small: RemoteViews,
    val big: RemoteViews,
)

/**
 * Draws a code and a bank text the way Bubble shows them (ADR-015, ADR-016): straight on the shade, with no card or
 * bubble around them. Chats are left to Android's conversation style. Android's own process inflates these, so they use
 * plain views and the oldest `RemoteViews` calls only, plus a counting-down `Chronometer`.
 */
class NotificationArtist(
    private val context: Context,
) {
    /**
     * [newest] is the text being announced. [codeLeftMs] is how long a code has left, for its ring. Null when [draws]
     * says Bubble has no card for this text.
     */
    fun draw(
        name: String,
        newest: String,
        smart: SmartResult,
        codeLeftMs: Long = 0,
    ): NotificationViews? {
        val code = smart.code
        val amount = smart.amountMinor
        return when {
            smart.category == SmartCategory.Codes && code != null -> ticket(name, code, newest, codeLeftMs)
            smart.category == SmartCategory.Money && amount != null -> receipt(name, amount, smart.direction, newest)
            else -> null
        }
    }

    /**
     * Whether [draw] has a card of its own for this text: a code's ticket or a bank text's receipt. Chats are left to
     * Android's conversation style (ADR-016), which keeps the Conversations section, bubbles and priority.
     */
    fun draws(smart: SmartResult): Boolean =
        (smart.category == SmartCategory.Codes && smart.code != null) ||
            (smart.category == SmartCategory.Money && smart.amountMinor != null)

    /**
     * Money today (ADR-016): the day's money in and out as one card, with a line for each bank text under it, newest
     * first (2.9.1). [lines] are "bKash · Received ৳2,500"; [more] counts the texts left out for room; [text] is a low
     * balance warning or the newest text's first sentence. A total with nothing on it is left out.
     */
    fun moneyToday(
        inMinor: Long,
        outMinor: Long,
        lines: List<String>,
        more: Int,
        text: String,
    ): NotificationViews {
        val label = context.getString(R.string.money_today)
        val inPicture = if (inMinor > 0) number(signedTaka(inMinor, MoneyDirection.In.name)) else null
        val outPicture = if (outMinor > 0) number(signedTaka(outMinor, MoneyDirection.Out.name)) else null

        fun fill(layout: Int) =
            views(layout).apply {
                if (inPicture == null) {
                    setViewVisibility(R.id.notify_number_in, View.GONE)
                } else {
                    setImageViewBitmap(R.id.notify_number_in, inPicture)
                    setContentDescription(R.id.notify_number_in, context.getString(R.string.money_today_in, taka(inMinor)))
                }
                if (outPicture == null) {
                    setViewVisibility(R.id.notify_number, View.GONE)
                } else {
                    setImageViewBitmap(R.id.notify_number, outPicture)
                    setContentDescription(R.id.notify_number, context.getString(R.string.money_today_out, taka(outMinor)))
                }
            }
        val small = fill(R.layout.notify_money_today)
        val rest = lines.size - 1 + more
        small.setTextViewText(R.id.notify_name, label)
        small.setTextViewText(
            R.id.notify_detail,
            if (rest > 0) "${lines.first()} · ${context.getString(R.string.notify_money_today_more, rest)}" else lines.first(),
        )
        small.fit(R.id.notify_name, 14f)
        small.fit(R.id.notify_detail, 12f)
        val big = fill(R.layout.notify_money_today_big)
        big.setTextViewText(R.id.notify_detail, label)
        val rows = if (more > 0) lines + context.getString(R.string.notify_money_more, more) else lines
        rows.forEach { line ->
            big.addView(R.id.notify_rows, views(R.layout.notify_money_row).apply { setTextViewText(R.id.notify_row, line) })
        }
        big.setTextViewText(R.id.notify_text, text)
        return NotificationViews(small, big)
    }

    private fun ticket(
        name: String,
        code: String,
        text: String,
        leftMs: Long,
    ): NotificationViews {
        val label = context.getString(R.string.code_from, name)
        val digits = number(spacedCode(code))

        fun fill(layout: Int) =
            views(layout).apply {
                setTextViewText(R.id.notify_name, label)
                // Large text would leave the code no room, and the code is what matters.
                fit(R.id.notify_name, 12f, most = 1f)
                setImageViewBitmap(R.id.notify_number, digits)
                setContentDescription(R.id.notify_number, code)
                if (leftMs > 0) {
                    setChronometer(R.id.notify_left, SystemClock.elapsedRealtime() + leftMs, null, true)
                    setChronometerCountDown(R.id.notify_left, true)
                } else {
                    setViewVisibility(R.id.notify_ring, View.GONE)
                }
            }
        return NotificationViews(
            fill(R.layout.notify_ticket),
            fill(R.layout.notify_ticket_big).apply { setTextViewText(R.id.notify_text, text) },
        )
    }

    private fun receipt(
        name: String,
        amountMinor: Long,
        direction: MoneyDirection?,
        text: String,
    ): NotificationViews {
        val kind =
            moneyKind(text) ?: context.getString(
                when (direction) {
                    MoneyDirection.In -> R.string.money_received
                    MoneyDirection.Out -> R.string.money_paid
                    null -> R.string.money_notice
                },
            )
        val amount = signedTaka(amountMinor, direction?.name)
        val picture = number(amount)
        val image = if (direction == MoneyDirection.In) R.id.notify_number_in else R.id.notify_number

        fun fill(layout: Int) =
            views(layout).apply {
                setImageViewBitmap(image, picture)
                setContentDescription(image, amount)
                setViewVisibility(image, View.VISIBLE)
            }
        val small = fill(R.layout.notify_receipt)
        small.setTextViewText(R.id.notify_name, kind)
        small.setTextViewText(R.id.notify_detail, name)
        small.fit(R.id.notify_name, 14f)
        small.fit(R.id.notify_detail, 12f)
        val big = fill(R.layout.notify_receipt_big)
        big.setTextViewText(R.id.notify_detail, "$name · $kind")
        big.setTextViewText(R.id.notify_text, text)
        val parsed = ReceiptParser.parse(text)
        val fields =
            listOfNotNull(
                parsed.party?.let {
                    context.getString(if (direction == MoneyDirection.In) R.string.receipt_from else R.string.receipt_to) to maskParty(it)
                },
                parsed.balanceMinor?.let { context.getString(R.string.receipt_balance) to taka(it) },
            ).joinToString(" · ") { (label, value) -> "$label $value" }
        if (fields.isEmpty()) {
            big.setViewVisibility(R.id.notify_tear, View.GONE)
            big.setViewVisibility(R.id.notify_fields, View.GONE)
        } else {
            big.setTextViewText(R.id.notify_fields, fields)
        }
        return NotificationViews(small, big)
    }

    private fun views(layout: Int) = RemoteViews(context.packageName, layout)

    /** [size] with the user's text size, up to [most]: a collapsed notification is never taller than 48dp. */
    private fun RemoteViews.fit(
        id: Int,
        size: Float,
        most: Float = 1.3f,
    ) = setTextViewTextSize(
        id,
        TypedValue.COMPLEX_UNIT_DIP,
        size *
            context.resources.configuration.fontScale
                .coerceAtMost(most),
    )

    /**
     * [text] in the app's number type. Android's process can't load Bubble's fonts, so it gets a picture: white, for the
     * layout to tint.
     */
    private fun number(text: String): Bitmap {
        val paint =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = context.resources.getFont(R.font.bricolage_extrabold)
                textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, NUMBER_DP, context.resources.displayMetrics)
                fontFeatureSettings = "tnum"
                color = Color.WHITE
            }
        val metrics = paint.fontMetrics
        val bitmap = createBitmap(ceil(paint.measureText(text)).toInt().coerceAtLeast(1), ceil(metrics.descent - metrics.ascent).toInt())
        Canvas(bitmap).drawText(text, 0f, -metrics.ascent, paint)
        return bitmap
    }

    private companion object {
        const val NUMBER_DP = 40f
    }
}

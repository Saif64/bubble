package io.github.saif64.bubble.notify

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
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
 * Draws a text the way Bubble shows it (ADR-015): a code as the ticket, a bank text as a receipt, the rest as chat
 * bubbles. Android's own process inflates these, so they use plain views and the oldest `RemoteViews` calls only.
 */
class NotificationArtist(
    private val context: Context,
) {
    /** [texts] are the unread ones, oldest first; the last is the one being announced. */
    fun draw(
        name: String,
        avatar: Bitmap,
        texts: List<String>,
        smart: SmartResult,
    ): NotificationViews {
        val newest = texts.last()
        val code = smart.code
        val amount = smart.amountMinor
        return when {
            smart.category == SmartCategory.Codes && code != null -> ticket(name, code, newest)
            smart.category == SmartCategory.Money && amount != null -> receipt(name, amount, smart.direction, newest)
            else -> bubbles(name, avatar, texts)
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
     * Money today (ADR-016): the day's money in and out as one card, with the newest text under it. [newest] is
     * "bKash · Received ৳2,500"; [text] is a low balance warning or the newest text's first sentence.
     */
    fun moneyToday(
        inMinor: Long,
        outMinor: Long,
        newest: String,
        text: String,
    ): NotificationViews {
        val label = context.getString(R.string.money_today)
        val moneyIn = signedTaka(inMinor, MoneyDirection.In.name)
        val moneyOut = signedTaka(outMinor, MoneyDirection.Out.name)
        val inPicture = number(moneyIn)
        val outPicture = number(moneyOut)

        fun fill(layout: Int) =
            views(layout).apply {
                setImageViewBitmap(R.id.notify_number_in, inPicture)
                setContentDescription(R.id.notify_number_in, context.getString(R.string.money_today_in, taka(inMinor)))
                setImageViewBitmap(R.id.notify_number, outPicture)
                setContentDescription(R.id.notify_number, context.getString(R.string.money_today_out, taka(outMinor)))
            }
        val small = fill(R.layout.notify_money_today)
        small.setTextViewText(R.id.notify_name, label)
        small.setTextViewText(R.id.notify_detail, newest)
        small.fit(R.id.notify_name, 14f)
        small.fit(R.id.notify_detail, 12f)
        val big = fill(R.layout.notify_money_today_big)
        big.setTextViewText(R.id.notify_detail, label)
        big.setTextViewText(R.id.notify_fields, newest)
        big.setTextViewText(R.id.notify_text, text)
        return NotificationViews(small, big)
    }

    fun bubbles(
        name: String,
        avatar: Bitmap,
        texts: List<String>,
    ): NotificationViews {
        val small = views(R.layout.notify_bubble)
        small.setImageViewBitmap(R.id.notify_avatar, avatar)
        small.setTextViewText(R.id.notify_name, name)
        small.setTextViewText(R.id.notify_text, oneLine(texts.last()))
        small.fit(R.id.notify_name, 12f)
        small.fit(R.id.notify_text, 15f)
        val big = views(R.layout.notify_bubbles)
        big.setImageViewBitmap(R.id.notify_avatar, avatar)
        big.setTextViewText(R.id.notify_name, name)
        val shown = texts.takeLast(SHOWN)
        shown.forEachIndexed { i, text ->
            val bubble = views(if (i == shown.lastIndex) R.layout.notify_bubble_last else R.layout.notify_bubble_line)
            bubble.setTextViewText(R.id.notify_text, text)
            big.addView(R.id.notify_list, bubble)
        }
        return NotificationViews(small, big)
    }

    private fun ticket(
        name: String,
        code: String,
        text: String,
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

    private fun oneLine(text: String) = text.replace('\n', ' ')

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
        /** How many unread texts an opened notification has room for. */
        const val SHOWN = 3
        const val NUMBER_DP = 40f
    }
}

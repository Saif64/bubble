package io.github.saif64.bubble.screen

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.text.BoringLayout
import android.text.Layout
import android.text.Spannable
import android.text.SpannableString
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import android.text.TextUtils
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import android.text.style.LineHeightSpan
import android.text.style.MetricAffectingSpan
import android.text.style.UnderlineSpan
import android.util.SparseArray
import androidx.core.util.size
import io.github.saif64.bubble.R
import kotlin.math.ceil

/** Bubble's typefaces: Inter for everything, Bricolage Grotesque for headings and amounts, and the phone's own fixed one. */
internal class Typefaces(
    context: Context,
) {
    private val inter by lazy {
        listOf(R.font.inter_regular, R.font.inter_medium, R.font.inter_semibold, R.font.inter_bold, R.font.inter_extrabold)
            .map(context.resources::getFont)
    }
    private val display by lazy {
        listOf(R.font.bricolage_semibold, R.font.bricolage_bold, R.font.bricolage_extrabold).map(context.resources::getFont)
    }

    /** [family] counts as `Family` in `rust/src/ui/text.rs`. */
    fun of(
        family: Int,
        weight: Int,
    ): Typeface =
        when (family) {
            DISPLAY -> display[((weight - 600) / 100).coerceIn(0, 2)]
            MONO -> Typeface.create(Typeface.MONOSPACE, weight, false)
            else -> inter[((weight - 400) / 100).coerceIn(0, 4)]
        }

    private companion object {
        const val DISPLAY = 1
        const val MONO = 2
    }
}

/** Words laid out by Android, so Bangla, emoji and every other script look as they do in any app. */
internal class TextLayouts(
    private val faces: Typefaces,
) {
    private class Laid(
        val layout: Layout,
        /** Where to cut it off, when the words go on without a "…". */
        val clip: Int,
    )

    private val laid = SparseArray<Laid>()
    private val paints = HashMap<List<Any>, TextPaint>()
    private val boring = BoringLayout.Metrics()

    /** See `ScreenHost.lay`. */
    fun lay(
        id: Int,
        text: String,
        spans: IntArray?,
        n: IntArray,
    ) {
        val size = Float.fromBits(n[0])
        val line = Float.fromBits(n[1])
        val spacing = Float.fromBits(n[2])
        val most = Float.fromBits(n[3])
        val (weight, family, align, lines, cut) = n.slice(4..8)
        val paint = paint(faces.of(family, weight), size, spacing, tabular = n[9] != 0)
        val words = if (spans == null && line == 0f) text else styled(text, spans, line, family)

        val plain = BoringLayout.isBoring(words, paint, TextDirectionHeuristics.FIRSTSTRONG_LTR, true, boring)
        // Half a pixel more with letter spacing, whose end is lost in rounding.
        val whole = (plain?.width?.toFloat() ?: Layout.getDesiredWidth(words, paint)) + if (spacing != 0f) 0.5f else 0f
        val wide = if (most >= 0) minOf(ceil(whole), most).toInt() else ceil(whole).toInt()
        val ellipsis = ELLIPSES[cut].takeIf { lines > 0 }
        val side = SIDES[align]

        val fits = plain != null && plain.width <= wide
        val layout =
            if (plain != null && (fits || (lines == 1 && ellipsis == TextUtils.TruncateAt.END))) {
                BoringLayout.make(words, paint, wide, side, plain, false, ellipsis, wide, true)
            } else {
                StaticLayout.Builder
                    .obtain(words, 0, words.length, paint, wide)
                    .setAlignment(side)
                    .setTextDirection(TextDirectionHeuristics.FIRSTSTRONG_LTR)
                    .setIncludePad(false)
                    .setUseLineSpacingFromFallbacks(true)
                    .setMaxLines(if (lines > 0) lines else Int.MAX_VALUE)
                    .setEllipsize(ellipsis)
                    .setEllipsizedWidth(wide)
                    .build()
            }
        val shown = if (lines > 0) minOf(lines, layout.lineCount) else layout.lineCount
        val more = shown < layout.lineCount
        val high = layout.getLineBottom(shown - 1)
        laid.put(id, Laid(layout, if (more) high else 0))
        n[0] = wide.toFloat().toRawBits()
        n[1] = high.toFloat().toRawBits()
        n[2] = layout.getLineBaseline(0).toFloat().toRawBits()
        n[3] = shown
        n[4] = if (more || (0 until shown).any { layout.getEllipsisCount(it) > 0 }) 1 else 0
    }

    private fun paint(
        face: Typeface,
        size: Float,
        spacing: Float,
        tabular: Boolean,
    ) = paints.getOrPut(listOf(face, size, spacing, tabular)) {
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = face
            textSize = size
            letterSpacing = spacing / size
            if (tabular) fontFeatureSettings = "tnum"
        }
    }

    private fun styled(
        text: String,
        spans: IntArray?,
        line: Float,
        family: Int,
    ): Spannable {
        val words = SpannableString(text)

        fun put(
            what: Any,
            from: Int,
            to: Int,
        ) = words.setSpan(what, from, to, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)

        if (line > 0) put(LineHeight(ceil(line).toInt()), 0, text.length)
        spans?.toList()?.chunked(5)?.forEach { (from, to, color, back, weight) ->
            if (color ushr 24 != 0) put(ForegroundColorSpan(color), from, to)
            if (back ushr 24 != 0) put(BackgroundColorSpan(back), from, to)
            if (weight > 1) put(FaceSpan(faces.of(family, weight / 2)), from, to)
            if (weight and 1 != 0) put(UnderlineSpan(), from, to)
        }
        return words
    }

    fun draw(
        canvas: Canvas,
        id: Int,
        x: Float,
        y: Float,
        color: Int,
    ) {
        val text = laid[id] ?: return
        canvas.save()
        canvas.translate(x, y)
        if (text.clip > 0) canvas.clipRect(0, 0, text.layout.width, text.clip)
        text.layout.paint.color = color
        text.layout.draw(canvas)
        canvas.restore()
    }

    fun letterAt(
        id: Int,
        x: Float,
        y: Float,
    ): Int {
        val layout = laid[id]?.layout ?: return -1
        if (y < 0 || y >= layout.height) return -1
        val line = layout.getLineForVertical(y.toInt())
        if (x < layout.getLineLeft(line) || x > layout.getLineRight(line)) return -1
        val at = layout.getOffsetForHorizontal(line, x)
        // The nearest gap between letters; the letter itself is before it when the finger is left of the gap.
        val before = layout.getPrimaryHorizontal(at) > x && at > layout.getLineStart(line)
        return if (before) at - 1 else at.coerceAtMost(layout.text.length - 1)
    }

    fun forget(id: Int) = laid.remove(id)

    val count get() = laid.size

    /** Gives a line its height with the letters in the middle of it, as the mockups do. */
    private class LineHeight(
        private val high: Int,
    ) : LineHeightSpan {
        override fun chooseHeight(
            text: CharSequence,
            start: Int,
            end: Int,
            spanStart: Int,
            lineTop: Int,
            metrics: Paint.FontMetricsInt,
        ) {
            val own = metrics.descent - metrics.ascent
            if (own <= 0) return
            metrics.descent += ceil((high - own) / 2f).toInt()
            metrics.ascent = metrics.descent - high
        }
    }

    private class FaceSpan(
        private val face: Typeface,
    ) : MetricAffectingSpan() {
        override fun updateMeasureState(paint: TextPaint) {
            paint.typeface = face
        }

        override fun updateDrawState(paint: TextPaint) {
            paint.typeface = face
        }
    }

    private companion object {
        /** As `Cut` and `Align` in `rust/src/ui/text.rs`. */
        val ELLIPSES = listOf(TextUtils.TruncateAt.END, TextUtils.TruncateAt.MIDDLE, TextUtils.TruncateAt.START, null)
        val SIDES = listOf(Layout.Alignment.ALIGN_NORMAL, Layout.Alignment.ALIGN_CENTER, Layout.Alignment.ALIGN_OPPOSITE)
    }
}

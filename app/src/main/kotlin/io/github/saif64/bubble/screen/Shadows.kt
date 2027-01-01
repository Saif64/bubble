package io.github.saif64.bubble.screen

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import androidx.core.graphics.createBitmap
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * Soft shadows under round boxes. A graphics card draws one in five steps, each with a program of its own, and the first
 * frame waited for them; these are drawn once without it, as small pictures, and only placed by it. A box that is larger
 * than its soft edges needs just those: what lies between them is stretched.
 */
internal class Shadows {
    private data class Kind(
        val w: Int,
        val h: Int,
        val radius: Float,
        val blur: Float,
    )

    private val drawn =
        object : LinkedHashMap<Kind, Bitmap>(16, 0.75f, true) {
            override fun removeEldestEntry(eldest: Map.Entry<Kind, Bitmap>) = size > MOST
        }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val from = Rect()
    private val to = Rect()

    fun draw(
        canvas: Canvas,
        box: RectF,
        radius: Float,
        blur: Float,
        color: Int,
    ) {
        // Android's own measure of a blur: past three sigmas there is nothing to see.
        val sigma = blur * SIGMA + 0.5f
        val soft = ceil(3 * sigma).toInt()
        // So soft that fewer, larger dots show the same.
        val dot = (sigma / FINE).toInt().coerceAtLeast(1)
        // From the picture's side to where the box is the same all along, in dots.
        val side = ceil((2 * soft + radius) / dot).toInt()
        val (across, w) = span(box.width().roundToInt(), side, soft, dot)
        val (down, h) = span(box.height().roundToInt(), side, soft, dot)
        val picture = drawn.getOrPut(Kind(w, h, radius, blur)) { picture(w, h, soft, dot, radius, blur) }
        paint.color = color
        val (left, top) = box.left.roundToInt() - soft to box.top.roundToInt() - soft
        for (row in down) {
            from.top = row[0]
            from.bottom = row[1]
            to.top = top + row[2]
            to.bottom = top + row[3]
            for (column in across) {
                from.left = column[0]
                from.right = column[1]
                to.left = left + column[2]
                to.right = left + column[3]
                canvas.drawBitmap(picture, from, to, paint)
            }
        }
    }

    /** The pieces of one direction, each from where to where in the picture and on the screen, and the box's own length in it. */
    private fun span(
        length: Int,
        side: Int,
        soft: Int,
        dot: Int,
    ): Pair<List<IntArray>, Int> {
        val whole = length + 2 * soft
        if (whole <= (2 * side + 1) * dot) {
            val dots = ceil(whole / dot.toFloat()).toInt()
            return listOf(intArrayOf(0, dots, 0, dots * dot)) to length
        }
        val end = whole - side * dot
        val pieces =
            listOf(
                intArrayOf(0, side, 0, side * dot),
                intArrayOf(side, side + 1, side * dot, end),
                intArrayOf(side + 1, 2 * side + 1, end, whole),
            )
        return pieces to (2 * side + 1) * dot - 2 * soft
    }

    private fun picture(
        w: Int,
        h: Int,
        soft: Int,
        dot: Int,
        radius: Float,
        blur: Float,
    ): Bitmap {
        fun dots(length: Int) = ceil((length + 2 * soft) / dot.toFloat()).toInt()
        val picture = createBitmap(dots(w), dots(h), Bitmap.Config.ALPHA_8)
        val brush = Paint(Paint.ANTI_ALIAS_FLAG)
        brush.color = Color.BLACK
        brush.maskFilter = BlurMaskFilter(blur, BlurMaskFilter.Blur.NORMAL)
        val canvas = Canvas(picture)
        canvas.scale(1f / dot, 1f / dot)
        canvas.drawRoundRect(soft.toFloat(), soft.toFloat(), (soft + w).toFloat(), (soft + h).toFloat(), radius, radius, brush)
        return picture
    }

    private companion object {
        /** As many as a screen and the sheets over it have. */
        const val MOST = 32
        const val SIGMA = 0.57735f
        const val FINE = 4
    }
}

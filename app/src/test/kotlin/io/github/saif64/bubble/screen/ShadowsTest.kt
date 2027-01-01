package io.github.saif64.bubble.screen

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/** The small pictures shadows are made of must look like the shadow Android would draw. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ShadowsTest {
    private val shadows = Shadows()

    private fun canvas(draw: (Canvas) -> Unit) =
        Bitmap.createBitmap(WIDE, HIGH, Bitmap.Config.ARGB_8888).also {
            val canvas = Canvas(it)
            canvas.drawColor(Color.WHITE)
            draw(canvas)
        }

    /** The largest difference between the two in any dot, of 255. */
    private fun apart(
        box: RectF,
        radius: Float,
        blur: Float,
    ): Int {
        val ours = canvas { shadows.draw(it, box, radius, blur, Color.BLACK) }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { maskFilter = BlurMaskFilter(blur, BlurMaskFilter.Blur.NORMAL) }
        val androids = canvas { it.drawRoundRect(box, radius, radius, paint) }
        return (0 until WIDE step 3).maxOf { x ->
            (0 until HIGH step 3).maxOf { y -> abs(Color.red(ours.getPixel(x, y)) - Color.red(androids.getPixel(x, y))) }
        }
    }

    @Test
    fun aWideCard_aPill_aCircleAndASmallBox_lookAsAndroidDrawsThem() {
        val card = RectF(150f, 150f, 950f, 650f)
        val pill = RectF(150f, 200f, 950f, 330f)
        val circle = RectF(200f, 200f, 326f, 326f)
        val small = RectF(200f, 200f, 260f, 240f)
        for (blur in listOf(6f, 24f, 60f)) {
            for ((box, radius) in listOf(card to 66f, pill to 65f, circle to 63f, small to 8f)) {
                val apart = apart(box, radius, blur)
                assertTrue("$box round $radius with a blur of $blur is $apart off", apart <= 4)
            }
        }
    }

    private companion object {
        const val WIDE = 1_100
        const val HIGH = 800
    }
}

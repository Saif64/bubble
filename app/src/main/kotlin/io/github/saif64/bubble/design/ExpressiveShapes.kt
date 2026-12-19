package io.github.saif64.bubble.design

import androidx.compose.foundation.shape.GenericShape
import androidx.compose.ui.graphics.Shape
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * The scalloped M3 Expressive shapes the v2.4 boards give faces (cookie, clover, sunny, burst): a circle whose radius
 * waves [lobes] times by [depth]. Built once per size, as a path of [POINTS] points, so drawing one costs no more
 * than a rounded corner.
 */
private const val POINTS = 96

private fun scallop(
    lobes: Int,
    depth: Float,
): Shape =
    GenericShape { size, _ ->
        val raw =
            List(POINTS) { i ->
                val a = 2 * PI * i / POINTS
                val r = 1 + depth * cos(lobes * a)
                (r * cos(a)).toFloat() to (r * sin(a)).toFloat()
            }
        val reach = raw.maxOf { (x, y) -> max(abs(x), abs(y)) }
        raw.forEachIndexed { i, (x, y) ->
            val px = size.width / 2 * (1 + x / reach)
            val py = size.height / 2 * (1 + y / reach)
            if (i == 0) moveTo(px, py) else lineTo(px, py)
        }
        close()
    }

object ExpressiveShapes {
    val Cookie: Shape = scallop(9, 0.07f)
    val Clover: Shape = scallop(4, 0.16f)
    val Sunny: Shape = scallop(8, 0.045f)
    val Burst: Shape = scallop(12, 0.05f)

    /** The same shape for the same chat, so a face keeps its outline between visits. */
    fun forKey(key: Long): Shape = listOf(Cookie, Clover, Sunny, Burst)[Math.floorMod(key, 4L).toInt()]
}

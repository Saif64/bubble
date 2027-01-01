package io.github.saif64.bubble.screen

import android.graphics.Bitmap
import android.graphics.BlendMode
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.Shader
import android.graphics.SweepGradient
import android.util.SparseArray
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withSave
import androidx.core.util.forEach
import kotlin.math.ceil

/**
 * Draws what Rust wrote down (`rust/src/ui/paint.rs`). Whatever moves as one is a [RenderNode]: recorded once, and from
 * then on only moved, so a frame of scrolling is a few numbers and Android's own render thread does the rest.
 */
internal class Drawing(
    private val texts: TextLayouts,
    private val pictures: Pictures,
    /** Draws a text field at the canvas's corner. */
    private val drawField: (Canvas, Int) -> Unit,
) {
    private class Layer {
        val node = RenderNode(null).apply { clipToBounds = false }
        var orders = IntArray(0)
        var size = 0

        /** x y w h, moved by x y, scaled by x y round a point, opacity, whether nothing inside overlaps, and blur. */
        val place = FloatArray(13)

        /** A text field was drawn in it. */
        var field = false
    }

    private val layers = SparseArray<Layer>()
    private val outlines = SparseArray<Path>()
    private val icons = HashMap<Long, Bitmap>()
    private var root = 0
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val iconPaint = Paint()
    private val box = RectF()
    private val whole = Rect()
    private val path = Path()
    private val corners = FloatArray(8)
    private val blurs = HashMap<Float, BlurMaskFilter>()

    /** The layer being drawn. */
    private var open: Layer? = null

    // Where the numbers being read are.
    private var from = IntArray(0)

    /** After [take], where in the frame its fields start. */
    var at = 0
        private set

    private fun int() = from[at++]

    private fun float() = Float.fromBits(from[at++])

    /** Takes in a frame's outlines and layers, from its third number on. True when anything looks different. */
    fun take(frame: IntArray): Boolean {
        from = frame
        at = 2
        repeat(int()) {
            val id = int()
            int()
            outlines.put(id, steps(Path()))
        }
        repeat(int()) { texts.forget(int()) }
        val gone = int()
        repeat(gone) { layers.remove(int()) }
        val drawn = int()
        repeat(drawn) {
            val layer = layer(int())
            val size = int()
            if (layer.orders.size < size) layer.orders = IntArray(size + size / 4)
            frame.copyInto(layer.orders, 0, at, at + size)
            layer.size = size
            at += size
            layer.node.discardDisplayList()
        }
        val moved = int()
        repeat(moved) {
            val layer = layer(int())
            repeat(layer.place.size) { layer.place[it] = float() }
            put(layer)
        }
        root = int()
        return drawn + moved + gone > 0
    }

    private fun layer(id: Int): Layer = layers[id] ?: Layer().also { layers.put(id, it) }

    private fun put(layer: Layer) {
        val p = layer.place
        layer.node.run {
            setPosition(0, 0, ceil(p[2]).toInt(), ceil(p[3]).toInt())
            translationX = p[0] + p[4]
            translationY = p[1] + p[5]
            scaleX = p[6]
            scaleY = p[7]
            pivotX = p[8]
            pivotY = p[9]
            alpha = p[10]
            setHasOverlappingRendering(p[11] == 0f)
            setRenderEffect(if (p[12] > 0) RenderEffect.createBlurEffect(p[12], p[12], Shader.TileMode.DECAL) else null)
        }
    }

    /** Draws it all. */
    fun draw(canvas: Canvas) {
        if (canvas.isHardwareAccelerated) {
            // Android throws the recordings away while the app is out of sight.
            layers.forEach { _, layer -> if (!layer.node.hasDisplayList()) record(layer) }
            layers[root]?.let { canvas.drawRenderNode(it.node) }
        } else {
            layers[root]?.let { orders(canvas, it) }
        }
    }

    /** The layers a field is in are recorded again, with the field as it looks now. */
    fun redrawFields() = layers.forEach { _, layer -> if (layer.field) layer.node.discardDisplayList() }

    private fun record(layer: Layer) {
        val canvas = layer.node.beginRecording()
        orders(canvas, layer)
        layer.node.endRecording()
    }

    /** The layer as it is drawn without a graphics card: for a screenshot, or a test. */
    private fun plain(
        canvas: Canvas,
        layer: Layer,
    ) {
        val p = layer.place
        canvas.withSave {
            translate(p[0] + p[4], p[1] + p[5])
            scale(p[6], p[7], p[8], p[9])
            if (p[10] < 1) saveLayerAlpha(null, (p[10] * 255).toInt())
            orders(this, layer)
            if (p[10] < 1) restore()
        }
    }

    /** Layer [id] on its own, as a picture. */
    fun copy(id: Int): Bitmap? {
        val layer = layers[id] ?: return null
        val (w, h) = ceil(layer.place[2]).toInt() to ceil(layer.place[3]).toInt()
        if (w <= 0 || h <= 0) return null
        return createBitmap(w, h).also { orders(Canvas(it), layer) }
    }

    private fun orders(
        canvas: Canvas,
        layer: Layer,
    ) {
        // Without a graphics card, layers are drawn inside one another.
        val outer = open
        val numbers = from
        val place = at
        open = layer
        from = layer.orders
        at = 0
        layer.field = false
        while (at < layer.size) order(canvas, int())
        open = outer
        from = numbers
        at = place
    }

    private fun order(
        canvas: Canvas,
        what: Int,
    ) {
        when (what) {
            ROUND -> {
                round()
                brush(int(), float())
                if (even()) canvas.drawRoundRect(box, corners[0], corners[0], paint) else canvas.drawPath(rounded(), paint)
            }

            OUTLINE -> {
                outline(canvas)
            }

            STEPS -> {
                brush(int(), float())
                canvas.drawPath(steps(path), paint)
            }

            TEXT -> {
                texts.draw(canvas, int(), float(), float(), int())
            }

            SHADOW -> {
                box()
                val radius = float()
                val blur = float()
                brush(int(), 0f)
                paint.maskFilter = blurs.getOrPut(blur) { BlurMaskFilter(blur, BlurMaskFilter.Blur.NORMAL) }
                canvas.drawRoundRect(box, radius, radius, paint)
                paint.maskFilter = null
            }

            LAYER -> {
                val layer = layers[int()] ?: return
                if (canvas.isHardwareAccelerated) canvas.drawRenderNode(layer.node) else plain(canvas, layer)
            }

            SAVE -> {
                canvas.save()
            }

            RESTORE -> {
                canvas.restore()
            }

            CLIP_RECT -> {
                box()
                canvas.clipRect(box)
            }

            CLIP_ROUND -> {
                round()
                canvas.clipPath(rounded())
            }

            CLIP_OUTLINE -> {
                canvas.clipPath(placed(int()))
            }

            CLIP_STEPS -> {
                canvas.clipPath(steps(path))
            }

            GRADIENT -> {
                gradient(canvas)
            }

            PICTURE -> {
                picture(canvas)
            }

            PICTURE_IN -> {
                val id = int()
                canvas.withSave {
                    clipPath(placed(int()))
                    repeat(2) { int() }
                    paint(this, id, crop = true)
                }
            }

            LINE -> {
                path.rewind()
                path.moveTo(float(), float())
                path.lineTo(float(), float())
                val width = float()
                brush(int(), width)
                paint.strokeCap = Paint.Cap.BUTT
                val dash = floatArrayOf(float(), float())
                if (dash[0] > 0) paint.pathEffect = DashPathEffect(dash, 0f)
                canvas.drawPath(path, paint)
            }

            FIELD -> {
                open?.field = true
                val id = int()
                canvas.withSave {
                    translate(float(), float())
                    drawField(this, id)
                }
            }

            SCALE -> {
                canvas.scale(float(), float(), float(), float())
            }

            MELT -> {
                box()
                canvas.saveLayer(box, null)
            }

            MELTED -> {
                box()
                val left = Color.argb(float(), 0f, 0f, 0f)
                paint.reset()
                paint.shader = LinearGradient(0f, box.top, 0f, box.bottom, left, Color.BLACK, Shader.TileMode.CLAMP)
                paint.blendMode = BlendMode.DST_IN
                canvas.drawRect(box, paint)
                paint.reset()
                canvas.restore()
            }

            else -> {
                error("No order $what")
            }
        }
    }

    private fun box() {
        val x = float()
        val y = float()
        box.set(x, y, x + float(), y + float())
    }

    /** A box and its four corners. */
    private fun round() {
        box()
        repeat(4) {
            val radius = float()
            corners[2 * it] = radius
            corners[2 * it + 1] = radius
        }
    }

    private fun even() = corners[0] == corners[2] && corners[0] == corners[4] && corners[0] == corners[6]

    private fun rounded(): Path {
        path.rewind()
        path.addRoundRect(box, corners, Path.Direction.CW)
        return path
    }

    private fun brush(
        color: Int,
        width: Float,
    ) {
        paint.reset()
        paint.flags = Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG
        paint.color = color
        if (width > 0) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = width
            paint.strokeCap = Paint.Cap.ROUND
            paint.strokeJoin = Paint.Join.ROUND
        }
    }

    private fun steps(into: Path): Path {
        into.rewind()
        repeat(int()) {
            when (int()) {
                0 -> into.moveTo(float(), float())
                1 -> into.lineTo(float(), float())
                2 -> into.cubicTo(float(), float(), float(), float(), float(), float())
                else -> into.close()
            }
        }
        return into
    }

    /** Outline [id] filling the box that follows. */
    private fun placed(id: Int): Path {
        box()
        val matrix = Matrix().apply { setScale(box.width(), box.height()) }
        matrix.postTranslate(box.left, box.top)
        path.rewind()
        outlines[id]?.transform(matrix, path)
        return path
    }

    private fun outline(canvas: Canvas) {
        val id = int()
        val x = float()
        val y = float()
        val w = float()
        val h = float()
        val color = int()
        val width = float()
        if (width > 0) {
            // An icon is drawn once at its size and kept as a stencil: lines are slow to draw, a stencil is not.
            iconPaint.color = color
            canvas.drawBitmap(icon(id, w, width), x, y, iconPaint)
        } else {
            brush(color, 0f)
            canvas.withSave {
                translate(x, y)
                scale(w, h)
                outlines[id]?.let { drawPath(it, paint) }
            }
        }
    }

    private fun icon(
        id: Int,
        scale: Float,
        width: Float,
    ): Bitmap =
        icons.getOrPut(id.toLong() shl 32 or scale.toRawBits().toLong()) {
            val size = ceil(scale * ICON).toInt().coerceAtLeast(1)
            createBitmap(size, size, Bitmap.Config.ALPHA_8).also { stencil ->
                brush(Color.BLACK, width)
                val canvas = Canvas(stencil)
                canvas.scale(scale, scale)
                outlines[id]?.let { canvas.drawPath(it, paint) }
            }
        }

    private fun gradient(canvas: Canvas) {
        val kind = int()
        val a = float()
        val b = float()
        val c = float()
        val d = float()
        box()
        val radius = float()
        val count = int()
        val places = FloatArray(count)
        val colors = IntArray(count)
        repeat(count) {
            places[it] = float()
            colors[it] = int()
        }
        paint.reset()
        paint.flags = Paint.ANTI_ALIAS_FLAG
        paint.shader =
            when (kind) {
                0 -> LinearGradient(a, b, c, d, colors, places, Shader.TileMode.CLAMP)
                1 -> RadialGradient(a, b, c.coerceAtLeast(1f), colors, places, Shader.TileMode.CLAMP)
                else -> SweepGradient(a, b, colors, places)
            }
        if (radius > 0) canvas.drawRoundRect(box, radius, radius, paint) else canvas.drawRect(box, paint)
        paint.reset()
    }

    private fun picture(canvas: Canvas) {
        val id = int()
        box()
        // Its own size: known here from the picture itself.
        repeat(2) { int() }
        repeat(4) {
            val radius = float()
            corners[2 * it] = radius
            corners[2 * it + 1] = radius
        }
        val crop = int() != 0
        canvas.withSave {
            if (corners.any { it > 0 }) clipPath(rounded())
            paint(this, id, crop)
        }
    }

    /** Picture [id] in [box]: all of it, or as much as fills the box. */
    private fun paint(
        canvas: Canvas,
        id: Int,
        crop: Boolean,
    ) {
        var bitmap = pictures[id] ?: return
        if (!canvas.isHardwareAccelerated && bitmap.config == Bitmap.Config.HARDWARE) {
            bitmap = bitmap.copy(Bitmap.Config.ARGB_8888, false) ?: return
        }
        whole.set(0, 0, bitmap.width, bitmap.height)
        val across = box.width() / bitmap.width
        val down = box.height() / bitmap.height
        val scale = if (crop) maxOf(across, down) else minOf(across, down)
        val w = bitmap.width * scale / 2
        val h = bitmap.height * scale / 2
        val (x, y) = box.centerX() to box.centerY()
        box.set(x - w, y - h, x + w, y + h)
        brush(Color.BLACK, 0f)
        canvas.drawBitmap(bitmap, whole, box, paint)
    }

    private companion object {
        /** An icon's own box. */
        const val ICON = 24

        // The orders, as `Op` in `rust/src/ui/paint.rs`.
        const val ROUND = 0
        const val OUTLINE = 1
        const val STEPS = 2
        const val TEXT = 3
        const val SHADOW = 4
        const val LAYER = 5
        const val SAVE = 6
        const val RESTORE = 7
        const val CLIP_RECT = 8
        const val CLIP_ROUND = 9
        const val CLIP_OUTLINE = 10
        const val CLIP_STEPS = 11
        const val GRADIENT = 12
        const val PICTURE = 13
        const val PICTURE_IN = 14
        const val LINE = 15
        const val FIELD = 16
        const val SCALE = 17
        const val MELT = 18
        const val MELTED = 19
    }
}

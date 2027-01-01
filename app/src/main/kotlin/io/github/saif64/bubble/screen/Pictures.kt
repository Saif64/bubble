package io.github.saif64.bubble.screen

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.util.SparseArray
import androidx.core.net.toUri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

/** Photos on the screens, read off the main thread. Rust says which to keep (`Ui::picture`), so they never pile up. */
internal class Pictures(
    private val resolver: ContentResolver,
    /** Told once a picture is there, or that it can't be had. */
    private val ready: (Int, Bitmap?) -> Unit,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val bitmaps = SparseArray<Bitmap>()

    fun load(
        id: Int,
        from: String,
        px: Int,
    ) {
        scope.launch {
            val bitmap = withContext(Dispatchers.IO) { decode(from, px) }
            if (bitmap != null) bitmaps.put(id, bitmap)
            ready(id, bitmap)
        }
    }

    /** Shrunk while it is read: a full-size photo costs memory for nothing. */
    private fun decode(
        from: String,
        px: Int,
    ): Bitmap? =
        try {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, from.toUri())) { decoder, info, _ ->
                // A face fills a circle, so its short side counts; any other photo is as wide as its bubble.
                val side = if (px <= FACE_PX) minOf(info.size.width, info.size.height) else info.size.width
                decoder.setTargetSampleSize((side / px).coerceAtLeast(1))
            }
        } catch (e: IOException) {
            null
        } catch (e: SecurityException) {
            null
        }

    operator fun get(id: Int): Bitmap? = bitmaps[id]

    fun drop(id: Int) = bitmaps.remove(id)

    fun close() = scope.cancel()

    private companion object {
        const val FACE_PX = 384
    }
}

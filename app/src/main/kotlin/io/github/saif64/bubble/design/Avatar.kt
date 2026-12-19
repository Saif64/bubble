package io.github.saif64.bubble.design

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val AvatarColors =
    listOf(0xFF3A7BD5, 0xFFC9762A, 0xFF17A398, 0xFF5E5CE6, 0xFFE08A00, 0xFF0A84FF, 0xFF7A5CFF, 0xFF30A46C).map { Color(it) }

/** Stable colour per person, so the same contact always gets the same avatar colour. */
fun avatarColor(key: String): Color {
    if (initialOf(key) == "#") return Color(0xFF48484A)
    return AvatarColors[Math.floorMod(key.hashCode(), AvatarColors.size)]
}

/** Decoded contact photos by URI, up to 8 MB, so a picture flying to the next screen is already there when it lands. */
private object Photos : LruCache<String, ImageBitmap>(8 * 1024 * 1024) {
    override fun sizeOf(
        key: String,
        value: ImageBitmap,
    ) = value.width * value.height * 4
}

/** Pictures are decoded at most this wide: the largest avatar is 112pt, and a full-size photo costs memory and GPU. */
private const val PHOTO_PX = 384

/** Decodes [uri] already shrunk by a power of two to about [PHOTO_PX], so a list of faces stays light (v2.5.1). */
private fun decodeSmall(
    resolver: android.content.ContentResolver,
    uri: String,
): ImageBitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri.toUri())?.use { BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (bounds.outWidth / (sample * 2) >= PHOTO_PX && bounds.outHeight / (sample * 2) >= PHOTO_PX) sample *= 2
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    return resolver.openInputStream(uri.toUri())?.use { BitmapFactory.decodeStream(it, null, options)?.asImageBitmap() }
}

/** Contact photo when there is one, otherwise a coloured circle with the first letter. */
@Composable
fun Avatar(
    title: String,
    photoUri: String?,
    size: Dp,
    modifier: Modifier = Modifier,
    initialSize: TextUnit = (size.value * 0.45f).sp,
    shape: Shape = CircleShape,
) {
    val context = LocalContext.current
    val photo by produceState(photoUri?.let(Photos::get), photoUri) {
        value =
            photoUri?.let { uri ->
                Photos.get(uri) ?: withContext(Dispatchers.IO) {
                    runCatching { decodeSmall(context.contentResolver, uri) }.getOrNull()
                }?.also { Photos.put(uri, it) }
            }
    }
    Box(modifier.size(size).clip(shape).background(avatarColor(title)), contentAlignment = Alignment.Center) {
        val image = photo
        if (image != null) {
            Image(image, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(size))
        } else {
            Text(initialOf(title), color = Color.White, fontWeight = FontWeight.Bold, fontSize = initialSize)
        }
    }
}

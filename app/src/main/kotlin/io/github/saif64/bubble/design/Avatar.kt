package io.github.saif64.bubble.design

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The pastels of the 16 Dec 2026 boards: pink, peach, lavender, mint, sky and butter. */
private val AvatarColors = listOf(0xFFFFC2DC, 0xFFFFD9A8, 0xFFDCCBF5, 0xFFC4F0DC, 0xFFBFDCF0, 0xFFF5E6A8).map { Color(it) }

/** Each pastel's deep partner, for an avatar drawn on its own pastel (a chat's header, the top unread card). */
private val DeepColors = listOf(0xFFC2146A, 0xFFB4530A, 0xFF6D3FC9, 0xFF0B7A5C, 0xFF1D6FA5, 0xFF8A6D00).map { Color(it) }

/** A number with no name: the boards' warm grey. */
private val NoName = Color(0xFFE3DDD3)

/** Text on a pastel: the boards' ink. */
val OnPastel = Color(0xFF16141A)

private fun colorIndex(key: String) = Math.floorMod(key.hashCode(), AvatarColors.size)

/** Stable colour per person, so the same contact always gets the same avatar colour. */
fun avatarColor(key: String): Color {
    if (initialOf(key) == "#") return NoName
    return AvatarColors[colorIndex(key)]
}

/** The person's deep colour, white text on it. */
fun avatarDeep(key: String): Color {
    if (initialOf(key) == "#") return Color(0xFF6B6560)
    return DeepColors[colorIndex(key)]
}

/** Their bubble in a chat on the light theme: their pastel, lightened (pink #FFC2DC becomes about #FFD6E7). */
fun avatarTint(key: String): Color = lerp(avatarColor(key), Color.White, 0.35f)

/** Small text on the person's pastel, such as the time on their card: their deep colour, darkened toward ink. */
fun avatarSoftInk(key: String): Color = lerp(lerp(avatarColor(key), avatarDeep(key), 0.5f), OnPastel, 0.65f)

/** The boards' speech-bubble avatar: round but for a tight bottom corner, 6 of 46. */
val AvatarShape = RoundedCornerShape(topStartPercent = 50, topEndPercent = 50, bottomEndPercent = 50, bottomStartPercent = 13)

/** Decoded contact photos by URI, up to 8 MB, so a picture flying to the next screen is already there when it lands. */
private object Photos : LruCache<String, ImageBitmap>(8 * 1024 * 1024) {
    override fun sizeOf(
        key: String,
        value: ImageBitmap,
    ) = value.width * value.height * 4
}

/** Contact photo when there is one, otherwise a coloured circle with the first letter. */
@Composable
fun Avatar(
    title: String,
    photoUri: String?,
    size: Dp,
    modifier: Modifier = Modifier,
    initialSize: TextUnit = (size.value * 0.38f).sp,
    /** On the person's own pastel: their deep colour, white letter. */
    deep: Boolean = false,
    shape: Shape = AvatarShape,
) {
    val context = LocalContext.current
    val photo by produceState(photoUri?.let(Photos::get), photoUri) {
        value =
            photoUri?.let { uri ->
                Photos.get(uri) ?: withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri.toUri())?.use { BitmapFactory.decodeStream(it)?.asImageBitmap() }
                    }.getOrNull()
                }?.also { Photos.put(uri, it) }
            }
    }
    val fill = if (deep) avatarDeep(title) else avatarColor(title)
    Box(modifier.size(size).clip(shape).background(fill), contentAlignment = Alignment.Center) {
        val image = photo
        if (image != null) {
            Image(image, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(size))
        } else {
            Text(initialOf(title), color = if (deep) Color.White else OnPastel, fontWeight = FontWeight.Bold, fontSize = initialSize)
        }
    }
}

package io.github.saif64.bubble.design

import android.content.Context
import android.graphics.ImageDecoder
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import io.github.saif64.bubble.data.WALLPAPER_PHOTO
import java.io.File
import java.io.IOException

/** What's behind a chat: 0 nothing, 1–4 a gradient preset, [WALLPAPER_PHOTO] [photo]; [dim] darkens it. */
data class ChatWallpaper(
    val choice: Int = 0,
    val dim: Float = 0f,
    val photo: ImageBitmap? = null,
)

/** Screen 25's four dark gradients. */
val WallpaperGradients =
    listOf(
        Color(0xFF0F2A1C) to Color(0xFF04140C),
        Color(0xFF1A2A3A) to Color(0xFF05080C),
        Color(0xFF2A1F33) to Color(0xFF0A050D),
        Color(0xFF33241A) to Color(0xFF0D0805),
    )

fun wallpaperBrush(choice: Int): Brush? =
    WallpaperGradients.getOrNull(choice - 1)?.let { (from, to) ->
        Brush.linearGradient(listOf(from, to), start = Offset.Zero, end = Offset.Infinite)
    }

@Composable
fun Wallpaper(
    wallpaper: ChatWallpaper,
    modifier: Modifier = Modifier,
) {
    val brush = wallpaperBrush(wallpaper.choice)
    Box(modifier) {
        if (brush != null) Box(Modifier.fillMaxSize().background(brush))
        if (wallpaper.choice == WALLPAPER_PHOTO && wallpaper.photo != null) {
            Image(wallpaper.photo, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
        if (wallpaper.choice != 0) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = wallpaper.dim)))
    }
}

/** The app's own copy of the picked photo, so it stays after the picker's access ends. */
fun wallpaperFile(context: Context) = File(context.filesDir, "wallpaper")

/** Reads the wallpaper photo at about screen size, or null if there is none. Call off the main thread. */
fun loadWallpaperPhoto(context: Context): ImageBitmap? {
    val file = wallpaperFile(context).takeIf { it.exists() } ?: return null
    return try {
        ImageDecoder
            .decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
                decoder.setTargetSampleSize((info.size.width / PHOTO_WIDTH).coerceAtLeast(1))
            }.asImageBitmap()
    } catch (e: IOException) {
        null
    }
}

private const val PHOTO_WIDTH = 1080

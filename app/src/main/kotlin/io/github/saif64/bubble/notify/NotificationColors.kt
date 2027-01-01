package io.github.saif64.bubble.notify

import android.content.res.Configuration
import android.content.res.Resources
import androidx.annotation.ColorInt
import io.github.saif64.bubble.data.AppSettings
import io.github.saif64.bubble.data.ThemeMode
import io.github.saif64.bubble.design.initialOf

private val faces = listOf(0xFF3A7BD5, 0xFFC9762A, 0xFF17A398, 0xFF5E5CE6, 0xFFE08A00, 0xFF0A84FF, 0xFF7A5CFF, 0xFF30A46C).map(Long::toInt)

/** A person's colour, the same in a notification as on every screen (`face_color` in `rust/src/app/look.rs`). */
@ColorInt
internal fun avatarColor(name: String): Int =
    if (initialOf(name) ==
        "#"
    ) {
        0xFF48484A.toInt()
    } else {
        faces[Math.floorMod(name.hashCode(), faces.size)]
    }

/** Bubble's accent in the theme the user picked, as the screens have it (`rust/src/app/look.rs`). */
@ColorInt
internal fun accentOf(
    settings: AppSettings,
    resources: Resources,
): Int {
    settings.accent?.let { return it }
    val night = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
    return when (settings.theme) {
        ThemeMode.Light -> LIGHT
        ThemeMode.Dark -> DARK
        ThemeMode.Black -> BLACK
        ThemeMode.Auto -> if (night) DARK else LIGHT
    }
}

private const val LIGHT = 0xFF1D3CFF.toInt()
private const val DARK = 0xFF7F9CFF.toInt()
private const val BLACK = 0xFF8FA3FF.toInt()

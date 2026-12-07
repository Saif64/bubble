package io.github.saif64.bubble.design

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import io.github.saif64.bubble.data.AppSettings
import io.github.saif64.bubble.data.ThemeMode

/** The colours that change with the theme and the user's choices. [BubbleColors] reads them from [LocalPalette]. */
data class Palette(
    val background: Color,
    val surface: Color,
    val surface2: Color,
    val surface3: Color,
    val sheet: Color,
    val muted: Color,
    val chipFill: Color,
    val border: Color,
    val separator: Color,
    val textPrimary: Color,
    val textBright: Color,
    val textSoft: Color,
    val iconSoft: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val incomingBubble: Color,
    val toggleOff: Color,
    val accent: Color = BubbleColors.Green,
    val onAccent: Color = Color(0xFF00210C),
    val light: Boolean = false,
    val highContrast: Boolean = false,
)

/** The approved design (spec §6). */
val BlackPalette =
    Palette(
        background = Color(0xFF000000),
        surface = Color(0xFF1C1C1E),
        surface2 = Color(0xFF2C2C2E),
        surface3 = Color(0xFF3A3A3C),
        sheet = Color(0xFF0C0C0D),
        muted = Color(0xFF48484A),
        chipFill = Color(0xFF173D24),
        border = Color(0x1AFFFFFF),
        separator = Color(0xFF2C2C2E),
        textPrimary = Color(0xFFFFFFFF),
        textBright = Color(0xFFE5E5EA),
        textSoft = Color(0xFFC7C7CC),
        iconSoft = Color(0xFFAEAEB2),
        textSecondary = Color(0xFF8E8E93),
        textTertiary = Color(0xFF636366),
        incomingBubble = Color(0xFF262628),
        toggleOff = Color(0xFF39393D),
    )

private val DarkPalette =
    BlackPalette.copy(
        background = Color(0xFF141416),
        surface = Color(0xFF232326),
        surface2 = Color(0xFF303033),
        surface3 = Color(0xFF3E3E41),
        sheet = Color(0xFF1B1B1D),
        separator = Color(0xFF303033),
        incomingBubble = Color(0xFF2E2E31),
    )

private val LightPalette =
    Palette(
        background = Color(0xFFFFFFFF),
        surface = Color(0xFFF2F2F7),
        surface2 = Color(0xFFE9E9EE),
        surface3 = Color(0xFFD9D9DE),
        sheet = Color(0xFFF9F9FB),
        muted = Color(0xFFC4C4C9),
        chipFill = Color(0xFFD7F5DF),
        border = Color(0x14000000),
        separator = Color(0xFFE0E0E5),
        textPrimary = Color(0xFF000000),
        textBright = Color(0xFF1C1C1E),
        textSoft = Color(0xFF3A3A3C),
        iconSoft = Color(0xFF55555A),
        textSecondary = Color(0xFF6C6C70),
        textTertiary = Color(0xFF8E8E93),
        incomingBubble = Color(0xFFE9E9EB),
        toggleOff = Color(0xFFD1D1D6),
        light = true,
    )

/** The "Their bubbles" swatches, and their light-theme versions. The first is the theme's own. */
fun theirBubbles(light: Boolean) = if (light) TheirBubblesLight else TheirBubbles

private val TheirBubbles = listOf(Color(0xFF262628), Color(0xFF3A3A3C), Color(0xFF1C2A3A), Color(0xFF2A1F33))
private val TheirBubblesLight = listOf(Color(0xFFE9E9EB), Color(0xFFD6D6DB), Color(0xFFDBEAF9), Color(0xFFEEE0F6))

fun paletteOf(
    settings: AppSettings,
    systemDark: Boolean,
): Palette {
    val base =
        when (settings.theme) {
            ThemeMode.Light -> LightPalette
            ThemeMode.Dark -> DarkPalette
            ThemeMode.Black -> BlackPalette
            ThemeMode.Auto -> if (systemDark) BlackPalette else LightPalette
        }
    val accent = settings.accent?.let(::Color)
    val theirs = settings.theirBubble.takeIf { it in 1 until TheirBubbles.size }
    return base.copy(
        accent = accent ?: base.accent,
        onAccent =
            if (accent == null) {
                base.onAccent
            } else if (accent.luminance() > 0.3f) {
                Color.Black
            } else {
                Color.White
            },
        chipFill = if (accent == null) base.chipFill else lerp(base.background, accent, 0.25f),
        incomingBubble = theirs?.let { theirBubbles(base.light)[it] } ?: base.incomingBubble,
        highContrast = settings.highContrast,
    )
}

/** This colour, darkened just enough for white text to reach 4.5:1 (the High-contrast bubbles switch). */
fun Color.readableUnderWhite(): Color {
    var color = this
    while (1.05f / (color.luminance() + 0.05f) < 4.5f) color = lerp(color, Color.Black, 0.05f)
    return color
}

val LocalPalette = staticCompositionLocalOf { BlackPalette }

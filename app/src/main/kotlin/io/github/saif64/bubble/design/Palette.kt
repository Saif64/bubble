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
    val accent: Color = Color(0xFF8FA3FF),
    val onAccent: Color = Color(0xFF111113),
    /** Lime: codes and amounts (v2). */
    val highlight: Color = Color(0xFFD4F54A),
    val onHighlight: Color = Color(0xFF111113),
    /** Text for money that came in. */
    val moneyIn: Color = Color(0xFF4BE07A),
    /** The solid button: New, and the code ticket's Copy. */
    val ink: Color = Color(0xFFF3F3EE),
    val onInk: Color = Color(0xFF111113),
    val light: Boolean = false,
    val highContrast: Boolean = false,
)

/** v2's darkest theme (spec `2026-12-13-bubble-v2-design.md`); Dark lifts its surfaces. */
val BlackPalette =
    Palette(
        background = Color(0xFF000000),
        surface = Color(0xFF161618),
        surface2 = Color(0xFF232326),
        surface3 = Color(0xFF303036),
        sheet = Color(0xFF0C0C0D),
        muted = Color(0xFF48484A),
        chipFill = Color(0xFF1A2547),
        border = Color(0xFF26262A),
        separator = Color(0xFF26262A),
        textPrimary = Color(0xFFF3F3EE),
        textBright = Color(0xFFE5E5EA),
        textSoft = Color(0xFFC7C7CC),
        iconSoft = Color(0xFFAEAEB2),
        textSecondary = Color(0xFFA6A6AD),
        textTertiary = Color(0xFF8E8E95),
        incomingBubble = Color(0xFF1F1F22),
        toggleOff = Color(0xFF39393D),
    )

private val DarkPalette =
    BlackPalette.copy(
        background = Color(0xFF121214),
        surface = Color(0xFF1C1C1F),
        surface2 = Color(0xFF2A2A2E),
        surface3 = Color(0xFF38383D),
        sheet = Color(0xFF171719),
        border = Color(0xFF2C2C30),
        separator = Color(0xFF2C2C30),
        incomingBubble = Color(0xFF26262A),
    )

/** The warm light theme of the 16 Dec 2026 boards (spec `2026-12-16-bubble-v23-design.md`). */
private val LightPalette =
    Palette(
        background = Color(0xFFF6F3EE),
        surface = Color(0xFFFFFFFF),
        surface2 = Color(0xFFECE7DF),
        surface3 = Color(0xFFE3DDD3),
        sheet = Color(0xFFFFFFFF),
        muted = Color(0xFFD6D1C8),
        chipFill = Color(0xFFE4E2F7),
        border = Color(0xFFE3DDD3),
        separator = Color(0xFFECE7DF),
        textPrimary = Color(0xFF16141A),
        textBright = Color(0xFF16141A),
        textSoft = Color(0xFF3C3B38),
        iconSoft = Color(0xFF4A4540),
        textSecondary = Color(0xFF6B6560),
        textTertiary = Color(0xFF6B6560),
        incomingBubble = Color(0xFFFFFFFF),
        toggleOff = Color(0xFFD6D1C8),
        accent = Color(0xFF4338CA),
        onAccent = Color(0xFFFFFFFF),
        moneyIn = Color(0xFF0B7A5C),
        ink = Color(0xFF16141A),
        onInk = Color(0xFFFFFFFF),
        light = true,
    )

/** The theme's own accent, before the user's choice. */
fun themeAccent(light: Boolean): Color = if (light) LightPalette.accent else BlackPalette.accent

/** The "Their bubbles" swatches, and their light-theme versions. The first is the theme's own. */
fun theirBubbles(light: Boolean) = if (light) TheirBubblesLight else TheirBubbles

private val TheirBubbles = listOf(Color(0xFF1F1F22), Color(0xFF3A3A3C), Color(0xFF1C2A3A), Color(0xFF2A1F33))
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

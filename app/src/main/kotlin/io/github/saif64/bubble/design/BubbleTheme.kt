package io.github.saif64.bubble.design

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.saif64.bubble.R
import io.github.saif64.bubble.data.AppSettings

/** Colour tokens (spec §6, `design/screens.html`). Themed ones come from [LocalPalette]; the rest never change. */
object BubbleColors {
    val Green = Color(0xFF30D158)
    val Destructive = Color(0xFFFF453A)
    val Blue = Color(0xFF0A84FF)
    val Indigo = Color(0xFF5E5CE6)
    val Orange = Color(0xFFFF9F0A)
    val Pink = Color(0xFFFF375F)
    val Teal = Color(0xFF64D2FF)
    val Purple = Color(0xFFBF5AF2)
    val Magenta = Color(0xFFE2136E)

    val Background: Color
        @Composable @ReadOnlyComposable
        get() = LocalPalette.current.background

    val Surface: Color
        @Composable @ReadOnlyComposable
        get() = LocalPalette.current.surface

    val Surface2: Color
        @Composable @ReadOnlyComposable
        get() = LocalPalette.current.surface2

    val Surface3: Color
        @Composable @ReadOnlyComposable
        get() = LocalPalette.current.surface3

    val Sheet: Color
        @Composable @ReadOnlyComposable
        get() = LocalPalette.current.sheet

    val Muted: Color
        @Composable @ReadOnlyComposable
        get() = LocalPalette.current.muted

    val ChipFill: Color
        @Composable @ReadOnlyComposable
        get() = LocalPalette.current.chipFill

    val Border: Color
        @Composable @ReadOnlyComposable
        get() = LocalPalette.current.border

    val Separator: Color
        @Composable @ReadOnlyComposable
        get() = LocalPalette.current.separator

    val TextPrimary: Color
        @Composable @ReadOnlyComposable
        get() = LocalPalette.current.textPrimary

    val TextBright: Color
        @Composable @ReadOnlyComposable
        get() = LocalPalette.current.textBright

    val TextSoft: Color
        @Composable @ReadOnlyComposable
        get() = LocalPalette.current.textSoft

    val IconSoft: Color
        @Composable @ReadOnlyComposable
        get() = LocalPalette.current.iconSoft

    val TextSecondary: Color
        @Composable @ReadOnlyComposable
        get() = LocalPalette.current.textSecondary

    val TextTertiary: Color
        @Composable @ReadOnlyComposable
        get() = LocalPalette.current.textTertiary

    val Accent: Color
        @Composable @ReadOnlyComposable
        get() = LocalPalette.current.accent

    val OnAccent: Color
        @Composable @ReadOnlyComposable
        get() = LocalPalette.current.onAccent

    val IncomingBubble: Color
        @Composable @ReadOnlyComposable
        get() = LocalPalette.current.incomingBubble

    val ToggleOff: Color
        @Composable @ReadOnlyComposable
        get() = LocalPalette.current.toggleOff

    val Highlight: Color
        @Composable @ReadOnlyComposable
        get() = LocalPalette.current.highlight

    val OnHighlight: Color
        @Composable @ReadOnlyComposable
        get() = LocalPalette.current.onHighlight

    val MoneyIn: Color
        @Composable @ReadOnlyComposable
        get() = LocalPalette.current.moneyIn

    val Ink: Color
        @Composable @ReadOnlyComposable
        get() = LocalPalette.current.ink

    val OnInk: Color
        @Composable @ReadOnlyComposable
        get() = LocalPalette.current.onInk
}

object BubbleShapes {
    val Bubble = RoundedCornerShape(18.dp)
    val Group = RoundedCornerShape(14.dp)
    val Card = RoundedCornerShape(18.dp)
    val Sheet = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
}

/**
 * Inter (OFL-1.1, `assets/licenses/LICENSE-inter.txt`), the same files `design/screens.html` loads, so the app and
 * the mockups render identically. Characters Inter lacks, such as Bangla, fall back to the system font.
 */
val Inter =
    FontFamily(
        Font(R.font.inter_regular, FontWeight.Normal),
        Font(R.font.inter_medium, FontWeight.Medium),
        Font(R.font.inter_semibold, FontWeight.SemiBold),
        Font(R.font.inter_bold, FontWeight.Bold),
        Font(R.font.inter_extrabold, FontWeight.ExtraBold),
    )

/** Bricolage Grotesque (OFL-1.1, `assets/licenses/LICENSE-bricolage.txt`): headings, codes and big amounts only. */
val Display =
    FontFamily(
        Font(R.font.bricolage_semibold, FontWeight.SemiBold),
        Font(R.font.bricolage_bold, FontWeight.Bold),
        Font(R.font.bricolage_extrabold, FontWeight.ExtraBold),
    )

/**
 * Type from the mockup CSS, 1px = 1sp. No line height means CSS "normal" (Inter's own metrics); a set line
 * height spreads its extra space evenly above and below, as CSS does.
 */
object BubbleType {
    val Default =
        TextStyle(
            fontFamily = Inter,
            fontSize = 14.sp,
            lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
        )
    val LargeTitle = Default.copy(fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.5).sp)
    val RowName = Default.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold)
    val Body = Default
    val Preview = Default.copy(fontSize = 13.sp, lineHeight = 16.9.sp)
    val Meta = Default.copy(fontSize = 12.sp)
}

/** Inter's x-height as a fraction of the font size (OS/2 sxHeight 1118 / 2048), for CSS `vertical-align: middle`. */
const val INTER_X_HEIGHT = 0.5459f

/** Material's own styles in Inter too, for any Material component that brings its own text. */
private val InterTypography =
    Typography().run {
        Typography(
            displayLarge = displayLarge.copy(fontFamily = Inter),
            displayMedium = displayMedium.copy(fontFamily = Inter),
            displaySmall = displaySmall.copy(fontFamily = Inter),
            headlineLarge = headlineLarge.copy(fontFamily = Inter),
            headlineMedium = headlineMedium.copy(fontFamily = Inter),
            headlineSmall = headlineSmall.copy(fontFamily = Inter),
            titleLarge = titleLarge.copy(fontFamily = Inter),
            titleMedium = titleMedium.copy(fontFamily = Inter),
            titleSmall = titleSmall.copy(fontFamily = Inter),
            bodyLarge = bodyLarge.copy(fontFamily = Inter),
            bodyMedium = bodyMedium.copy(fontFamily = Inter),
            bodySmall = bodySmall.copy(fontFamily = Inter),
            labelLarge = labelLarge.copy(fontFamily = Inter),
            labelMedium = labelMedium.copy(fontFamily = Inter),
            labelSmall = labelSmall.copy(fontFamily = Inter),
        )
    }

private const val MOCKUP_WIDTH_DP = 300f

/** Owner's iPhone sizing: every size is mockup px × 1.3, as on a 390pt screen. */
private const val IPHONE_SCALE = 1.3f

/** A size as drawn on the v2 canvas, which is 390pt wide: undoes the mockup scale [BubbleTheme] applies. */
val Int.pt: Dp get() = (this / IPHONE_SCALE).dp

/** [pt] for type and letter spacing. */
val Int.ptSp: TextUnit get() = (this / IPHONE_SCALE).sp

/** [pt] for a fractional board size. */
val Double.pt: Dp get() = (this / IPHONE_SCALE).dp

/** [ptSp] for a fractional board size, such as a 21.6 line height. */
val Double.ptSp: TextUnit get() = (this / IPHONE_SCALE).sp

/** Applies the chosen theme, colours and text size. The default is the light theme of the 16 Dec 2026 boards. */
@Composable
fun BubbleTheme(
    settings: AppSettings = AppSettings(),
    content: @Composable () -> Unit,
) {
    val palette = paletteOf(settings, isSystemInDarkTheme())
    val scheme = if (palette.light) lightColorScheme() else darkColorScheme()
    MaterialTheme(
        colorScheme =
            scheme.copy(
                primary = palette.accent,
                onPrimary = palette.onAccent,
                background = palette.background,
                onBackground = palette.textPrimary,
                surface = palette.surface,
                onSurface = palette.textPrimary,
                error = BubbleColors.Destructive,
            ),
        motionScheme = MotionScheme.expressive(),
        typography = InterTypography,
    ) {
        // Narrower phones scale less, so no screen is ever laid out narrower than the mockup.
        val scale = (LocalConfiguration.current.smallestScreenWidthDp / MOCKUP_WIDTH_DP).coerceIn(1f, IPHONE_SCALE)
        val system = LocalDensity.current
        CompositionLocalProvider(
            LocalPalette provides palette,
            // The boards draw your own bubbles in ink on the light theme, unless you picked a colour.
            LocalOwnBubble provides if (palette.light && settings.accent == null) palette.ink else palette.accent,
            LocalDensity provides Density(system.density * scale, system.fontScale * settings.textScale),
            // Plain Text() gets the mockup's base text (Inter 14, normal line height) rather than Material's bodyLarge.
            LocalTextStyle provides BubbleType.Default,
            content = content,
        )
    }
}

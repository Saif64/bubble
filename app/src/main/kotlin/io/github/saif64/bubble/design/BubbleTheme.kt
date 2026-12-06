package io.github.saif64.bubble.design

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Colour tokens from the approved mockups (spec §6, `design/screens.html`). */
object BubbleColors {
    val Background = Color(0xFF000000)
    val Surface = Color(0xFF1C1C1E)
    val Surface2 = Color(0xFF2C2C2E)
    val Surface3 = Color(0xFF3A3A3C)
    val Border = Color(0x1AFFFFFF)
    val Separator = Color(0xFF2C2C2E)
    val TextPrimary = Color(0xFFFFFFFF)
    val TextBright = Color(0xFFE5E5EA)
    val TextSoft = Color(0xFFC7C7CC)
    val IconSoft = Color(0xFFAEAEB2)
    val TextSecondary = Color(0xFF8E8E93)
    val TextTertiary = Color(0xFF636366)
    val Accent = Color(0xFF30D158)
    val OnAccent = Color(0xFF00210C)
    val IncomingBubble = Color(0xFF262628)
    val Destructive = Color(0xFFFF453A)
}

object BubbleShapes {
    val Bubble = RoundedCornerShape(18.dp)
    val Group = RoundedCornerShape(14.dp)
    val Card = RoundedCornerShape(18.dp)
    val Sheet = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
}

/** Type scale from the mockups. The system font is kept so Bangla falls back to the system Bengali font. */
object BubbleType {
    val LargeTitle = TextStyle(fontSize = 32.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.5).sp)
    val RowName = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Bold)
    val Body = TextStyle(fontSize = 14.sp, lineHeight = 19.sp)
    val Preview = TextStyle(fontSize = 13.sp, lineHeight = 17.sp)
    val Meta = TextStyle(fontSize = 12.sp, lineHeight = 16.sp)
}

/** Bubble is always black (the designed theme); Material components inherit the same tokens. */
@Composable
fun BubbleTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme =
            darkColorScheme(
                primary = BubbleColors.Accent,
                onPrimary = BubbleColors.OnAccent,
                background = BubbleColors.Background,
                onBackground = BubbleColors.TextPrimary,
                surface = BubbleColors.Surface,
                onSurface = BubbleColors.TextPrimary,
                error = BubbleColors.Destructive,
            ),
        content = content,
    )
}

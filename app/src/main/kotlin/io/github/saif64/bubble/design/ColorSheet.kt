package io.github.saif64.bubble.design

import android.graphics.Color.colorToHSV
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.saif64.bubble.R
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Screen 24: a colour wheel (hue around, saturation outwards), brightness, the hex code and a live bubble.
 * [onDefault], when given, offers going back to the app-wide colour.
 */
@Composable
fun BoxScope.ColorSheet(
    title: String,
    initial: Color,
    onDone: (Int) -> Unit,
    onDismiss: () -> Unit,
    onDefault: (() -> Unit)? = null,
) {
    val start = remember { FloatArray(3).also { colorToHSV(initial.toArgb(), it) } }
    var hue by remember { mutableFloatStateOf(start[0]) }
    var saturation by remember { mutableFloatStateOf(start[1]) }
    var brightness by remember { mutableFloatStateOf(start[2]) }
    val color = Color.hsv(hue, saturation, brightness)

    BottomSheet(onDismiss) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FloatingCircleButton(BubbleIcons.Close, stringResource(R.string.colour_close), onDismiss, size = 34.dp, iconSize = 16.dp)
            Text(title, style = BubbleType.Default.copy(fontWeight = FontWeight.Bold), color = BubbleColors.TextPrimary)
            Text(
                stringResource(R.string.colour_done),
                style = BubbleType.Default.copy(fontWeight = FontWeight.Bold),
                color = BubbleColors.Accent,
                modifier = Modifier.clickable(role = Role.Button) { onDone(color.toArgb()) }.padding(8.dp),
            )
        }

        fun pick(
            at: Offset,
            size: IntSize,
        ) {
            val radius = size.width / 2f
            val dx = at.x - radius
            val dy = at.y - radius
            hue = ((atan2(dy, dx) * 180 / PI).toFloat() + 360) % 360
            saturation = (hypot(dx, dy) / radius).coerceAtMost(1f)
        }
        Canvas(
            Modifier
                .align(Alignment.CenterHorizontally)
                .size(170.dp)
                .pointerInput(Unit) { detectTapGestures { pick(it, size) } }
                .pointerInput(Unit) { detectDragGestures { change, _ -> pick(change.position, size) } },
        ) {
            drawCircle(Brush.sweepGradient(Rainbow))
            drawCircle(Brush.radialGradient(0f to Color.White, 1f to Color.Transparent))
            val angle = hue * PI / 180
            val reach = saturation * size.minDimension / 2
            val at = center + Offset((cos(angle) * reach).toFloat(), (sin(angle) * reach).toFloat())
            drawCircle(color, 11.dp.toPx(), at)
            drawCircle(Color.White, 11.dp.toPx(), at, style = Stroke(3.dp.toPx()))
        }
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp)) {
            val brightnessLabel = stringResource(R.string.colour_brightness)
            ControlLabel(brightnessLabel)
            // Never fully dark: a black bubble would vanish into the black theme.
            BubbleSlider(brightness, { brightness = it }, brightnessLabel, range = 0.25f..1f)
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            CompositionLocalProvider(LocalOwnBubble provides color) {
                MessageBubble(stringResource(R.string.colour_preview), outgoing = true)
            }
            Spacer(Modifier.weight(1f))
            Text(
                "#%06X".format(color.toArgb() and 0xFFFFFF),
                style = BubbleType.Default.copy(fontFamily = FontFamily.Monospace),
                color = BubbleColors.TextSecondary,
            )
        }
        Note(stringResource(R.string.colour_note), Modifier.padding(top = 10.dp))
        if (onDefault != null) {
            Text(
                stringResource(R.string.colour_default),
                style = BubbleType.Default.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                color = BubbleColors.Accent,
                modifier = Modifier.align(Alignment.CenterHorizontally).clickable(role = Role.Button, onClick = onDefault).padding(8.dp),
            )
        }
    }
}

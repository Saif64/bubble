package io.github.saif64.bubble.design

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** A small grey label above a control (the mockups' `.lab`). */
@Composable
fun ControlLabel(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(text, style = BubbleType.Default.copy(fontSize = 13.sp), color = BubbleColors.TextSoft, modifier = modifier)
}

/** The rainbow a hue wheel and the custom swatch show. */
val Rainbow = listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red)

/** Colour circles (`.sw`); the chosen one gets a ring. [onCustom] adds the rainbow circle at the end. */
@Composable
fun Swatches(
    colors: List<Color>,
    names: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    customName: String = "",
    onCustom: (() -> Unit)? = null,
) {
    Row(Modifier.padding(top = 4.dp, bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        colors.forEachIndexed { i, color ->
            Swatch(Brush.linearGradient(listOf(color, color)), names[i], i == selected) { onSelect(i) }
        }
        if (onCustom != null) Swatch(Brush.sweepGradient(Rainbow), customName, selected !in colors.indices, onCustom)
    }
}

@Composable
private fun Swatch(
    fill: Brush,
    name: String,
    on: Boolean,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .size(26.dp)
            .then(if (on) Modifier.border(2.dp, BubbleColors.TextPrimary, CircleShape).padding(4.dp) else Modifier)
            .background(fill, CircleShape)
            .selectable(on, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = name },
    )
}

/**
 * The mockups' `.sl`: a 4dp track, accent up to a 22dp white knob. Written here because Material's slider only
 * takes a custom knob and track through its state overload, which can't follow a saved value.
 */
@Composable
fun BubbleSlider(
    value: Float,
    onChange: (Float) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    range: ClosedFloatingPointRange<Float> = 0f..1f,
    onChangeFinished: () -> Unit = {},
) {
    val change by rememberUpdatedState(onChange)
    val finished by rememberUpdatedState(onChangeFinished)
    val span = range.endInclusive - range.start
    val fraction = ((value - range.start) / span).coerceIn(0f, 1f)

    fun valueAt(
        x: Float,
        width: Int,
    ) = range.start + (x / width).coerceIn(0f, 1f) * span
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(40.dp)
            .semantics {
                contentDescription = label
                progressBarRangeInfo = ProgressBarRangeInfo(value, range)
                setProgress {
                    change(it.coerceIn(range))
                    finished()
                    true
                }
            }.pointerInput(range) {
                detectTapGestures {
                    change(valueAt(it.x, size.width))
                    finished()
                }
            }.pointerInput(range) {
                detectHorizontalDragGestures(onDragEnd = { finished() }) { event, _ ->
                    change(valueAt(event.position.x, size.width))
                }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(Modifier.fillMaxWidth().height(4.dp).background(BubbleColors.Surface3, CircleShape))
        Box(Modifier.fillMaxWidth(fraction).height(4.dp).background(BubbleColors.Accent, CircleShape))
        Box(
            Modifier
                .offset(x = (maxWidth - 22.dp) * fraction)
                .size(22.dp)
                // White on the light theme's white card needs a shadow to be seen.
                .dropShadow(CircleShape, Shadow(radius = 4.dp, color = Color.Black, offset = DpOffset(0.dp, 1.dp), alpha = 0.35f))
                .background(Color.White, CircleShape),
        )
    }
}

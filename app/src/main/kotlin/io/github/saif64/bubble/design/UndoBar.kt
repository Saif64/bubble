package io.github.saif64.bubble.design

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import io.github.saif64.bubble.R

/** "Code deleted · Undo": a solid pill that rises while the delete can still be taken back. */
@Composable
fun UndoBar(
    visible: Boolean,
    message: String,
    onUndo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Keeps its words while it slides away.
    val last = remember { arrayOf(message) }
    if (visible) last[0] = message
    val motion = MaterialTheme.motionScheme
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = slideInVertically(motion.defaultSpatialSpec()) { it } + fadeIn(motion.defaultEffectsSpec()),
        exit = slideOutVertically(motion.defaultSpatialSpec()) { it } + fadeOut(motion.defaultEffectsSpec()),
    ) {
        Row(
            Modifier
                .clip(CircleShape)
                .background(BubbleColors.Ink)
                .heightIn(min = 48.pt)
                .padding(start = 20.pt, end = 8.pt)
                .semantics { liveRegion = LiveRegionMode.Polite },
            horizontalArrangement = Arrangement.spacedBy(8.pt),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(last[0], style = BubbleType.Default.copy(fontSize = 15.ptSp), color = BubbleColors.OnInk)
            Text(
                stringResource(R.string.action_undo),
                style = BubbleType.Default.copy(fontSize = 15.ptSp, fontWeight = FontWeight.Bold),
                color = BubbleColors.OnInk,
                modifier =
                    Modifier
                        .squashClickable(Modifier.clip(CircleShape).background(BubbleColors.OnInk.copy(alpha = 0.14f)), onClick = onUndo)
                        .padding(horizontal = 14.pt, vertical = 9.pt),
            )
        }
    }
}

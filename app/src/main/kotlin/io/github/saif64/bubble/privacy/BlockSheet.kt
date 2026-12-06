package io.github.saif64.bubble.privacy

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.saif64.bubble.R
import io.github.saif64.bubble.data.BlockType
import io.github.saif64.bubble.design.BottomSheet
import io.github.saif64.bubble.design.BubbleColors
import io.github.saif64.bubble.design.BubbleIcons
import io.github.saif64.bubble.design.BubbleType
import io.github.saif64.bubble.design.Segmented
import io.github.saif64.bubble.design.floatingSurface

/**
 * Screen 23: block a number (typed or picked from contacts) or a word. Opened from a profile, Privacy or a
 * long-press; [value] holds what's typed, prefilled with the number when opened from a profile.
 */
@Composable
fun BoxScope.BlockSheet(
    value: TextFieldState,
    onBlock: (BlockType, String) -> Unit,
    onPickContact: () -> Unit,
    onDismiss: () -> Unit,
) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val type = if (tab == 0) BlockType.Number else BlockType.Word
    BottomSheet(onDismiss, title = stringResource(R.string.block_title), bottomPadding = 28.dp) {
        // CSS collapses the margins around it: 8dp from the title (its own 6dp is absorbed) and 12dp to the field.
        Segmented(
            listOf(stringResource(R.string.block_number), stringResource(R.string.block_word)),
            tab,
            { tab = it },
            margin = PaddingValues(start = 12.dp, end = 12.dp, top = 2.dp, bottom = 8.dp),
        )
        Row(
            Modifier
                .padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 12.dp)
                .fillMaxWidth()
                // CSS min-height 44 plus 4dp padding above and below.
                .heightIn(min = 52.dp)
                .floatingSurface(RoundedCornerShape(22.dp))
                .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicTextField(
                state = value,
                modifier = Modifier.weight(1f),
                textStyle = BubbleType.Default.copy(color = BubbleColors.TextPrimary),
                lineLimits = TextFieldLineLimits.SingleLine,
                cursorBrush = SolidColor(BubbleColors.Accent),
                keyboardOptions = KeyboardOptions(keyboardType = if (type == BlockType.Number) KeyboardType.Phone else KeyboardType.Text),
                decorator = { field ->
                    Box {
                        if (value.text.isEmpty()) {
                            val hint = if (type == BlockType.Number) R.string.block_number_hint else R.string.block_word_hint
                            Text(stringResource(hint), style = BubbleType.Default, color = BubbleColors.TextTertiary)
                        }
                        field()
                    }
                },
            )
            if (type == BlockType.Number) {
                Spacer(Modifier.width(8.dp))
                val pick = stringResource(R.string.block_pick_contact)
                Box(
                    Modifier
                        .size(34.dp)
                        .background(BubbleColors.Surface2, CircleShape)
                        .clickable(role = Role.Button, onClickLabel = pick, onClick = onPickContact),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(painterResource(BubbleIcons.Contact), pick, tint = BubbleColors.Accent, modifier = Modifier.size(16.dp))
                }
            }
        }
        Text(
            stringResource(if (type == BlockType.Number) R.string.block_number_note else R.string.block_word_note),
            style = BubbleType.Default.copy(fontSize = 12.sp, lineHeight = 16.8.sp),
            color = BubbleColors.TextSecondary,
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 14.dp),
        )
        Box(
            Modifier
                .padding(horizontal = 16.dp)
                .fillMaxWidth()
                .height(48.dp)
                .background(BubbleColors.Destructive, RoundedCornerShape(24.dp))
                .clickable(role = Role.Button, enabled = value.text.isNotBlank()) { onBlock(type, value.text.toString()) },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                stringResource(if (type == BlockType.Number) R.string.block_number_action else R.string.block_word_action),
                style = BubbleType.Default.copy(fontWeight = FontWeight.ExtraBold),
                color = BubbleColors.TextPrimary,
            )
        }
    }
}

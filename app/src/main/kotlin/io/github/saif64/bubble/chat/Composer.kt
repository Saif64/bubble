package io.github.saif64.bubble.chat

import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.saif64.bubble.R
import io.github.saif64.bubble.data.Attachment
import io.github.saif64.bubble.design.BubbleColors
import io.github.saif64.bubble.design.BubbleIcons
import io.github.saif64.bubble.design.BubbleType
import io.github.saif64.bubble.design.FloatingCircleButton
import io.github.saif64.bubble.design.UriImage
import io.github.saif64.bubble.design.floatingSurface
import io.github.saif64.bubble.sms.Sim
import io.github.saif64.bubble.sms.SmsParts

private val PillText = BubbleType.Default.copy(fontSize = 12.sp)
private val FieldText = BubbleType.Default

/** Returns a tap handler that dictates into [draft] with the system speech recogniser, at the cursor. */
@Composable
fun rememberVoiceInput(draft: TextFieldState): () -> Unit {
    val speech =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val words =
                result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
                    ?: return@rememberLauncherForActivityResult
            draft.edit {
                val at = selection.min
                val text = if (at > 0 && !originalText[at - 1].isWhitespace()) " $words" else words
                replace(at, selection.max, text)
                selection = TextRange(at + text.length)
            }
        }
    return {
        try {
            speech.launch(
                Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM),
            )
        } catch (e: ActivityNotFoundException) {
            // No speech recogniser on this phone: the mic does nothing.
        }
    }
}

/**
 * The floating composer from the mockups: + button and text field, with the SIM pill and part counter above it
 * when they apply. Shared by a chat and the New message sheet. [fade] is the colour the content fades into.
 */
@Composable
fun Composer(
    draft: TextFieldState,
    placeholder: String,
    sim: Sim?,
    parts: SmsParts?,
    canSend: Boolean,
    onAttach: () -> Unit,
    onVoice: () -> Unit,
    onSend: () -> Unit,
    onSwitchSim: () -> Unit,
    modifier: Modifier = Modifier,
    fade: Color = BubbleColors.Background,
    focus: FocusRequester? = null,
    onSendLater: () -> Unit = {},
    attachment: Attachment? = null,
    onRemoveAttachment: () -> Unit = {},
) {
    Column(
        modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(0f to Color.Transparent, 0.3f to fade))
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
            // 18dp from the bottom to the field, as in the mockup, less the + button's 5dp touch-target margin.
            .padding(top = 16.dp, bottom = 13.dp),
    ) {
        if (sim != null || parts != null) {
            Row(
                Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 7.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (sim != null) {
                    SmallPill(stringResource(R.string.chat_from_sim, sim.label), icon = BubbleIcons.Sim, onClick = onSwitchSim)
                } else {
                    Spacer(Modifier)
                }
                parts?.let { SmallPill(stringResource(R.string.chat_parts, it.used, it.capacity, it.parts)) }
            }
        }
        if (attachment != null) {
            Row(
                Modifier.padding(start = 58.dp, bottom = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (attachment.isImage) {
                    UriImage(attachment.uri, Modifier.size(64.dp).clip(RoundedCornerShape(12.dp)))
                } else {
                    SmallPill(stringResource(R.string.chat_contact_card), icon = BubbleIcons.Contact)
                }
                FloatingCircleButton(
                    BubbleIcons.Close,
                    stringResource(R.string.chat_remove_attachment),
                    onRemoveAttachment,
                    size = 28.dp,
                    iconSize = 14.dp,
                )
            }
        }
        Row(Modifier.fillMaxWidth().padding(start = 7.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            FloatingCircleButton(
                BubbleIcons.Plus,
                stringResource(R.string.chat_attach),
                onAttach,
                tint = BubbleColors.IconSoft,
            )
            Spacer(Modifier.width(3.dp))
            Field(draft, placeholder, canSend, attachment != null, onVoice, onSend, onSendLater, Modifier.weight(1f), focus)
        }
    }
}

@Composable
private fun Field(
    draft: TextFieldState,
    placeholder: String,
    canSend: Boolean,
    attached: Boolean,
    onVoice: () -> Unit,
    onSend: () -> Unit,
    onSendLater: () -> Unit,
    modifier: Modifier,
    focus: FocusRequester?,
) {
    // A photo on its own can be sent too.
    val typing = draft.text.isNotEmpty() || attached
    Row(
        modifier
            .heightIn(min = 38.dp)
            .floatingSurface(RoundedCornerShape(19.dp))
            .padding(start = 14.dp, end = if (typing) 4.dp else 12.dp),
        // A long draft grows the field upwards; send and mic stay on its last line.
        verticalAlignment = Alignment.Bottom,
    ) {
        BasicTextField(
            state = draft,
            modifier =
                Modifier
                    .weight(1f)
                    .align(Alignment.CenterVertically)
                    .then(if (focus != null) Modifier.focusRequester(focus) else Modifier)
                    .padding(vertical = 9.dp),
            textStyle = FieldText.copy(color = BubbleColors.TextPrimary),
            lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = 5),
            cursorBrush = SolidColor(BubbleColors.Accent),
            decorator = { field ->
                Box {
                    if (draft.text.isEmpty()) {
                        Text(
                            placeholder,
                            style = FieldText,
                            color = BubbleColors.TextTertiary,
                            maxLines = 1,
                        )
                    }
                    field()
                }
            },
        )
        if (typing) {
            Box(
                Modifier
                    .padding(bottom = 5.dp)
                    .size(28.dp)
                    .background(BubbleColors.Accent, CircleShape)
                    // A long press schedules instead (spec §7).
                    .combinedClickable(
                        enabled = canSend,
                        role = Role.Button,
                        onClickLabel = stringResource(R.string.chat_send),
                        onLongClickLabel = stringResource(R.string.schedule_title),
                        onLongClick = onSendLater,
                    ) { onSend() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(BubbleIcons.Send),
                    stringResource(R.string.chat_send),
                    tint = BubbleColors.TextPrimary,
                    modifier = Modifier.size(16.dp),
                )
            }
        } else {
            Icon(
                painterResource(BubbleIcons.Mic),
                stringResource(R.string.chat_voice),
                tint = BubbleColors.TextSecondary,
                modifier = Modifier.padding(bottom = 11.dp).size(16.dp).clickable(role = Role.Button) { onVoice() },
            )
        }
    }
}

/** The mockup's `.simp`: a 12sp label on a floating surface, used for the SIM and the part counter. */
@Composable
private fun SmallPill(
    text: String,
    icon: Int? = null,
    onClick: (() -> Unit)? = null,
) {
    Row(
        Modifier
            .floatingSurface(RoundedCornerShape(12.dp))
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(painterResource(icon), null, tint = BubbleColors.TextSoft, modifier = Modifier.size(14.dp))
        Text(text, style = PillText, color = BubbleColors.TextSoft, modifier = Modifier.widthIn(max = 220.dp), maxLines = 1)
    }
}

package io.github.saif64.bubble.chat

import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
import androidx.compose.ui.text.font.FontWeight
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
import io.github.saif64.bubble.design.pressSquash
import io.github.saif64.bubble.design.pt
import io.github.saif64.bubble.design.ptSp
import io.github.saif64.bubble.design.squashClickable
import io.github.saif64.bubble.sms.Sim
import io.github.saif64.bubble.sms.SmsParts

private val PillText = BubbleType.Default.copy(fontSize = 12.sp)
private val FieldText = BubbleType.Default

/** Quick replies: 19pt round but for a tight bottom-start corner. */
private val ChipShape = RoundedCornerShape(19.pt, 19.pt, 19.pt, 6.pt)

/** The ink mic and send: 24pt round but for a tight bottom-end corner. */
private val InkButtonShape = RoundedCornerShape(24.pt, 24.pt, 6.pt, 24.pt)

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
 * The floating composer (v2): quick replies, then one solid pill holding +, the field, the part counter and
 * send, with the SIM pill and attachment above it when they apply. Shared by a chat and the New message sheet.
 * [fade] is the colour the content fades into.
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
    quickReplies: List<String> = emptyList(),
) {
    Column(
        modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(0f to Color.Transparent, 0.3f to fade))
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
            .padding(top = 10.pt, bottom = 24.pt),
    ) {
        // Only for an empty field, so a tap can never replace what was typed.
        if (quickReplies.isNotEmpty() && draft.text.isEmpty() && attachment == null) QuickReplies(draft, quickReplies)
        if (sim != null) {
            Box(Modifier.padding(start = 16.pt, bottom = 7.pt)) {
                SmallPill(stringResource(R.string.chat_from_sim, sim.label), icon = BubbleIcons.Sim, onClick = onSwitchSim)
            }
        }
        if (attachment != null) {
            Row(
                Modifier.padding(start = 16.pt, bottom = 7.pt),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.pt),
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
        // The 16 Dec 2026 Chat board: an outlined + circle, the field in its own pill, and the ink mic or send.
        Row(
            Modifier
                .padding(start = 16.pt, end = 16.pt, top = 10.pt)
                .fillMaxWidth(),
            // A long draft grows the field upwards; the buttons stay on its last line.
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(8.pt),
        ) {
            Box(
                Modifier
                    .squashClickable(
                        Modifier
                            .size(48.pt)
                            .clip(CircleShape)
                            .background(BubbleColors.Surface)
                            .border(1.pt, BubbleColors.Border, CircleShape),
                        onClickLabel = stringResource(R.string.chat_attach),
                        onClick = onAttach,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(BubbleIcons.Plus),
                    stringResource(R.string.chat_attach),
                    tint = BubbleColors.TextPrimary,
                    modifier = Modifier.size(22.pt),
                )
            }
            Field(
                draft,
                placeholder,
                parts,
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(24.pt))
                    .background(BubbleColors.Surface)
                    .border(1.pt, BubbleColors.Border, RoundedCornerShape(24.pt))
                    .padding(horizontal = 12.pt),
                focus,
            )
            SendOrMic(draft, canSend, attachment != null, onVoice, onSend, onSendLater)
        }
    }
}

@Composable
private fun QuickReplies(
    draft: TextFieldState,
    replies: List<String>,
) {
    Row(
        Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.pt),
        horizontalArrangement = Arrangement.spacedBy(8.pt),
    ) {
        replies.forEach { reply ->
            Text(
                reply,
                style = BubbleType.Default.copy(fontSize = 14.ptSp, fontWeight = FontWeight.SemiBold),
                color = BubbleColors.TextPrimary,
                maxLines = 1,
                modifier =
                    Modifier
                        .squashClickable(
                            Modifier
                                .height(38.pt)
                                .clip(ChipShape)
                                .background(BubbleColors.Surface)
                                .border(1.pt, BubbleColors.Border, ChipShape),
                        ) { draft.setTextAndPlaceCursorAtEnd(reply) }
                        .wrapContentHeight()
                        .padding(horizontal = 14.pt),
            )
        }
    }
}

@Composable
private fun Field(
    draft: TextFieldState,
    placeholder: String,
    parts: SmsParts?,
    modifier: Modifier,
    focus: FocusRequester?,
) {
    // The counter sits under the text, so the field keeps the pill's full width.
    Column(modifier.heightIn(min = 48.pt), verticalArrangement = Arrangement.Center) {
        BasicTextField(
            state = draft,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .then(if (focus != null) Modifier.focusRequester(focus) else Modifier)
                    .padding(horizontal = 4.pt, vertical = 8.pt),
            textStyle = FieldText.copy(color = BubbleColors.TextPrimary, fontSize = 16.ptSp),
            lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = 5),
            cursorBrush = SolidColor(BubbleColors.Accent),
            decorator = { field ->
                Box {
                    if (draft.text.isEmpty()) {
                        Text(placeholder, style = FieldText.copy(fontSize = 16.ptSp), color = BubbleColors.TextTertiary, maxLines = 1)
                    }
                    field()
                }
            },
        )
        parts?.let {
            Text(
                stringResource(R.string.chat_parts, it.used, it.capacity, it.parts),
                style = BubbleType.Default.copy(fontSize = 12.ptSp, fontFeatureSettings = "tnum"),
                color = BubbleColors.TextTertiary,
                maxLines = 1,
                modifier = Modifier.align(Alignment.End).padding(end = 4.pt, bottom = 4.pt),
            )
        }
    }
}

/** The mic while the field is empty; Send, popping in, once there is something to send. */
@Composable
private fun SendOrMic(
    draft: TextFieldState,
    canSend: Boolean,
    attached: Boolean,
    onVoice: () -> Unit,
    onSend: () -> Unit,
    onSendLater: () -> Unit,
) {
    val motion = MaterialTheme.motionScheme
    // A photo on its own can be sent too.
    val typing = draft.text.isNotEmpty() || attached
    AnimatedContent(
        targetState = typing,
        transitionSpec = {
            (scaleIn(motion.fastSpatialSpec(), initialScale = 0.4f) + fadeIn(motion.fastEffectsSpec())) togetherWith
                (scaleOut(motion.fastSpatialSpec(), targetScale = 0.4f) + fadeOut(motion.fastEffectsSpec()))
        },
        label = "send-mic",
    ) { send ->
        val source = remember { MutableInteractionSource() }
        if (send) {
            Box(
                Modifier
                    .pressSquash(source)
                    .size(48.pt)
                    .clip(InkButtonShape)
                    .background(BubbleColors.TextPrimary)
                    // A long press schedules instead (spec §7).
                    .combinedClickable(
                        interactionSource = source,
                        indication = LocalIndication.current,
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
                    tint = BubbleColors.Background,
                    modifier = Modifier.size(20.pt),
                )
            }
        } else {
            Box(
                Modifier.squashClickable(
                    Modifier.size(48.pt).clip(InkButtonShape).background(BubbleColors.TextPrimary),
                    onClick = onVoice,
                ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(BubbleIcons.Mic),
                    stringResource(R.string.chat_voice),
                    tint = BubbleColors.Background,
                    modifier = Modifier.size(20.pt),
                )
            }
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

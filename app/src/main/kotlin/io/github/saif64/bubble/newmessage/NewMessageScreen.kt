package io.github.saif64.bubble.newmessage

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.saif64.bubble.R
import io.github.saif64.bubble.chat.Composer
import io.github.saif64.bubble.data.Attachment
import io.github.saif64.bubble.design.Avatar
import io.github.saif64.bubble.design.BubbleColors
import io.github.saif64.bubble.design.BubbleIcons
import io.github.saif64.bubble.design.BubbleType
import io.github.saif64.bubble.design.FloatingCircleButton
import io.github.saif64.bubble.design.floatingSurface
import io.github.saif64.bubble.sms.Sim
import io.github.saif64.bubble.sms.SmsParts

/** A chosen recipient: a contact's number, or a number typed in. */
data class Recipient(
    val name: String,
    val address: String,
)

/** A contact search result, ready to show: "Mobile · GP". */
data class ContactItem(
    val name: String,
    val number: String,
    val detail: String,
    val photoUri: String? = null,
)

data class NewMessageUiState(
    val recipients: List<Recipient> = emptyList(),
    val contacts: List<ContactItem> = emptyList(),
    /** What the To field searches for, so matches can be highlighted. */
    val query: String = "",
    val sim: Sim? = null,
    val parts: SmsParts? = null,
    val canSend: Boolean = false,
    val attachment: Attachment? = null,
)

sealed interface NewMessageEvent {
    data object Close : NewMessageEvent

    data class Pick(
        val contact: ContactItem,
    ) : NewMessageEvent

    data class Remove(
        val recipient: Recipient,
    ) : NewMessageEvent

    /** Done on the keyboard: a typed number becomes a recipient. */
    data object AddTyped : NewMessageEvent

    /** The + in the To field: the system contact picker. */
    data object PickContact : NewMessageEvent

    data object Attach : NewMessageEvent

    data object Voice : NewMessageEvent

    data object Send : NewMessageEvent

    data object SwitchSim : NewMessageEvent

    data object RemoveAttachment : NewMessageEvent

    /** Long-press on send. */
    data object SendLater : NewMessageEvent
}

private val TitleText = BubbleType.Default.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold)
private val SectionText = BubbleType.Default.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.4.sp)
private val ChipText = BubbleType.Default.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
private val NameText = BubbleType.Default.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold)

// In the mockup this 12px line sits in its 14px parent's line box (14 × Inter's 1.21 normal height).
private val DetailText = BubbleType.Default.copy(fontSize = 12.sp, lineHeight = 16.94.sp)

/** The approved "New message" sheet in `design/screens.html`. */
@Composable
fun NewMessageScreen(
    state: NewMessageUiState,
    query: TextFieldState,
    draft: TextFieldState,
    onEvent: (NewMessageEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    var composerHeight by remember { mutableStateOf(0.dp) }
    Box(modifier.fillMaxSize().background(BubbleColors.Background)) {
        Column(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(top = 24.dp)
                .background(BubbleColors.Sheet, RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)),
        ) {
            Box(
                Modifier
                    .padding(top = 7.dp, bottom = 5.dp)
                    .size(36.dp, 5.dp)
                    .background(BubbleColors.Muted, RoundedCornerShape(3.dp))
                    .align(Alignment.CenterHorizontally),
            )
            // The mockup pads the bar 14dp; the close button's 48dp touch target adds 5dp round its 38dp circle.
            Row(Modifier.fillMaxWidth().padding(horizontal = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                FloatingCircleButton(
                    BubbleIcons.Close,
                    stringResource(R.string.new_close),
                    { onEvent(NewMessageEvent.Close) },
                    iconSize = 16.dp,
                    tint = BubbleColors.TextSoft,
                )
                Text(
                    stringResource(R.string.new_title),
                    style = TitleText,
                    color = BubbleColors.TextPrimary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.size(48.dp))
            }
            ToField(state, query, onEvent)
            Text(
                stringResource(R.string.new_contacts).uppercase(),
                style = SectionText,
                color = BubbleColors.TextSecondary,
                modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 6.dp),
            )
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = composerHeight)) {
                items(state.contacts, key = { it.name + it.number }) { ContactRow(it, state.query, onEvent) }
            }
        }
        Composer(
            draft = draft,
            placeholder = stringResource(if (state.attachment != null) R.string.chat_field_mms else R.string.chat_field_sms),
            attachment = state.attachment,
            onRemoveAttachment = { onEvent(NewMessageEvent.RemoveAttachment) },
            sim = state.sim,
            parts = state.parts,
            canSend = state.canSend,
            onAttach = { onEvent(NewMessageEvent.Attach) },
            onVoice = { onEvent(NewMessageEvent.Voice) },
            onSend = { onEvent(NewMessageEvent.Send) },
            onSwitchSim = { onEvent(NewMessageEvent.SwitchSim) },
            onSendLater = { onEvent(NewMessageEvent.SendLater) },
            fade = BubbleColors.Sheet,
            modifier = Modifier.align(Alignment.BottomCenter).onSizeChanged { composerHeight = with(density) { it.height.toDp() } },
        )
    }
}

@Composable
private fun ToField(
    state: NewMessageUiState,
    query: TextFieldState,
    onEvent: (NewMessageEvent) -> Unit,
) {
    Row(
        Modifier
            // 12dp under the bar as in the mockup: less the close button's 5dp touch margin, plus the 1dp its CSS border adds.
            .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 6.dp)
            .fillMaxWidth()
            // CSS min-height 44 plus 4dp padding above and below.
            .heightIn(min = 52.dp)
            .floatingSurface(RoundedCornerShape(22.dp))
            .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FlowRow(
            Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.new_to), style = BubbleType.Default, color = BubbleColors.TextSecondary)
            state.recipients.forEach { Chip(it, onEvent) }
            BasicTextField(
                state = query,
                modifier = Modifier.weight(1f).padding(vertical = 4.dp),
                textStyle = BubbleType.Default.copy(color = BubbleColors.TextSecondary),
                lineLimits = TextFieldLineLimits.SingleLine,
                cursorBrush = SolidColor(BubbleColors.Accent),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Done),
                onKeyboardAction = { onEvent(NewMessageEvent.AddTyped) },
            )
        }
        Spacer(Modifier.width(8.dp))
        val add = stringResource(R.string.new_add_contact)
        Box(
            Modifier
                .size(34.dp)
                .background(BubbleColors.Surface2, CircleShape)
                .clickable(role = Role.Button, onClickLabel = add) { onEvent(NewMessageEvent.PickContact) },
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(BubbleIcons.Plus), add, tint = BubbleColors.Accent, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
private fun Chip(
    recipient: Recipient,
    onEvent: (NewMessageEvent) -> Unit,
) {
    Text(
        recipient.name,
        style = ChipText,
        color = BubbleColors.Accent,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier =
            Modifier
                .background(BubbleColors.ChipFill, RoundedCornerShape(14.dp))
                .clickable(role = Role.Button, onClickLabel = stringResource(R.string.new_remove, recipient.name)) {
                    onEvent(NewMessageEvent.Remove(recipient))
                }.padding(horizontal = 10.dp, vertical = 5.dp),
    )
}

@Composable
private fun ContactRow(
    contact: ContactItem,
    query: String,
    onEvent: (NewMessageEvent) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onEvent(NewMessageEvent.Pick(contact)) }
            .padding(horizontal = 16.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Avatar(contact.name, contact.photoUri, 36.dp, initialSize = 15.sp)
        Spacer(Modifier.width(10.dp))
        Column {
            Text(
                highlight(contact.name, query),
                style = NameText,
                color = BubbleColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(contact.detail, style = DetailText, color = BubbleColors.TextSecondary, maxLines = 1)
        }
    }
}

/** The part of [name] that matches what was typed, in the accent colour (the mockup's `<mark>`). */
@Composable
private fun highlight(
    name: String,
    query: String,
): AnnotatedString {
    val at = if (query.isBlank()) -1 else name.indexOf(query.trim(), ignoreCase = true)
    return buildAnnotatedString {
        append(name)
        if (at >= 0) addStyle(SpanStyle(color = BubbleColors.Accent), at, at + query.trim().length)
    }
}

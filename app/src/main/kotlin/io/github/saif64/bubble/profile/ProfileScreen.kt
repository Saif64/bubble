package io.github.saif64.bubble.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.saif64.bubble.R
import io.github.saif64.bubble.data.BlockType
import io.github.saif64.bubble.design.Avatar
import io.github.saif64.bubble.design.BubbleColors
import io.github.saif64.bubble.design.BubbleIcons
import io.github.saif64.bubble.design.BubbleType
import io.github.saif64.bubble.design.ConfirmSheet
import io.github.saif64.bubble.design.FloatingCircleButton
import io.github.saif64.bubble.design.FloatingPill
import io.github.saif64.bubble.design.Group
import io.github.saif64.bubble.design.GroupRow
import io.github.saif64.bubble.design.SectionHeader
import io.github.saif64.bubble.privacy.BlockSheet
import io.github.saif64.bubble.smart.MoneyDirection

/** What went between the user and this person this year (v2.8), already formatted for display. */
data class MoneyBetween(
    /** The totals; null for a side with nothing on it. */
    val sent: String? = null,
    val received: String? = null,
    /** The newest few, newest first. */
    val lines: List<MoneyLine> = emptyList(),
)

data class MoneyLine(
    /** The chat a tap opens. */
    val threadId: Long,
    /** Null for a request. */
    val direction: MoneyDirection?,
    /** "৳1,200". */
    val amount: String,
    /** "12 Dec". */
    val date: String,
    /** The day a request was paid; null while it hasn't been. */
    val paid: String? = null,
)

data class ProfileUiState(
    val title: String = "",
    val photoUri: String? = null,
    /** "Mobile · GP". */
    val detail: String = "",
    /** "+880 1••• ••• 456": enough to tell numbers apart. A tap copies the whole of [callNumber]. */
    val maskedNumber: String? = null,
    val callNumber: String? = null,
    /** The single number of a 1:1 chat; null for groups, which can't be blocked as one. */
    val address: String? = null,
    val pinned: Boolean = false,
    val muted: Boolean = false,
    val blocked: Boolean = false,
    val hidden: Boolean = false,
    /** This person's own bubble colour; null when they use the app's. */
    val bubbleColor: Color? = null,
    /** The conversation's sound in Android's settings; null while it's the default. */
    val sound: String? = null,
    /** Null until it is read, and when there is nothing to show. */
    val money: MoneyBetween? = null,
    val sheet: ProfileSheet? = null,
)

enum class ProfileSheet { Block, Delete }

sealed interface ProfileEvent {
    data object Back : ProfileEvent

    data object Edit : ProfileEvent

    data object Call : ProfileEvent

    data object CopyNumber : ProfileEvent

    data object Search : ProfileEvent

    /** A line of "This year": opens the chat of the text it is read from. */
    data class OpenChat(
        val threadId: Long,
    ) : ProfileEvent

    data object ToggleMute : ProfileEvent

    data object TogglePin : ProfileEvent

    data object BubbleColour : ProfileEvent

    data object Sound : ProfileEvent

    data object PhotosAndLinks : ProfileEvent

    /** Block opens the sheet; when already blocked, it unblocks. */
    data object Block : ProfileEvent

    /** Puts the chat behind the phone's lock, or shows it again. */
    data object Hide : ProfileEvent

    data object Delete : ProfileEvent

    data object ConfirmDelete : ProfileEvent

    data class ConfirmBlock(
        val type: BlockType,
        val value: String,
    ) : ProfileEvent

    data object PickContact : ProfileEvent

    data object DismissSheet : ProfileEvent
}

private val NameText = BubbleType.Default.copy(fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
private val ActionText = BubbleType.Default.copy(fontSize = 11.sp, textAlign = TextAlign.Center)

/** Screen 1 in `design/screens.html`: opened from the name pill in a chat. */
@Composable
fun ProfileScreen(
    state: ProfileUiState,
    blockValue: TextFieldState,
    onEvent: (ProfileEvent) -> Unit,
    modifier: Modifier = Modifier,
    avatarModifier: Modifier = Modifier,
    nameModifier: Modifier = Modifier,
) {
    Box(modifier.fillMaxSize().background(BubbleColors.Background)) {
        Column(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                .verticalScroll(rememberScrollState()),
        ) {
            // The mockup's bar: 10dp down, 14dp in, 39dp tall (38dp buttons plus their CSS border). The 48dp touch
            // targets overflow it, so the 9dp start padding puts the back button's circle 14dp in.
            Row(
                Modifier.fillMaxWidth().padding(start = 9.dp, end = 14.dp, top = 10.dp).height(39.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FloatingCircleButton(BubbleIcons.Back, stringResource(R.string.chat_back), { onEvent(ProfileEvent.Back) }, iconSize = 20.dp)
                // A group has no one contact to edit.
                if (state.address != null) {
                    FloatingPill(onClick = { onEvent(ProfileEvent.Edit) }) {
                        Text(
                            stringResource(R.string.profile_edit),
                            style = BubbleType.RowName.copy(fontWeight = FontWeight.SemiBold),
                            color = BubbleColors.Accent,
                        )
                    }
                }
            }
            Header(state, avatarModifier, nameModifier)
            Actions(state, onEvent)
            if (state.maskedNumber != null) {
                val copy = stringResource(R.string.profile_copy_number)
                Group {
                    GroupRow(
                        stringResource(R.string.profile_number),
                        onClick = { onEvent(ProfileEvent.CopyNumber) },
                        value = state.maskedNumber,
                        // Its last digits are the ones that tell it apart.
                        valueOverflow = TextOverflow.MiddleEllipsis,
                        last = true,
                        trailing = {
                            Spacer(Modifier.width(8.dp))
                            Icon(painterResource(BubbleIcons.Copy), copy, tint = BubbleColors.Accent, modifier = Modifier.size(16.dp))
                        },
                    )
                }
            }
            if (state.money != null) ThisYear(state.money, onEvent)
            SectionHeader(stringResource(R.string.profile_just_for, state.title), top = 2.dp)
            Group {
                GroupRow(
                    stringResource(R.string.profile_bubble_colour),
                    onClick = { onEvent(ProfileEvent.BubbleColour) },
                    chevron = true,
                    last = state.address == null,
                    trailing = { Box(Modifier.size(16.dp).background(state.bubbleColor ?: BubbleColors.Accent, CircleShape)) },
                )
                // Android keeps a sound for one sender, not for a group.
                if (state.address != null) {
                    GroupRow(
                        stringResource(R.string.profile_sound),
                        onClick = { onEvent(ProfileEvent.Sound) },
                        value = state.sound ?: stringResource(R.string.profile_sound_default),
                        chevron = true,
                        last = true,
                    )
                }
            }
            Group {
                GroupRow(
                    stringResource(R.string.profile_photos_links),
                    onClick = { onEvent(ProfileEvent.PhotosAndLinks) },
                    chevron = true,
                    last = true,
                )
            }
            Group {
                GroupRow(
                    stringResource(if (state.hidden) R.string.profile_unhide else R.string.profile_hide),
                    onClick = { onEvent(ProfileEvent.Hide) },
                    leading = {
                        val icon = if (state.hidden) BubbleIcons.Eye else BubbleIcons.EyeOff
                        Icon(painterResource(icon), null, tint = BubbleColors.TextPrimary, modifier = Modifier.size(16.dp))
                    },
                )
                if (state.address != null) {
                    GroupRow(
                        stringResource(if (state.blocked) R.string.profile_unblock else R.string.profile_block, state.title),
                        onClick = { onEvent(ProfileEvent.Block) },
                        color = BubbleColors.Destructive,
                        leading = { RowGlyph(BubbleIcons.Block) },
                    )
                }
                GroupRow(
                    stringResource(R.string.profile_delete),
                    onClick = { onEvent(ProfileEvent.Delete) },
                    color = BubbleColors.Destructive,
                    leading = { RowGlyph(BubbleIcons.Trash) },
                    last = true,
                )
            }
            // The last row scrolls clear of the navigation bar.
            Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
        }
        when (state.sheet) {
            ProfileSheet.Block -> {
                BlockSheet(
                    value = blockValue,
                    onBlock = { type, value -> onEvent(ProfileEvent.ConfirmBlock(type, value)) },
                    onPickContact = { onEvent(ProfileEvent.PickContact) },
                    onDismiss = { onEvent(ProfileEvent.DismissSheet) },
                )
            }

            ProfileSheet.Delete -> {
                ConfirmSheet(
                    message = pluralStringResource(R.plurals.delete_conversations_message, 1, 1),
                    action = pluralStringResource(R.plurals.delete_conversations_action, 1, 1),
                    onConfirm = { onEvent(ProfileEvent.ConfirmDelete) },
                    onDismiss = { onEvent(ProfileEvent.DismissSheet) },
                )
            }

            null -> {}
        }
    }
}

@Composable
private fun Header(
    state: ProfileUiState,
    avatarModifier: Modifier,
    nameModifier: Modifier,
) {
    // 12dp under the header in the mockup, less the action buttons' 5dp touch margin.
    Column(Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 7.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Avatar(state.title, state.photoUri, 92.dp, avatarModifier)
        Spacer(Modifier.height(8.dp))
        Text(
            state.title,
            style = NameText,
            color = BubbleColors.TextPrimary,
            textAlign = TextAlign.Center,
            modifier = nameModifier.padding(horizontal = 16.dp),
        )
        Text(
            state.detail,
            style = BubbleType.Default.copy(fontSize = 13.sp),
            color = BubbleColors.TextSecondary,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun Actions(
    state: ProfileUiState,
    onEvent: (ProfileEvent) -> Unit,
) {
    // `.acts`: four labelled buttons spread evenly, 20dp from the sides, 14dp above the list.
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 14.dp), horizontalArrangement = Arrangement.SpaceAround) {
        if (state.callNumber != null) Action(BubbleIcons.Call, stringResource(R.string.profile_call)) { onEvent(ProfileEvent.Call) }
        Action(BubbleIcons.Search, stringResource(R.string.profile_search)) { onEvent(ProfileEvent.Search) }
        Action(BubbleIcons.Mute, stringResource(if (state.muted) R.string.profile_unmute else R.string.profile_mute)) {
            onEvent(ProfileEvent.ToggleMute)
        }
        Action(BubbleIcons.Pin, stringResource(if (state.pinned) R.string.profile_unpin else R.string.profile_pin)) {
            onEvent(ProfileEvent.TogglePin)
        }
    }
}

@Composable
private fun Action(
    icon: Int,
    label: String,
    onClick: () -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        // The 48dp touch target leaves 5dp under the 38dp circle: the mockup's 4dp gap plus its 1dp CSS border.
        FloatingCircleButton(icon, label, onClick)
        Text(label, style = ActionText, color = BubbleColors.TextSoft)
    }
}

/** What was sent and received this year, then the newest payments and requests. */
@Composable
private fun ThisYear(
    money: MoneyBetween,
    onEvent: (ProfileEvent) -> Unit,
) {
    val sent = stringResource(R.string.profile_money_sent)
    val received = stringResource(R.string.profile_money_received)
    SectionHeader(stringResource(R.string.profile_this_year), top = 2.dp)
    Group {
        if (money.sent != null) GroupRow(sent, value = money.sent)
        if (money.received != null) GroupRow(received, value = money.received)
        money.lines.forEachIndexed { i, line ->
            val settled =
                line.paid?.let { stringResource(R.string.profile_money_paid, it) } ?: stringResource(R.string.profile_money_unpaid)
            GroupRow(
                when (line.direction) {
                    MoneyDirection.Out -> sent
                    MoneyDirection.In -> received
                    null -> stringResource(R.string.profile_money_asked, line.amount)
                },
                onClick = { onEvent(ProfileEvent.OpenChat(line.threadId)) },
                value = line.amount.takeIf { line.direction != null },
                last = i == money.lines.lastIndex,
                detail = if (line.direction == null) line.date + " · " + settled else line.date,
            )
        }
    }
}

@Composable
private fun RowGlyph(icon: Int) = Icon(painterResource(icon), null, tint = BubbleColors.Destructive, modifier = Modifier.size(16.dp))

package io.github.saif64.bubble.inbox

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.saif64.bubble.R
import io.github.saif64.bubble.data.SwipeAction
import io.github.saif64.bubble.design.BottomSheet
import io.github.saif64.bubble.design.BubbleColors
import io.github.saif64.bubble.design.BubbleIcons
import io.github.saif64.bubble.design.Group
import io.github.saif64.bubble.design.GroupRow
import io.github.saif64.bubble.smart.SmartCategory

/** The chat a long press on the home screen opened its menu for. */
data class ChatMenu(
    val item: ConversationItem,
    val pinned: Boolean,
)

/** Pin, read, mute, select, hide or delete one chat. Pin and read answer with a tick under the finger. */
@Composable
internal fun BoxScope.ChatMenuSheet(
    menu: ChatMenu,
    onEvent: (InboxEvent) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val item = menu.item
    val id = item.threadId
    BottomSheet(onDismiss = { onEvent(InboxEvent.CloseMenu) }, title = item.title) {
        Group(Modifier.padding(horizontal = 12.dp)) {
            Row(stringResource(if (menu.pinned) R.string.profile_unpin else R.string.profile_pin), BubbleIcons.Pin) {
                haptics.performHapticFeedback(if (menu.pinned) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn)
                onEvent(InboxEvent.Act(id, SwipeAction.Pin))
            }
            if (item.unread) {
                Row(stringResource(R.string.inbox_mark_read), BubbleIcons.Delivered) {
                    haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                    onEvent(InboxEvent.Act(id, SwipeAction.Read))
                }
            }
            Row(
                stringResource(if (item.muted) R.string.profile_unmute else R.string.profile_mute),
                if (item.muted) BubbleIcons.Bell else BubbleIcons.Mute,
            ) { onEvent(InboxEvent.Act(id, SwipeAction.Mute)) }
            Row(stringResource(R.string.move_to), BubbleIcons.Move) { onEvent(InboxEvent.AskMove(id)) }
            Row(stringResource(R.string.select_title), BubbleIcons.Check) { onEvent(InboxEvent.LongPress(id)) }
            Row(stringResource(R.string.menu_hide), BubbleIcons.EyeOff) { onEvent(InboxEvent.Hide(id)) }
            Row(stringResource(R.string.select_delete), BubbleIcons.Trash, BubbleColors.Destructive, last = true) {
                onEvent(InboxEvent.Act(id, SwipeAction.Delete))
            }
        }
    }
}

/**
 * v2.4: a sender moves to a tab. Each tab files it under one category: Other as an update, so it shows there and not
 * as an offer. Codes are found text by text, and Unknown isn't a choice: contacts decide who is in it (v2.9).
 */
private val MOVES =
    listOf(
        Triple(R.string.tab_people, BubbleIcons.Users, SmartCategory.People),
        Triple(R.string.tab_money, BubbleIcons.Money, SmartCategory.Money),
        Triple(R.string.tab_deliveries, BubbleIcons.Delivery, SmartCategory.Deliveries),
        Triple(R.string.tab_other, BubbleIcons.Updates, SmartCategory.Updates),
    )

@Composable
internal fun BoxScope.MoveSheet(onEvent: (InboxEvent) -> Unit) {
    BottomSheet(onDismiss = { onEvent(InboxEvent.Dismiss) }, title = stringResource(R.string.move_to)) {
        Group(Modifier.padding(horizontal = 12.dp)) {
            MOVES.forEachIndexed { i, (label, icon, category) ->
                Row(stringResource(label), icon, last = i == MOVES.lastIndex) { onEvent(InboxEvent.Move(category)) }
            }
        }
    }
}

@Composable
private fun Row(
    title: String,
    icon: Int,
    color: Color = BubbleColors.TextPrimary,
    last: Boolean = false,
    onClick: () -> Unit,
) {
    GroupRow(
        title,
        onClick = onClick,
        color = color,
        last = last,
        leading = { Icon(painterResource(icon), null, tint = color, modifier = Modifier.size(18.dp)) },
    )
}

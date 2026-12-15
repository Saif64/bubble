package io.github.saif64.bubble.chat

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.saif64.bubble.R
import io.github.saif64.bubble.design.BubbleColors
import io.github.saif64.bubble.design.BubbleIcons
import io.github.saif64.bubble.design.BubbleType
import io.github.saif64.bubble.design.MessageBubble
import io.github.saif64.bubble.design.Shade
import io.github.saif64.bubble.design.popIn
import io.github.saif64.bubble.design.rememberEntrance
import kotlin.math.roundToInt

/** The long-press menu's message. [code] and [amount] add "Copy code" / "Copy amount" when the smart parser found one. */
data class MessageMenu(
    val id: Long,
    val text: String,
    val outgoing: Boolean,
    val code: String? = null,
    val amount: String? = null,
    val reminded: Boolean = false,
    /** The bar shows the extra reactions instead of the six tapbacks. */
    val moreReactions: Boolean = false,
)

private const val LIFT = 1.04f

/**
 * Screen 2: everything else blurred behind a shade, the message lifted in place, reactions above it and actions
 * below. The group moves up or down only as far as it must to stay on screen.
 */
@Composable
fun BoxScope.MessageMenuOverlay(
    menu: MessageMenu,
    bubble: Rect?,
    onEvent: (ChatEvent) -> Unit,
    onReply: () -> Unit,
) {
    BackHandler { onEvent(ChatEvent.Dismiss) }
    Shade({ onEvent(ChatEvent.Dismiss) }, alpha = 0.6f)
    if (bubble == null) return
    val top = WindowInsets.statusBars
    val bottom = WindowInsets.navigationBars
    // The reactions and the actions spring out of the bubble's own side.
    val entrance = rememberEntrance()
    val side = if (menu.outgoing) 1f else 0f
    Layout(
        content = {
            Box(Modifier.popIn(entrance, TransformOrigin(side, 1f))) { ReactionBar(menu, onEvent) }
            Box(
                Modifier.graphicsLayer(
                    scaleX = LIFT,
                    scaleY = LIFT,
                    transformOrigin = TransformOrigin(if (menu.outgoing) 1f else 0f, 0.5f),
                ),
            ) {
                MessageBubble(menu.text, menu.outgoing)
            }
            Box(Modifier.popIn(entrance, TransformOrigin(side, 0f))) { Actions(menu, onEvent, onReply) }
        },
        modifier = Modifier.matchParentSize(),
    ) { (bar, lifted, actions), constraints ->
        val loose = Constraints(maxWidth = constraints.maxWidth, maxHeight = constraints.maxHeight)
        val barPlaced = bar.measure(loose)
        // Sized so the bubble's own 76% rule gives it exactly the width it had in the thread.
        val liftedPlaced = lifted.measure(Constraints(maxWidth = ((bubble.width - 24.dp.toPx()) / 0.76f).roundToInt().coerceAtLeast(0)))
        val actionsPlaced = actions.measure(loose)
        val gap = 4.dp.roundToPx()
        val grown = (liftedPlaced.height * (LIFT - 1) / 2).roundToInt()
        var barTop = bubble.top.roundToInt() - grown - gap - barPlaced.height
        var menuTop = bubble.top.roundToInt() + liftedPlaced.height + grown + 12.dp.roundToPx()
        val minTop = top.getTop(this) + 8.dp.roundToPx()
        val maxBottom = constraints.maxHeight - bottom.getBottom(this) - 16.dp.roundToPx()
        var shift = (minTop - barTop).coerceAtLeast(0)
        shift -= (menuTop + actionsPlaced.height + shift - maxBottom).coerceAtLeast(0)
        barTop += shift
        menuTop += shift
        layout(constraints.maxWidth, constraints.maxHeight) {
            fun x(width: Int) = if (menu.outgoing) bubble.right.roundToInt() - width else bubble.left.roundToInt()
            barPlaced.place(x(barPlaced.width), barTop)
            liftedPlaced.place(x(liftedPlaced.width), bubble.top.roundToInt() + shift)
            actionsPlaced.place(x(actionsPlaced.width), menuTop)
        }
    }
}

/** `.rbar`: six reactions and a "more" button on a raised pill. */
@Composable
private fun ReactionBar(
    menu: MessageMenu,
    onEvent: (ChatEvent) -> Unit,
) {
    Row(
        Modifier
            .dropShadow(RoundedCornerShape(24.dp), Shadow(radius = 24.dp, color = Color.Black, offset = DpOffset(0.dp, 8.dp), alpha = 0.7f))
            .background(BubbleColors.Surface2, RoundedCornerShape(24.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        val emoji = if (menu.moreReactions) MoreReactions else Tapbacks.keys.toList()
        emoji.forEach { e ->
            Box(Modifier.size(30.dp).clickable(role = Role.Button) { onEvent(ChatEvent.React(e)) }, contentAlignment = Alignment.Center) {
                Text(e, style = BubbleType.Default.copy(fontSize = 20.sp))
            }
        }
        val more = stringResource(R.string.react_more)
        Box(
            Modifier.size(30.dp).clickable(role = Role.Button, onClickLabel = more) {
                onEvent(ChatEvent.MoreReactions)
            },
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(BubbleIcons.React), more, tint = BubbleColors.TextSoft, modifier = Modifier.size(20.dp))
        }
    }
}

/** `.menu`: Reply, Copy, Copy code or amount when found, Forward, Info, Hide, Delete. */
@Composable
private fun Actions(
    menu: MessageMenu,
    onEvent: (ChatEvent) -> Unit,
    onReply: () -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        Modifier
            .width(IntrinsicSize.Max)
            .widthIn(min = 190.dp)
            .dropShadow(shape, Shadow(radius = 30.dp, color = Color.Black, offset = DpOffset(0.dp, 12.dp), alpha = 0.8f))
            .background(BubbleColors.Surface2, shape),
    ) {
        Item(R.string.menu_reply, BubbleIcons.Reply, onClick = onReply)
        Item(R.string.menu_copy, BubbleIcons.Copy) { onEvent(ChatEvent.Copy) }
        if (menu.code != null) Item(R.string.menu_copy_code, BubbleIcons.Key) { onEvent(ChatEvent.CopyCode) }
        if (menu.amount != null) Item(R.string.menu_copy_amount, BubbleIcons.Money) { onEvent(ChatEvent.CopyAmount) }
        if (menu.text.isNotBlank()) Item(R.string.menu_select_text, BubbleIcons.SelectText) { onEvent(ChatEvent.SelectText) }
        Item(if (menu.reminded) R.string.menu_remind_cancel else R.string.menu_remind, BubbleIcons.Bell) { onEvent(ChatEvent.Remind) }
        Item(R.string.menu_forward, BubbleIcons.Forward) { onEvent(ChatEvent.Forward) }
        Item(R.string.menu_info, BubbleIcons.Info) { onEvent(ChatEvent.Info) }
        Item(R.string.menu_hide, BubbleIcons.EyeOff) { onEvent(ChatEvent.Hide) }
        Item(R.string.menu_delete, BubbleIcons.Trash, BubbleColors.Destructive, last = true) { onEvent(ChatEvent.AskDelete) }
    }
}

@Composable
private fun Item(
    label: Int,
    icon: Int,
    color: Color = BubbleColors.TextPrimary,
    last: Boolean = false,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(label), style = BubbleType.Default, color = color, modifier = Modifier.weight(1f))
        Icon(painterResource(icon), null, tint = color, modifier = Modifier.size(18.dp))
    }
    if (!last) HorizontalDivider(thickness = Dp.Hairline, color = BubbleColors.Surface3)
}

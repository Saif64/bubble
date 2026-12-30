package io.github.saif64.bubble.inbox

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import io.github.saif64.bubble.R
import io.github.saif64.bubble.design.BubbleColors
import io.github.saif64.bubble.design.BubbleIcons
import io.github.saif64.bubble.design.BubbleType
import io.github.saif64.bubble.design.Display
import io.github.saif64.bubble.design.pt
import io.github.saif64.bubble.design.ptSp
import io.github.saif64.bubble.design.squashClickable
import io.github.saif64.bubble.design.taka
import io.github.saif64.bubble.smart.CodePurpose
import io.github.saif64.bubble.smartinbox.spacedCode

/** Deep enough for white text on it to pass 4.5:1. */
private val DeleteRed = Color(0xFFC42B22)

/**
 * The ticket's place in the list: it pops in with a new code and folds away when the code ages out or is deleted,
 * on the expressive springs (ADR-009).
 */
@Composable
fun CodeTicketSlot(
    ticket: CodeTicketState?,
    onEvent: (InboxEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Keeps the last ticket on screen while it animates away.
    val last = remember { arrayOfNulls<CodeTicketState>(1) }
    if (ticket != null) last[0] = ticket
    val motion = MaterialTheme.motionScheme
    AnimatedVisibility(
        visible = ticket != null,
        modifier = modifier,
        enter =
            expandVertically(motion.defaultSpatialSpec()) +
                scaleIn(motion.defaultSpatialSpec(), initialScale = 0.85f) +
                fadeIn(motion.defaultEffectsSpec()),
        exit =
            shrinkVertically(motion.defaultSpatialSpec()) +
                scaleOut(motion.defaultSpatialSpec(), targetScale = 0.85f) +
                fadeOut(motion.defaultEffectsSpec()),
    ) {
        last[0]?.let { CodeTicket(it, onEvent) }
    }
}

/** v2's lime ticket: the code, how long it stays, and Copy, which becomes Delete once copied. */
@Composable
private fun CodeTicket(
    ticket: CodeTicketState,
    onEvent: (InboxEvent) -> Unit,
) {
    val ink = BubbleColors.OnHighlight
    val corner = 24.pt
    val notch = 10.pt
    val shape = remember(corner, notch) { TicketShape(corner, notch) }
    Box(Modifier.padding(horizontal = 16.pt, vertical = 8.pt)) {
        Row(
            Modifier
                .fillMaxWidth()
                .squashClickable(
                    Modifier.clip(shape).background(BubbleColors.Highlight),
                    onClickLabel = stringResource(R.string.code_open),
                ) { onEvent(InboxEvent.Open(ticket.threadId)) }
                .padding(horizontal = 20.pt, vertical = 18.pt),
            horizontalArrangement = Arrangement.spacedBy(16.pt),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.code_from, ticket.sender).uppercase(),
                    style = BubbleType.Default.copy(fontSize = 12.ptSp, fontWeight = FontWeight.Bold, letterSpacing = 1.ptSp),
                    color = ink.copy(alpha = 0.8f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    spacedCode(ticket.code),
                    style = BubbleType.Default.copy(fontFamily = Display, fontWeight = FontWeight.ExtraBold, fontFeatureSettings = "tnum"),
                    color = ink,
                    maxLines = 1,
                    softWrap = false,
                    autoSize = TextAutoSize.StepBased(minFontSize = 22.ptSp, maxFontSize = 44.ptSp),
                    modifier = Modifier.padding(top = 6.pt),
                )
                ticket.purpose?.let {
                    Text(
                        purposeText(it),
                        style = BubbleType.Default.copy(fontSize = 14.ptSp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
                        color = ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.pt),
                    )
                }
                Countdown(ticket.remainingMs, Modifier.padding(top = 10.pt))
                val minutes = ((ticket.remainingMs + 59_999) / 60_000).toInt()
                Text(
                    if (ticket.remainingMs < 60_000) {
                        stringResource(R.string.code_under_minute)
                    } else {
                        pluralStringResource(R.plurals.code_minutes_left, minutes, minutes)
                    },
                    style = BubbleType.Default.copy(fontSize = 12.ptSp, fontWeight = FontWeight.SemiBold),
                    color = ink.copy(alpha = 0.8f),
                    modifier = Modifier.padding(top = 6.pt),
                )
            }
            Canvas(Modifier.width(2.pt).height(96.pt)) {
                drawLine(
                    ink.copy(alpha = 0.3f),
                    Offset(size.width / 2, 0f),
                    Offset(size.width / 2, size.height),
                    strokeWidth = size.width,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(size.width * 3, size.width * 3)),
                )
            }
            CopyOrDelete(ticket, onEvent)
        }
    }
}

/** A ticket's outline: rounded corners, and half a circle cut out of each side where it would tear. */
private class TicketShape(
    private val corner: Dp,
    private val notch: Dp,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline =
        with(density) {
            val card = Path().apply { addRoundRect(RoundRect(size.toRect(), CornerRadius(corner.toPx()))) }
            val cuts =
                Path().apply {
                    addOval(Rect(Offset(0f, size.height / 2), notch.toPx()))
                    addOval(Rect(Offset(size.width, size.height / 2), notch.toPx()))
                }
            Outline.Generic(Path.combine(PathOperation.Difference, card, cuts))
        }
}

/** "৳25,000 to Daraz", or the amount alone. */
@Composable
internal fun purposeText(purpose: CodePurpose): String {
    val amount = taka(purpose.amountMinor)
    return purpose.party?.let { stringResource(R.string.code_purpose, amount, it) } ?: amount
}

/** A bar that drains over the code's five minutes. */
@Composable
private fun Countdown(
    remainingMs: Long,
    modifier: Modifier,
) {
    // Not animated between ticks: five minutes of animation would keep the phone drawing every frame.
    val fraction = (remainingMs.toFloat() / FRESH_CODE_MS).coerceIn(0f, 1f)
    Box(
        modifier
            .fillMaxWidth()
            .height(4.pt)
            .clip(CircleShape)
            .background(BubbleColors.OnHighlight.copy(alpha = 0.15f)),
    ) {
        Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().background(BubbleColors.OnHighlight, CircleShape))
    }
}

@Composable
private fun CopyOrDelete(
    ticket: CodeTicketState,
    onEvent: (InboxEvent) -> Unit,
) {
    val motion = MaterialTheme.motionScheme
    val fill by animateColorAsState(if (ticket.copied) DeleteRed else BubbleColors.Ink, motion.defaultEffectsSpec(), label = "fill")
    val content = if (ticket.copied) Color.White else BubbleColors.OnInk
    val label = stringResource(if (ticket.copied) R.string.code_delete else R.string.code_copy)
    Box(
        Modifier
            .size(76.pt)
            .squashClickable(Modifier.clip(CircleShape).background(fill), onClickLabel = label) {
                onEvent(if (ticket.copied) InboxEvent.DeleteCode(ticket.id) else InboxEvent.CopyCode(ticket.id, ticket.code))
            },
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            targetState = ticket.copied,
            transitionSpec = {
                (scaleIn(motion.fastSpatialSpec(), initialScale = 0.4f) + fadeIn(motion.fastEffectsSpec())) togetherWith
                    (scaleOut(motion.fastSpatialSpec(), targetScale = 0.4f) + fadeOut(motion.fastEffectsSpec()))
            },
            label = "copy-delete",
        ) { copied ->
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.pt)) {
                Icon(
                    painterResource(if (copied) BubbleIcons.Trash else BubbleIcons.Copy),
                    null,
                    tint = content,
                    modifier = Modifier.size(20.pt),
                )
                Text(
                    stringResource(if (copied) R.string.code_delete else R.string.code_copy),
                    style = BubbleType.Default.copy(fontSize = 12.ptSp, fontWeight = FontWeight.Bold),
                    color = content,
                )
            }
        }
    }
}

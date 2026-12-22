package io.github.saif64.bubble.inbox

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import io.github.saif64.bubble.R
import io.github.saif64.bubble.Route
import io.github.saif64.bubble.design.BubbleColors
import io.github.saif64.bubble.design.BubbleIcons
import io.github.saif64.bubble.design.BubbleType
import io.github.saif64.bubble.design.ExpressiveShapes
import io.github.saif64.bubble.design.pt
import io.github.saif64.bubble.design.ptSp
import io.github.saif64.bubble.design.squashClickable

/** The pages read out of the money texts (v2.8). The rows are fixed: nothing is read until one is opened. */
@Composable
internal fun MoneyPagesCard(onEvent: (InboxEvent) -> Unit) {
    TitledCard(stringResource(R.string.money_pages_title)) {
        PageRow(BubbleIcons.Bill, R.string.fees_title, R.string.fees_detail) { onEvent(InboxEvent.OpenPage(Route.Fees)) }
        PageRow(BubbleIcons.Updates, R.string.paid_title, R.string.paid_detail) { onEvent(InboxEvent.OpenPage(Route.PaidServices)) }
        PageRow(BubbleIcons.Backup, R.string.file_title, R.string.file_detail) { onEvent(InboxEvent.OpenPage(Route.MoneyFile)) }
    }
}

@Composable
private fun PageRow(
    icon: Int,
    name: Int,
    detail: Int,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .squashClickable(Modifier, onClick = onClick)
            .padding(horizontal = 16.pt, vertical = 8.pt),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.pt),
    ) {
        Box(
            Modifier.size(36.pt).clip(ExpressiveShapes.Clover).background(BubbleColors.ChipFill),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(icon), null, tint = BubbleColors.Accent, modifier = Modifier.size(17.pt))
        }
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(name),
                style = BubbleType.Default.copy(fontSize = 15.ptSp, fontWeight = FontWeight.SemiBold),
                color = BubbleColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                stringResource(detail),
                style = BubbleType.Default.copy(fontSize = 12.ptSp),
                color = BubbleColors.TextTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(painterResource(BubbleIcons.Chevron), null, tint = BubbleColors.TextTertiary, modifier = Modifier.size(16.pt))
    }
}

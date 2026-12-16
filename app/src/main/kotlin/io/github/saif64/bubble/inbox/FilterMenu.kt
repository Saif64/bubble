package io.github.saif64.bubble.inbox

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import io.github.saif64.bubble.R
import io.github.saif64.bubble.data.SmartRepository
import io.github.saif64.bubble.design.BubbleColors
import io.github.saif64.bubble.design.BubbleIcons
import io.github.saif64.bubble.design.BubbleType
import io.github.saif64.bubble.design.Shade
import io.github.saif64.bubble.design.popIn
import io.github.saif64.bubble.design.rememberEntrance
import io.github.saif64.bubble.smart.SmartCategory

/** One line of the filter menu: a smart inbox category and how many chats it holds. */
data class FilterEntry(
    val key: String,
    val count: Int,
)

/** The filter menu's keys: "All", the classifier's categories, "Blocked" (Spam & blocked), "Scheduled" and "Hidden". */
object Filters {
    const val ALL = "All"
    const val SCHEDULED = "Scheduled"
    const val UNREAD = "Unread"
    const val HIDDEN = SmartRepository.HIDDEN

    /** Also names a home section's "See all" filter, which isn't in the menu. */
    fun label(key: String): Int =
        when (key) {
            SmartCategory.People.name -> R.string.filter_people
            SmartCategory.Codes.name -> R.string.filter_codes
            SmartCategory.Money.name -> R.string.filter_money
            SmartCategory.Deliveries.name -> R.string.filter_deliveries
            SmartCategory.Bills.name -> R.string.filter_bills
            SmartCategory.Updates.name -> R.string.filter_updates
            SmartCategory.Promos.name -> R.string.filter_promos
            SmartCategory.Unknown.name -> R.string.filter_unknown
            SmartRepository.BLOCKED -> R.string.filter_blocked
            SCHEDULED -> R.string.filter_scheduled
            HIDDEN -> R.string.filter_hidden
            UNREAD -> R.string.filter_unread
            else -> HomeSection.entries.find { it.filter == key }?.label ?: R.string.filter_all
        }

    fun icon(key: String): Int =
        when (key) {
            SmartCategory.People.name -> BubbleIcons.Users
            SmartCategory.Codes.name -> BubbleIcons.Key
            SmartCategory.Money.name -> BubbleIcons.Money
            SmartCategory.Deliveries.name -> BubbleIcons.Delivery
            SmartCategory.Bills.name -> BubbleIcons.Bill
            SmartCategory.Updates.name -> BubbleIcons.Updates
            SmartCategory.Promos.name -> BubbleIcons.Tag
            SmartCategory.Unknown.name -> BubbleIcons.Unknown
            SmartRepository.BLOCKED -> BubbleIcons.Block
            SCHEDULED -> BubbleIcons.Scheduled
            HIDDEN -> BubbleIcons.Lock
            UNREAD -> BubbleIcons.Unread
            else -> BubbleIcons.Chat
        }
}

/** Screen 6: the smart inbox menu under the filter button; the chosen line is green with a check. */
@Composable
fun BoxScope.FilterMenu(
    entries: List<FilterEntry>,
    selected: String,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
    /** Select and Settings, which the 2.3 header no longer has buttons for, end the menu. */
    extras: List<Pair<String, () -> Unit>> = emptyList(),
) {
    BackHandler(onBack = onDismiss)
    Shade(onDismiss, alpha = 0.5f)
    val shape = RoundedCornerShape(16.dp)
    val entrance = rememberEntrance()
    Column(
        Modifier
            .align(Alignment.TopEnd)
            .windowInsetsPadding(WindowInsets.statusBars)
            // 100dp from the top of the mockup's phone, less its 28dp status bar.
            .padding(top = 72.dp, end = 12.dp)
            // Grows out of the filter button above its right edge.
            .popIn(entrance, TransformOrigin(1f, 0f))
            .width(IntrinsicSize.Max)
            .widthIn(min = 220.dp)
            .dropShadow(shape, Shadow(radius = 30.dp, color = Color.Black, offset = DpOffset(0.dp, 12.dp), alpha = 0.8f))
            .background(BubbleColors.Surface2, shape)
            // Twelve lines don't fit every phone.
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState()),
    ) {
        entries.forEachIndexed { i, entry ->
            val on = entry.key == selected
            val color = if (on) BubbleColors.Accent else BubbleColors.TextPrimary
            Row(
                Modifier.fillMaxWidth().clickable(role = Role.Button) { onPick(entry.key) }.padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painterResource(if (on) BubbleIcons.Check else Filters.icon(entry.key)),
                    null,
                    tint = color,
                    modifier = Modifier.size(16.dp),
                )
                Text(stringResource(Filters.label(entry.key)), style = BubbleType.Default, color = color, modifier = Modifier.weight(1f))
                Text(entry.count.toString(), style = BubbleType.Default, color = BubbleColors.TextSecondary)
            }
            if (i < entries.lastIndex) HorizontalDivider(thickness = Dp.Hairline, color = BubbleColors.Surface3)
        }
        extras.forEach { (label, action) ->
            HorizontalDivider(thickness = Dp.Hairline, color = BubbleColors.Surface3)
            Text(
                label,
                style = BubbleType.Default,
                color = BubbleColors.TextPrimary,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clickable(
                            role = Role.Button,
                            onClick = action,
                        ).padding(horizontal = 40.dp, vertical = 10.dp),
            )
        }
    }
}

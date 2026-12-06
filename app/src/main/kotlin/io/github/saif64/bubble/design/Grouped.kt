package io.github.saif64.bubble.design

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val SectionText = BubbleType.Default.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.4.sp)
private val ValueText = BubbleType.Default.copy(fontSize = 13.sp)

/** A grouped list's header (the mockups' `.sec`): 12sp, semibold, upper case. */
@Composable
fun SectionHeader(
    text: String,
    modifier: Modifier = Modifier,
    top: Dp = 10.dp,
) {
    Text(
        text.uppercase(),
        style = SectionText,
        color = BubbleColors.TextSecondary,
        modifier = modifier.padding(start = 18.dp, end = 18.dp, top = top, bottom = 6.dp),
    )
}

/** A grouped list (`.grp`): 14dp corners on the surface colour, 12dp in from the sides and 12dp below. */
@Composable
fun Group(
    modifier: Modifier = Modifier,
    color: Color = BubbleColors.Surface,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .padding(start = 12.dp, end = 12.dp, bottom = 12.dp)
            .fillMaxWidth()
            .clip(BubbleShapes.Group)
            .background(color),
        content = content,
    )
}

/**
 * One row of a group (`.it`): at least 42dp tall, 12dp padding, 10dp gaps, a hairline under it unless it's the
 * [last] row. [value] is the grey text on the right; [chevron] marks rows that open another page.
 */
@Composable
fun GroupRow(
    title: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    color: Color = BubbleColors.TextPrimary,
    value: String? = null,
    chevron: Boolean = false,
    last: Boolean = false,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    Column(modifier.then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 42.dp).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            leading?.invoke()
            Text(
                title,
                style = BubbleType.Default,
                color = color,
                modifier = Modifier.weight(1f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (value != null) Text(value, style = ValueText, color = BubbleColors.TextSecondary, maxLines = 1)
            trailing?.invoke(this)
            if (chevron) Icon(painterResource(BubbleIcons.Chevron), null, tint = BubbleColors.Muted, modifier = Modifier.size(16.dp))
        }
        if (!last) HorizontalDivider(thickness = Dp.Hairline, color = BubbleColors.Separator)
    }
}

/** A settings icon (`.ic`): white glyph on a 28dp rounded colour square. */
@Composable
fun RowIcon(
    icon: Int,
    color: Color,
) {
    Box(Modifier.size(28.dp).background(color, RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
        Icon(painterResource(icon), null, tint = Color.White, modifier = Modifier.size(16.dp))
    }
}

/** A segmented control (`.seg`): the chosen segment is a lighter pill. */
@Composable
fun Segmented(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    margin: PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
) {
    Row(
        modifier
            .padding(margin)
            .fillMaxWidth()
            .background(BubbleColors.Surface2, RoundedCornerShape(10.dp))
            .padding(2.dp),
    ) {
        options.forEachIndexed { i, option ->
            val on = i == selected
            Text(
                option,
                style =
                    BubbleType.Default.copy(
                        fontSize = 12.sp,
                        fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                        textAlign = TextAlign.Center,
                    ),
                color = if (on) BubbleColors.TextPrimary else BubbleColors.TextSoft,
                modifier =
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (on) BubbleColors.TextTertiary else Color.Transparent)
                        .clickable(role = Role.Tab) { onSelect(i) }
                        .padding(vertical = 6.dp),
            )
        }
    }
}

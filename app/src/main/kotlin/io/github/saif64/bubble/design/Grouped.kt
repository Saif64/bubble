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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.saif64.bubble.R

private val SectionText = BubbleType.Default.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.4.sp)
private val ValueText = BubbleType.Default.copy(fontSize = 13.sp)
private val DetailText = BubbleType.Default.copy(fontSize = 12.sp)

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
 * [last] row. [value] is the grey text on the right, [detail] a grey line under the title; [chevron] marks rows that
 * open another page.
 */
@Composable
fun GroupRow(
    title: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    color: Color = BubbleColors.TextPrimary,
    value: String? = null,
    /** Which part of a [value] too long for the row is left out. */
    valueOverflow: TextOverflow = TextOverflow.Ellipsis,
    chevron: Boolean = false,
    last: Boolean = false,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
    detail: String? = null,
) {
    Column(modifier.then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 42.dp).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            leading?.invoke()
            // With a value, the title is measured first, so large text shortens the value and never breaks the title.
            Column((if (value == null) Modifier.weight(1f) else Modifier).padding(vertical = 8.dp)) {
                Text(title, style = BubbleType.Default, color = color, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (detail != null) {
                    Text(detail, style = DetailText, color = BubbleColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (value != null) {
                Text(
                    value,
                    style = ValueText.copy(textAlign = TextAlign.End),
                    color = BubbleColors.TextSecondary,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = valueOverflow,
                )
            }
            trailing?.invoke(this)
            if (chevron) Icon(painterResource(BubbleIcons.Chevron), null, tint = BubbleColors.Muted, modifier = Modifier.size(16.dp))
        }
        if (!last) HorizontalDivider(thickness = Dp.Hairline, color = BubbleColors.Separator)
    }
}

/** A settings icon (`.ic`): a white glyph on a 28dp rounded colour square, or a dark one where white can't be made out. */
@Composable
fun RowIcon(
    icon: Int,
    color: Color,
) {
    Box(Modifier.size(28.dp).background(color, RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
        Icon(painterResource(icon), null, tint = glyphOn(color), modifier = Modifier.size(16.dp))
    }
}

/** White while it stands out from [fill] by 3:1, what an icon needs; otherwise near black. */
fun glyphOn(fill: Color): Color = if (1.05f / (fill.luminance() + 0.05f) >= 3f) Color.White else Color(0xFF111113)

/** A segmented control (`.seg`): the chosen segment is a solid pill, in the colour of the New button. */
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
                        // One height for every segment, also for one whose words had to shrink.
                        lineHeight = 15.sp,
                    ),
                color = if (on) BubbleColors.OnInk else BubbleColors.TextSoft,
                maxLines = 1,
                softWrap = false,
                // Three choices in large text still fit side by side.
                autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = 12.sp),
                modifier =
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (on) BubbleColors.Ink else Color.Transparent)
                        .clickable(role = Role.Tab) { onSelect(i) }
                        .padding(horizontal = 6.dp, vertical = 6.dp),
            )
        }
    }
}

/** `.tg`: a 42×26 switch, green with the knob on the right when on. */
@Composable
fun Toggle(
    on: Boolean,
    onChange: (Boolean) -> Unit,
    label: String,
) {
    Box(
        Modifier
            .size(42.dp, 26.dp)
            .clip(RoundedCornerShape(13.dp))
            .background(if (on) BubbleColors.Accent else BubbleColors.ToggleOff)
            .toggleable(on, role = Role.Switch, onValueChange = onChange)
            .semantics { contentDescription = label }
            .padding(2.dp),
        contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Box(Modifier.size(22.dp).background(Color.White, CircleShape))
    }
}

/**
 * A settings page (`.bar` with a centred `.t` title): back button, title, then the page. [large] gives the
 * main Settings page its large title instead.
 */
@Composable
fun SettingsPage(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    large: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .fillMaxSize()
            .background(BubbleColors.Background)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .verticalScroll(rememberScrollState()),
    ) {
        PageBar(title.takeUnless { large }, onBack)
        if (large) {
            Text(
                title,
                style = BubbleType.LargeTitle,
                color = BubbleColors.TextPrimary,
                modifier = Modifier.padding(start = 16.dp, top = 4.dp, bottom = 8.dp),
            )
        }
        content()
        Spacer(Modifier.windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom)).height(24.dp))
    }
}

/** The same page for a list that can be long: only what is on screen is made. */
@Composable
fun LazySettingsPage(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    content: LazyListScope.() -> Unit,
) {
    LazyColumn(
        modifier
            .fillMaxSize()
            .background(BubbleColors.Background)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
        contentPadding = PaddingValues(bottom = 24.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()),
    ) {
        item(key = "bar") { PageBar(title, onBack) }
        content()
    }
}

/** The mockup's bar: 10dp down, 39dp tall; the back button's 48dp touch target overflows it. */
@Composable
private fun PageBar(
    title: String?,
    onBack: () -> Unit,
) {
    Box(Modifier.fillMaxWidth().padding(start = 9.dp, end = 14.dp, top = 10.dp).height(39.dp)) {
        FloatingCircleButton(
            BubbleIcons.Back,
            stringResource(R.string.chat_back),
            onBack,
            modifier = Modifier.align(Alignment.CenterStart),
            iconSize = 20.dp,
        )
        if (title != null) {
            Text(
                title,
                style = PageTitle,
                color = BubbleColors.TextPrimary,
                // Clear of the back button, so a long name is cut short instead of running under it.
                modifier = Modifier.align(Alignment.Center).padding(horizontal = 48.dp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** `.note`: small grey help text under a group. */
@Composable
fun Note(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text,
        style = BubbleType.Default.copy(fontSize = 12.sp, lineHeight = 16.8.sp),
        color = BubbleColors.TextSecondary,
        modifier = modifier.padding(start = 26.dp, end = 26.dp, bottom = 12.dp),
    )
}

private val PageTitle = BubbleType.Default.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold)

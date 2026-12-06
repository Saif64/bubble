package io.github.saif64.bubble.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.unit.dp
import io.github.saif64.bubble.R
import io.github.saif64.bubble.data.AppSettings
import io.github.saif64.bubble.data.SwipeAction
import io.github.saif64.bubble.design.Avatar
import io.github.saif64.bubble.design.BubbleColors
import io.github.saif64.bubble.design.BubbleIcons
import io.github.saif64.bubble.design.BubbleType
import io.github.saif64.bubble.design.Group
import io.github.saif64.bubble.design.GroupRow
import io.github.saif64.bubble.design.Note
import io.github.saif64.bubble.design.RowIcon
import io.github.saif64.bubble.design.SectionHeader
import io.github.saif64.bubble.design.Segmented
import io.github.saif64.bubble.design.SettingsPage
import io.github.saif64.bubble.design.Toggle
import io.github.saif64.bubble.inbox.SwipeBlock
import io.github.saif64.bubble.inbox.look

/** The pages under Settings; each is a back-stack route key ("settings/swipe"). */
enum class SettingsPageId(
    val key: String,
) {
    Main(""),
    Appearance("appearance"),
    Notifications("notifications"),
    Swipe("swipe"),
    Reactions("reactions"),
    SendFrom("sendfrom"),
    SmartInbox("smart"),
    Privacy("privacy"),
    Backup("backup"),
}

/** The approved "Settings" screen: a grouped list whose rows open the pages below it. */
@Composable
fun SettingsScreen(
    settings: AppSettings,
    onOpen: (SettingsPageId) -> Unit,
    onDeliveryReports: (Boolean) -> Unit,
    onBack: () -> Unit,
) {
    SettingsPage(stringResource(R.string.settings_title), onBack, large = true) {
        Group {
            GroupRow(
                stringResource(R.string.settings_appearance),
                onClick = { onOpen(SettingsPageId.Appearance) },
                value = stringResource(R.string.settings_appearance_value),
                chevron = true,
                leading = { RowIcon(BubbleIcons.Palette, BubbleColors.Accent) },
            )
            GroupRow(
                stringResource(R.string.settings_notifications),
                onClick = { onOpen(SettingsPageId.Notifications) },
                chevron = true,
                last = true,
                leading = { RowIcon(BubbleIcons.Bell, BubbleColors.Orange) },
            )
        }
        SectionHeader(stringResource(R.string.settings_chats))
        Group {
            GroupRow(
                stringResource(R.string.settings_swipe),
                onClick = { onOpen(SettingsPageId.Swipe) },
                value = listOf(settings.swipeRight, settings.swipeLeft).map { swipeName(it) }.joinToString(" · "),
                chevron = true,
                leading = { RowIcon(BubbleIcons.Swipe, BubbleColors.Blue) },
            )
            GroupRow(
                stringResource(R.string.settings_reactions),
                onClick = { onOpen(SettingsPageId.Reactions) },
                value = stringResource(if (settings.reactionsAsText) R.string.reactions_as_text else R.string.reactions_local_short),
                chevron = true,
                leading = { RowIcon(BubbleIcons.React, BubbleColors.Pink) },
            )
            GroupRow(
                stringResource(R.string.settings_send_from),
                onClick = { onOpen(SettingsPageId.SendFrom) },
                value = stringResource(R.string.settings_send_from_ask),
                chevron = true,
                leading = { RowIcon(BubbleIcons.Sim, BubbleColors.Indigo) },
            )
            val reports = stringResource(R.string.settings_delivery_reports)
            GroupRow(
                reports,
                last = true,
                leading = { RowIcon(BubbleIcons.Delivered, BubbleColors.Teal) },
                trailing = { Toggle(settings.deliveryReports, onDeliveryReports, reports) },
            )
        }
        Group {
            GroupRow(
                stringResource(R.string.settings_smart_inbox),
                onClick = { onOpen(SettingsPageId.SmartInbox) },
                chevron = true,
                leading = { RowIcon(BubbleIcons.Sparkles, BubbleColors.Accent) },
            )
            GroupRow(
                stringResource(R.string.settings_privacy),
                onClick = { onOpen(SettingsPageId.Privacy) },
                chevron = true,
                leading = { RowIcon(BubbleIcons.Lock, BubbleColors.TextTertiary) },
            )
            GroupRow(
                stringResource(R.string.settings_backup),
                onClick = { onOpen(SettingsPageId.Backup) },
                chevron = true,
                last = true,
                leading = { RowIcon(BubbleIcons.Backup, BubbleColors.TextSecondary) },
            )
        }
    }
}

@Composable
private fun swipeName(action: SwipeAction) =
    stringResource(
        when (action) {
            SwipeAction.Pin -> R.string.select_pin
            SwipeAction.Read -> R.string.select_read
            SwipeAction.Mute -> R.string.select_mute
            SwipeAction.Delete -> R.string.select_delete
            SwipeAction.Off -> R.string.swipe_off
        },
    )

/** Screen 16: what swiping a chat does, with a live preview. */
@Composable
fun SwipeSettingsScreen(
    settings: AppSettings,
    onChange: (right: Boolean, SwipeAction) -> Unit,
    onBack: () -> Unit,
) {
    SettingsPage(stringResource(R.string.settings_swipe), onBack) {
        Row(
            Modifier
                .padding(start = 12.dp, end = 12.dp, top = 18.dp, bottom = 14.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(BubbleColors.Surface)
                .height(IntrinsicSize.Min),
        ) {
            settings.swipeRight.look()?.let { SwipeBlock(it, Modifier.width(64.dp).fillMaxHeight()) }
            Row(Modifier.weight(1f).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Avatar(stringResource(R.string.swipe_preview_name), null, 40.dp)
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(
                        stringResource(R.string.swipe_preview_name),
                        style = BubbleType.Default.copy(fontWeight = FontWeight.Bold),
                        color = BubbleColors.TextPrimary,
                    )
                    Text(
                        stringResource(R.string.swipe_preview_text),
                        style = BubbleType.Preview,
                        color = BubbleColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            settings.swipeLeft.look()?.let { SwipeBlock(it, Modifier.width(64.dp).fillMaxHeight()) }
        }
        val right = listOf(SwipeAction.Pin, SwipeAction.Read, SwipeAction.Mute, SwipeAction.Off)
        val left = listOf(SwipeAction.Delete, SwipeAction.Read, SwipeAction.Mute, SwipeAction.Off)
        SectionHeader(stringResource(R.string.swipe_right))
        Segmented(right.map { swipeName(it) }, right.indexOf(settings.swipeRight).coerceAtLeast(0), { onChange(true, right[it]) })
        SectionHeader(stringResource(R.string.swipe_left))
        Segmented(left.map { swipeName(it) }, left.indexOf(settings.swipeLeft).coerceAtLeast(0), { onChange(false, left[it]) })
        Note(stringResource(R.string.swipe_note))
    }
}

/** Reactions: sent as iOS-style text (default) or kept on this phone. */
@Composable
fun ReactionsSettingsScreen(
    asText: Boolean,
    onChange: (Boolean) -> Unit,
    onBack: () -> Unit,
) {
    SettingsPage(stringResource(R.string.settings_reactions), onBack) {
        Spacer(Modifier.height(18.dp))
        Group {
            GroupRow(stringResource(R.string.reactions_as_text), onClick = { onChange(true) }, trailing = { if (asText) Check() })
            GroupRow(
                stringResource(R.string.reactions_local),
                onClick = { onChange(false) },
                last = true,
                trailing = { if (!asText) Check() },
            )
        }
        Note(stringResource(R.string.reactions_note))
    }
}

@Composable
private fun Check() = Icon(painterResource(BubbleIcons.Check), null, tint = BubbleColors.Accent, modifier = Modifier.size(18.dp))

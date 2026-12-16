package io.github.saif64.bubble.settings

import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.saif64.bubble.AppGraph
import io.github.saif64.bubble.R
import io.github.saif64.bubble.data.AppSettings
import io.github.saif64.bubble.data.SwipeAction
import io.github.saif64.bubble.design.BottomSheet
import io.github.saif64.bubble.design.BubbleColors
import io.github.saif64.bubble.design.BubbleIcons
import io.github.saif64.bubble.design.BubbleType
import io.github.saif64.bubble.design.FloatingCircleButton
import io.github.saif64.bubble.design.Group
import io.github.saif64.bubble.design.GroupRow
import io.github.saif64.bubble.design.Note
import io.github.saif64.bubble.design.PrimaryButton
import io.github.saif64.bubble.design.SectionHeader
import io.github.saif64.bubble.design.SettingsPage
import io.github.saif64.bubble.design.Toggle
import io.github.saif64.bubble.design.floatingSurface
import io.github.saif64.bubble.inbox.SwipeRow
import io.github.saif64.bubble.sms.Sim
import kotlin.math.roundToInt

/** Screen 20: tap to edit, long-press and drag to reorder, swipe left to delete. */
@Composable
fun QuickRepliesScreen(
    replies: List<String>,
    onChange: (List<String>) -> Unit,
    onBack: () -> Unit,
) {
    // A local copy, so a drag moves rows at once and is saved when it ends.
    val items = remember(replies) { mutableStateListOf<String>().apply { addAll(replies) } }
    var editing by remember { mutableStateOf<Int?>(null) }
    val save by rememberUpdatedState(onChange)
    Box {
        SettingsPage(stringResource(R.string.quick_replies_title), onBack) {
            Box(Modifier.fillMaxWidth().padding(end = 9.dp, bottom = 8.dp), contentAlignment = Alignment.CenterEnd) {
                FloatingCircleButton(BubbleIcons.Plus, stringResource(R.string.quick_replies_add), { editing = items.size })
            }
            Group {
                items.forEachIndexed { index, reply ->
                    SwipeRow(
                        enabled = true,
                        right = SwipeAction.Off,
                        left = SwipeAction.Delete,
                        onSwipe = { save(items.toList().filterIndexed { i, _ -> i != index }) },
                    ) {
                        GroupRow(
                            reply,
                            onClick = { editing = index },
                            last = index == items.lastIndex,
                            leading = {
                                Icon(
                                    painterResource(BubbleIcons.Grip),
                                    stringResource(R.string.quick_replies_move),
                                    tint = BubbleColors.Muted,
                                    modifier =
                                        Modifier.size(20.dp).pointerInput(replies) {
                                            var from = index
                                            var moved = 0f
                                            detectDragGesturesAfterLongPress(
                                                onDragStart = {
                                                    from = items.indexOf(reply)
                                                    moved = 0f
                                                },
                                                onDragEnd = { save(items.toList()) },
                                            ) { change, amount ->
                                                change.consume()
                                                moved += amount.y
                                                val to = (from + (moved / 42.dp.toPx()).roundToInt()).coerceIn(0, items.lastIndex)
                                                val now = items.indexOf(reply)
                                                if (to != now) items.add(to, items.removeAt(now))
                                            }
                                        },
                                )
                            },
                        )
                    }
                }
            }
            Note(stringResource(R.string.quick_replies_note))
        }
        editing?.let { index ->
            val field = remember(index) { TextFieldState(items.getOrElse(index) { "" }) }
            BottomSheet({ editing = null }, title = stringResource(R.string.quick_replies_one)) {
                Box(
                    Modifier
                        .padding(horizontal = 12.dp)
                        .fillMaxWidth()
                        .floatingSurface(RoundedCornerShape(22.dp))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                ) {
                    BasicTextField(
                        state = field,
                        modifier = Modifier.fillMaxWidth(),
                        textStyle = BubbleType.Default.copy(color = BubbleColors.TextPrimary),
                        lineLimits = TextFieldLineLimits.SingleLine,
                        cursorBrush = SolidColor(BubbleColors.Accent),
                    )
                }
                Spacer(Modifier.height(12.dp))
                PrimaryButton(
                    stringResource(R.string.schedule_save),
                    {
                        val text = field.text.toString().trim()
                        if (text.isNotEmpty()) {
                            val next = items.toMutableList()
                            if (index < next.size) next[index] = text else next += text
                            save(next)
                        }
                        editing = null
                    },
                    Modifier.padding(horizontal = 16.dp),
                )
            }
        }
    }
}

/** A conversation with its own notification settings. */
data class OwnSound(
    val channelId: String,
    val name: String,
)

/** Screen 15. Sound, vibration and pop-up belong to Android on a notification channel, so those open there. */
@Composable
fun NotificationsScreen(
    settings: AppSettings,
    people: List<OwnSound>,
    onSystem: (channelId: String?) -> Unit,
    onChange: ChangeSettings,
    onBack: () -> Unit,
    /** Whether Android lets Bubble draw over other apps, which the text island needs. */
    overlayAllowed: Boolean = false,
    /** The island's switch: turning it on without the permission asks for it first. */
    onIsland: (Boolean) -> Unit = {},
) {
    SettingsPage(stringResource(R.string.settings_notifications), onBack) {
        Spacer(Modifier.height(12.dp))
        Group {
            GroupRow(
                stringResource(R.string.notifications_sound),
                onClick = { onSystem(null) },
                chevron = true,
                last = true,
            )
        }
        SectionHeader(stringResource(R.string.island_settings_header), top = 0.dp)
        Group {
            val island = stringResource(R.string.island_setting)
            val on = settings.island && overlayAllowed
            GroupRow(island, last = !on, trailing = { Toggle(on, onIsland, island) })
            if (on) {
                val whole = stringResource(R.string.island_whole_text)
                GroupRow(
                    whole,
                    last = true,
                    trailing = { Toggle(settings.islandWholeText, { v -> onChange { it.copy(islandWholeText = v) } }, whole) },
                )
            }
        }
        Note(stringResource(R.string.island_settings_note))
        SectionHeader(stringResource(R.string.notifications_smart), top = 0.dp)
        Group {
            val copy = stringResource(R.string.notifications_code_copy)
            GroupRow(copy, trailing = { Toggle(settings.codeCopyButton, { on -> onChange { it.copy(codeCopyButton = on) } }, copy) })
            val promos = stringResource(R.string.notifications_silent_promos)
            GroupRow(promos, trailing = { Toggle(settings.silentPromos, { on -> onChange { it.copy(silentPromos = on) } }, promos) })
            val unknown = stringResource(R.string.notifications_silent_unknown)
            GroupRow(
                unknown,
                last = true,
                trailing = { Toggle(settings.silentUnknown, { on -> onChange { it.copy(silentUnknown = on) } }, unknown) },
            )
        }
        if (people.isNotEmpty()) {
            SectionHeader(stringResource(R.string.notifications_people), top = 0.dp)
            Group {
                people.forEachIndexed { i, person ->
                    GroupRow(person.name, onClick = { onSystem(person.channelId) }, chevron = true, last = i == people.lastIndex)
                }
            }
        }
        Note(stringResource(R.string.notifications_note))
    }
}

@Composable
fun NotificationsRoute(
    graph: AppGraph,
    settings: AppSettings,
    change: ChangeSettings,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    var people by remember { mutableStateOf(emptyList<OwnSound>()) }
    var overlay by remember { mutableStateOf(canShowIsland(context)) }
    var asking by rememberSaveable { mutableStateOf(false) }
    // Sent to Android's "Display over other apps": coming back with it allowed turns the island on.
    var waiting by rememberSaveable { mutableStateOf(false) }
    // Re-read on return from Android's settings, where a conversation gets its own channel.
    LifecycleResumeEffect(Unit) {
        people = ownSounds(context)
        overlay = canShowIsland(context)
        if (waiting && overlay) change { it.copy(island = true) }
        waiting = false
        onPauseOrDispose { }
    }
    Box(Modifier.fillMaxSize()) {
        NotificationsScreen(
            settings,
            people,
            { openSystem(context, it) },
            change,
            onBack,
            overlayAllowed = overlay,
            onIsland = { on ->
                if (!on) {
                    change { it.copy(island = false) }
                } else if (overlay) {
                    change { it.copy(island = true) }
                } else {
                    asking = true
                }
            },
        )
        if (asking) {
            IslandOptInSheet(
                onAllow = {
                    asking = false
                    waiting = true
                    openOverlaySettings(context)
                },
                onKeep = { asking = false },
            )
        }
    }
}

private fun ownSounds(context: Context): List<OwnSound> {
    // A conversation channel is named like its parent; the person's name is on their conversation shortcut.
    val names =
        ShortcutManagerCompat
            .getShortcuts(context, ShortcutManagerCompat.FLAG_MATCH_CACHED or ShortcutManagerCompat.FLAG_MATCH_DYNAMIC)
            .associate { it.id to it.shortLabel.toString() }
    return context
        .getSystemService(NotificationManager::class.java)
        .notificationChannels
        .mapNotNull { channel -> channel.conversationId?.let { OwnSound(it, names[it] ?: channel.name.toString()) } }
}

/** The app's notification page, or one conversation's. */
private fun openSystem(
    context: Context,
    conversationId: String?,
) {
    val intent =
        if (conversationId == null) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        } else {
            Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_CHANNEL_ID, "messages")
                .putExtra(Settings.EXTRA_CONVERSATION_ID, conversationId)
        }
    try {
        context.startActivity(intent.putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
    } catch (e: ActivityNotFoundException) {
        // No settings page for it on this phone.
    }
}

/** "Send from": follow the conversation, or always one SIM. */
@Composable
fun SendFromScreen(
    selected: Int,
    sims: List<Sim>,
    onSelect: (Int) -> Unit,
    onBack: () -> Unit,
) {
    SettingsPage(stringResource(R.string.settings_send_from), onBack) {
        Spacer(Modifier.height(12.dp))
        Group {
            Choice(stringResource(R.string.send_from_follow), selected < 0, last = sims.isEmpty()) { onSelect(-1) }
            sims.forEachIndexed { i, sim -> Choice(sim.label, selected == sim.subId, last = i == sims.lastIndex) { onSelect(sim.subId) } }
        }
        Note(stringResource(R.string.send_from_note))
    }
}

@Composable
private fun Choice(
    name: String,
    on: Boolean,
    last: Boolean,
    onClick: () -> Unit,
) {
    GroupRow(
        name,
        onClick = onClick,
        last = last,
        trailing = {
            if (on) {
                Icon(painterResource(BubbleIcons.Check), null, tint = BubbleColors.Accent, modifier = Modifier.size(18.dp))
            } else {
                Text("", style = BubbleType.Default)
            }
        },
    )
}

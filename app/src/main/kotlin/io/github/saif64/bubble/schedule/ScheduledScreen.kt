package io.github.saif64.bubble.schedule

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.saif64.bubble.AppGraph
import io.github.saif64.bubble.R
import io.github.saif64.bubble.data.Repeat
import io.github.saif64.bubble.data.ScheduleStatus
import io.github.saif64.bubble.data.SwipeAction
import io.github.saif64.bubble.design.BubbleColors
import io.github.saif64.bubble.design.BubbleIcons
import io.github.saif64.bubble.design.BubbleShapes
import io.github.saif64.bubble.design.BubbleType
import io.github.saif64.bubble.design.ConfirmSheet
import io.github.saif64.bubble.design.EmptyState
import io.github.saif64.bubble.design.FloatingCircleButton
import io.github.saif64.bubble.design.Note
import io.github.saif64.bubble.inbox.SwipeRow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** One card of screen 14. */
data class ScheduledItem(
    val id: Long,
    val name: String,
    val time: String,
    val body: String,
    val sendAt: Long,
    val repeat: Repeat = Repeat.None,
    val failed: Boolean = false,
)

private val NameText = BubbleType.Default.copy(fontWeight = FontWeight.Bold)
private val TimeText = BubbleType.Default.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold)
private val BodyText = BubbleType.Default.copy(fontSize = 13.sp)

/** Screen 14: every text waiting to go out. [items] is null while loading. */
@Composable
fun ScheduledScreen(
    items: List<ScheduledItem>?,
    onEdit: (ScheduledItem) -> Unit,
    onCancel: (ScheduledItem) -> Unit,
    onBack: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxSize()
            .background(BubbleColors.Background)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
    ) {
        Box(Modifier.fillMaxWidth().padding(start = 9.dp, top = 10.dp).height(39.dp)) {
            FloatingCircleButton(BubbleIcons.Back, stringResource(R.string.chat_back), onBack, iconSize = 20.dp)
        }
        Text(
            stringResource(R.string.schedule_list_title),
            style = BubbleType.LargeTitle,
            color = BubbleColors.TextPrimary,
            modifier = Modifier.padding(start = 16.dp, top = 4.dp, bottom = 8.dp),
        )
        if (items != null && items.isEmpty()) {
            EmptyState(
                BubbleIcons.Scheduled,
                stringResource(R.string.schedule_empty_title),
                stringResource(R.string.schedule_empty_body),
            )
            return@Column
        }
        LazyColumn(Modifier.fillMaxSize()) {
            items(items.orEmpty(), key = { it.id }) { item ->
                SwipeRow(enabled = true, right = SwipeAction.Off, left = SwipeAction.Delete, onSwipe = { onCancel(item) }) {
                    Card(item, onEdit)
                }
            }
            if (items != null) item(key = "note") { Note(stringResource(R.string.schedule_list_note)) }
        }
    }
}

@Composable
private fun Card(
    item: ScheduledItem,
    onEdit: (ScheduledItem) -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(BubbleColors.Background)
            .padding(start = 12.dp, end = 12.dp, bottom = 10.dp)
            .clip(BubbleShapes.Card)
            .background(BubbleColors.Surface)
            .clickable { onEdit(item) }
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                item.name,
                style = NameText,
                color = BubbleColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            val color = if (item.failed) BubbleColors.Destructive else BubbleColors.Accent
            Icon(painterResource(BubbleIcons.Clock), null, tint = color, modifier = Modifier.size(12.dp))
            Text(item.time, style = TimeText, color = color)
        }
        Text(item.body, style = BodyText, color = BubbleColors.TextSecondary, modifier = Modifier.padding(top = 4.dp))
    }
}

/** Connects screen 14 to the scheduler: tap edits, swipe left asks before cancelling. */
@Composable
fun ScheduledRoute(
    graph: AppGraph,
    onBack: () -> Unit,
) {
    val words = rememberScheduleWords()
    val notSent = stringResource(R.string.schedule_not_sent)
    val items by produceState<List<ScheduledItem>?>(null) {
        graph.scheduler
            .waiting()
            .map { list ->
                list.map { m ->
                    val failed = m.status == ScheduleStatus.Failed
                    ScheduledItem(
                        id = m.id,
                        name = graph.contacts.find(m.recipients).name ?: m.recipients,
                        time = if (failed) notSent else scheduleLabel(m.sendAt, m.repeat, words),
                        body = m.body,
                        sendAt = m.sendAt,
                        repeat = m.repeat,
                        failed = failed,
                    )
                }
            }.flowOn(graph.io)
            .collect { value = it }
    }
    var editing by remember { mutableStateOf<SendLater?>(null) }
    var cancelling by remember { mutableStateOf<Long?>(null) }

    // The app scope, so leaving the screen can't drop a change half done.
    fun cancel(id: Long) {
        graph.scope.launch { graph.scheduler.get(id)?.let { graph.scheduler.cancel(it) } }
    }
    Box(Modifier.fillMaxSize()) {
        ScheduledScreen(
            items,
            onEdit = { editing = SendLater(it.sendAt, it.repeat, it.id) },
            onCancel = { cancelling = it.id },
            onBack = onBack,
        )
        editing?.let { chosen ->
            SendLaterOverlay(
                chosen,
                onChange = { editing = it },
                onSave = { later ->
                    graph.scope.launch {
                        val m = later.editing?.let { graph.scheduler.get(it) } ?: return@launch
                        graph.scheduler.update(m.copy(sendAt = later.sendAt ?: m.sendAt, repeat = later.repeat))
                    }
                },
                onSendNow = { id -> graph.scope.launch { graph.scheduler.sendNow(id) } },
                onDelete = ::cancel,
            )
        }
        cancelling?.let { id ->
            ConfirmSheet(
                stringResource(R.string.schedule_delete_message),
                stringResource(R.string.schedule_delete_action),
                onConfirm = {
                    cancel(id)
                    cancelling = null
                },
                onDismiss = { cancelling = null },
            )
        }
    }
}

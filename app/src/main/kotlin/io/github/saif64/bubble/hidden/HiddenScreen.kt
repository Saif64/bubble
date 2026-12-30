package io.github.saif64.bubble.hidden

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.saif64.bubble.AppGraph
import io.github.saif64.bubble.R
import io.github.saif64.bubble.data.Conversation
import io.github.saif64.bubble.data.Message
import io.github.saif64.bubble.design.Avatar
import io.github.saif64.bubble.design.BubbleColors
import io.github.saif64.bubble.design.BubbleIcons
import io.github.saif64.bubble.design.BubbleType
import io.github.saif64.bubble.design.EmptyState
import io.github.saif64.bubble.design.Group
import io.github.saif64.bubble.design.Note
import io.github.saif64.bubble.design.SectionHeader
import io.github.saif64.bubble.design.SettingsPage
import io.github.saif64.bubble.design.listTime
import io.github.saif64.bubble.sms.mms.MmsService
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch

/** One line of the Hidden page: a chat, or a single message with its whole text. */
data class HiddenRow(
    val key: String,
    val title: String,
    val photoUri: String?,
    val text: String,
    val time: String,
)

data class HiddenUiState(
    val chats: List<HiddenRow> = emptyList(),
    val messages: List<HiddenRow> = emptyList(),
)

/** Everything hidden, each with a way back. [state] is null while loading. */
@Composable
fun HiddenScreen(
    state: HiddenUiState?,
    onOpen: (HiddenRow) -> Unit,
    onUnhide: (HiddenRow) -> Unit,
    onBack: () -> Unit,
) {
    SettingsPage(stringResource(R.string.filter_hidden), onBack, large = true) {
        if (state == null) return@SettingsPage
        if (state.chats.isEmpty() && state.messages.isEmpty()) {
            EmptyState(BubbleIcons.EyeOff, stringResource(R.string.hidden_empty_title), stringResource(R.string.hidden_empty_body))
            return@SettingsPage
        }
        if (state.chats.isNotEmpty()) {
            SectionHeader(stringResource(R.string.hidden_chats))
            Rows(state.chats, lines = 1, onOpen, onUnhide)
        }
        if (state.messages.isNotEmpty()) {
            SectionHeader(stringResource(R.string.hidden_messages))
            Rows(state.messages, lines = Int.MAX_VALUE, onOpen = null, onUnhide)
        }
        Note(stringResource(R.string.hidden_note))
    }
}

@Composable
private fun Rows(
    rows: List<HiddenRow>,
    lines: Int,
    onOpen: ((HiddenRow) -> Unit)?,
    onUnhide: (HiddenRow) -> Unit,
) = Group {
    rows.forEachIndexed { i, row ->
        Row(
            Modifier
                .fillMaxWidth()
                .then(if (onOpen == null) Modifier else Modifier.clickable(role = Role.Button) { onOpen(row) })
                .padding(start = 12.dp, top = 10.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Avatar(row.title, row.photoUri, 36.dp)
            Column(Modifier.weight(1f)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        row.title,
                        style = BubbleType.Default.copy(fontWeight = FontWeight.Bold),
                        color = BubbleColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text(row.time, style = BubbleType.Default.copy(fontSize = 12.sp), color = BubbleColors.TextSecondary)
                }
                Text(
                    row.text,
                    style = BubbleType.Preview,
                    color = BubbleColors.TextSecondary,
                    maxLines = lines,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            val unhide = stringResource(R.string.hidden_unhide, row.title)
            Icon(
                painterResource(BubbleIcons.Eye),
                unhide,
                tint = BubbleColors.Accent,
                modifier =
                    Modifier
                        .clickable(role = Role.Button, onClickLabel = unhide) { onUnhide(row) }
                        .padding(14.dp)
                        .size(20.dp),
            )
        }
        if (i != rows.lastIndex) HorizontalDivider(thickness = Dp.Hairline, color = BubbleColors.Separator)
    }
}

/** What is hidden now, newest first, with what each row stands for. */
private class Loaded(
    val chats: List<Conversation>,
    val messages: List<HiddenMessage>,
)

private class HiddenMessage(
    val message: Message,
    val chat: Conversation?,
    val name: String,
)

@Composable
fun HiddenRoute(
    graph: AppGraph,
    onOpen: (threadId: Long) -> Unit,
    onBack: () -> Unit,
) {
    val yesterday = stringResource(R.string.time_yesterday)
    val loaded by produceState<Loaded?>(null) {
        graph.hidden.prune(graph.messages)
        combine(graph.conversations.conversations(), graph.hidden.items()) { chats, marks ->
            val threads = chats.flatMap { c -> c.threadIds.map { it to c } }.toMap()
            val messages =
                graph.messages
                    .byIds(marks.messages.keys)
                    .filter(marks::hidesAlone)
                    .sortedByDescending { it.date }

            // Contacts are asked here, off the main thread.
            fun named(m: Message): HiddenMessage {
                val chat = threads[m.threadId]
                return HiddenMessage(m, chat, chat?.title ?: graph.contacts.find(m.address).name ?: m.address)
            }
            Loaded(chats.filter { it.hidden }, messages.map(::named))
        }.flowOn(graph.io).collect { value = it }
    }
    HiddenScreen(
        loaded?.let { all ->
            HiddenUiState(
                all.chats.map { HiddenRow("c${it.threadId}", it.title, it.photoUri, it.snippet, listTime(it.date, yesterday = yesterday)) },
                all.messages.map {
                    val m = it.message
                    HiddenRow(
                        "m${m.id}",
                        it.name,
                        it.chat?.photoUri,
                        m.body.ifEmpty { MmsService.PHOTO },
                        listTime(m.date, yesterday = yesterday),
                    )
                },
            )
        },
        onOpen = { row -> loaded?.chats?.find { "c${it.threadId}" == row.key }?.let { onOpen(it.threadId) } },
        // On the app's scope, so leaving the page can't stop it half done.
        onUnhide = { row ->
            loaded?.chats?.find { "c${it.threadId}" == row.key }?.let { graph.scope.launch { graph.hidden.unhide(it) } }
            loaded?.messages?.find { "m${it.message.id}" == row.key }?.let { graph.scope.launch { graph.hidden.unhide(it.message) } }
        },
        onBack = onBack,
    )
}

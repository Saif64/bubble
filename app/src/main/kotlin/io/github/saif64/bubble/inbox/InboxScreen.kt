package io.github.saif64.bubble.inbox

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.saif64.bubble.R
import io.github.saif64.bubble.design.Avatar
import io.github.saif64.bubble.design.BubbleColors
import io.github.saif64.bubble.design.BubbleIcons
import io.github.saif64.bubble.design.BubbleType
import io.github.saif64.bubble.design.FloatingCircleButton
import io.github.saif64.bubble.design.FloatingPill

/** One inbox row, already formatted for display (keeps the screen stateless and screenshot-stable). */
data class ConversationItem(
    val threadId: Long,
    val title: String,
    val snippet: String,
    val time: String,
    val unread: Boolean,
    val photoUri: String? = null,
)

data class InboxUiState(
    val pinned: List<ConversationItem> = emptyList(),
    val conversations: List<ConversationItem> = emptyList(),
    val loading: Boolean = true,
)

sealed interface InboxEvent {
    data class Open(
        val threadId: Long,
    ) : InboxEvent

    data object NewMessage : InboxEvent

    data object Search : InboxEvent

    data object Filter : InboxEvent

    data object Edit : InboxEvent
}

/** The approved "Inbox" screen in `design/screens.html`. */
@Composable
fun InboxScreen(
    state: InboxUiState,
    onEvent: (InboxEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Box(modifier.fillMaxSize().background(BubbleColors.Background)) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding =
                PaddingValues(
                    top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding(),
                    bottom = bottomInset + 96.dp,
                ),
        ) {
            item(key = "bar") { TopBar(onEvent) }
            item(key = "title") {
                Text(
                    stringResource(R.string.inbox_title),
                    style = BubbleType.LargeTitle,
                    color = BubbleColors.TextPrimary,
                    modifier = Modifier.padding(start = 16.dp, top = 4.dp, bottom = 8.dp),
                )
            }
            if (state.pinned.isNotEmpty()) item(key = "pinned") { PinnedGrid(state.pinned, onEvent) }
            items(state.conversations, key = { it.threadId }) { ConversationRow(it, onEvent) }
            if (!state.loading && state.conversations.isEmpty() && state.pinned.isEmpty()) {
                item(key = "empty") { EmptyInbox(onEvent) }
            }
        }
        BottomBar(onEvent, Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
private fun TopBar(onEvent: (InboxEvent) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 9.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FloatingPill(onClick = { onEvent(InboxEvent.Edit) }) {
            Text(stringResource(R.string.inbox_edit), color = BubbleColors.Accent, style = BubbleType.RowName)
        }
        FloatingCircleButton(BubbleIcons.Filter, stringResource(R.string.inbox_filter), { onEvent(InboxEvent.Filter) })
    }
}

@Composable
private fun PinnedGrid(
    pinned: List<ConversationItem>,
    onEvent: (InboxEvent) -> Unit,
) {
    Column(Modifier.padding(horizontal = 10.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        pinned.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { item ->
                    Column(
                        modifier = Modifier.weight(1f).clickable { onEvent(InboxEvent.Open(item.threadId)) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box {
                            Avatar(item.title, item.photoUri, 68.dp)
                            if (item.unread) {
                                Box(
                                    Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(2.dp)
                                        .size(13.dp)
                                        .border(2.dp, BubbleColors.Background, CircleShape)
                                        .background(BubbleColors.Accent, CircleShape),
                                )
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            item.title,
                            style = BubbleType.Meta,
                            color = BubbleColors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun ConversationRow(
    item: ConversationItem,
    onEvent: (InboxEvent) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable { onEvent(InboxEvent.Open(item.threadId)) }.padding(start = 14.dp, top = 8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Avatar(item.title, item.photoUri, 40.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(Modifier.padding(end = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                if (item.unread) {
                    Box(Modifier.size(8.dp).background(BubbleColors.Accent, CircleShape))
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    item.title,
                    style = BubbleType.RowName,
                    color = BubbleColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(item.time, style = BubbleType.Meta, color = BubbleColors.TextSecondary)
            }
            Text(
                item.snippet,
                style = BubbleType.Preview,
                color = BubbleColors.TextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(end = 14.dp, bottom = 8.dp),
            )
            HorizontalDivider(thickness = 0.5.dp, color = BubbleColors.Separator)
        }
    }
}

@Composable
private fun EmptyInbox(onEvent: (InboxEvent) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 110.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        FloatingCircleButton(BubbleIcons.Chat, stringResource(R.string.inbox_compose), {
            onEvent(InboxEvent.NewMessage)
        }, size = 84.dp, iconSize = 38.dp)
        Spacer(Modifier.height(16.dp))
        Text(
            stringResource(R.string.inbox_empty_title),
            color = BubbleColors.TextPrimary,
            style = BubbleType.RowName.copy(fontWeight = FontWeight.Bold),
        )
        Spacer(Modifier.height(4.dp))
        Text(stringResource(R.string.inbox_empty_body), color = BubbleColors.TextSecondary, style = BubbleType.Preview)
        Spacer(Modifier.height(18.dp))
        Row(
            modifier =
                Modifier
                    .height(42.dp)
                    .background(BubbleColors.Accent, RoundedCornerShape(21.dp))
                    .clickable { onEvent(InboxEvent.NewMessage) }
                    .padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(painterResource(BubbleIcons.Compose), null, tint = BubbleColors.OnAccent, modifier = Modifier.size(16.dp))
            Text(stringResource(R.string.inbox_compose), color = BubbleColors.OnAccent, fontWeight = FontWeight.ExtraBold)
        }
    }
}

@Composable
private fun BottomBar(
    onEvent: (InboxEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier.fillMaxWidth()) {
        Box(
            Modifier
                .matchParentSize()
                .background(Brush.verticalGradient(0f to Color.Transparent, 0.6f to BubbleColors.Background)),
        )
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                    .padding(start = 14.dp, end = 9.dp, top = 40.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            FloatingPill(onClick = { onEvent(InboxEvent.Search) }, height = 48.dp, modifier = Modifier.weight(1f)) {
                Icon(painterResource(BubbleIcons.Search), null, tint = BubbleColors.TextSecondary, modifier = Modifier.size(18.dp))
                Text(stringResource(R.string.inbox_search), color = BubbleColors.TextSecondary, modifier = Modifier.weight(1f))
                Icon(painterResource(BubbleIcons.Mic), null, tint = BubbleColors.TextSecondary, modifier = Modifier.size(18.dp))
            }
            FloatingCircleButton(BubbleIcons.Compose, stringResource(R.string.inbox_compose), {
                onEvent(InboxEvent.NewMessage)
            }, size = 48.dp, iconSize = 20.dp)
        }
    }
}

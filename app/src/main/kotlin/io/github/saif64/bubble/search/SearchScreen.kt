package io.github.saif64.bubble.search

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.saif64.bubble.R
import io.github.saif64.bubble.design.Avatar
import io.github.saif64.bubble.design.BubbleColors
import io.github.saif64.bubble.design.BubbleIcons
import io.github.saif64.bubble.design.BubbleType
import io.github.saif64.bubble.design.FloatingCircleButton
import io.github.saif64.bubble.design.FloatingPill
import io.github.saif64.bubble.design.SectionHeader
import io.github.saif64.bubble.design.floatingSurface

/** One search result: a chat whose name or number matches, or a message whose text does ([match] in [text]). */
data class SearchHit(
    val threadId: Long,
    val key: String,
    val title: String,
    val time: String,
    val text: String,
    val match: IntRange? = null,
    val photoUri: String? = null,
)

data class SearchUiState(
    val chats: List<SearchHit> = emptyList(),
    val messages: List<SearchHit> = emptyList(),
    /** What was searched for; blank before typing. */
    val searched: String = "",
)

/** Screen 10: the search pill moves to the top; results update as you type, matches in bold white. */
@Composable
fun SearchScreen(
    state: SearchUiState,
    query: TextFieldState,
    onOpen: (threadId: Long) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    focus: FocusRequester = FocusRequester(),
    fieldModifier: Modifier = Modifier,
) {
    Column(
        modifier
            .fillMaxSize()
            .background(BubbleColors.Background)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .imePadding(),
    ) {
        // 42dp tall like the field; the Cancel pill's 48dp touch target overflows it.
        Row(
            Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 6.dp).height(42.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                fieldModifier
                    .weight(1f)
                    .height(42.dp)
                    .floatingSurface(RoundedCornerShape(21.dp))
                    .padding(start = 14.dp, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(painterResource(BubbleIcons.Search), null, tint = BubbleColors.TextSecondary, modifier = Modifier.size(16.dp))
                BasicTextField(
                    state = query,
                    modifier = Modifier.weight(1f).focusRequester(focus),
                    textStyle = BubbleType.Default.copy(color = BubbleColors.TextPrimary),
                    lineLimits = TextFieldLineLimits.SingleLine,
                    cursorBrush = SolidColor(BubbleColors.Accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                )
            }
            Spacer(Modifier.width(8.dp))
            FloatingPill(onClick = onCancel) {
                Text(
                    stringResource(R.string.action_cancel),
                    style = BubbleType.Default.copy(fontWeight = FontWeight.SemiBold),
                    color = BubbleColors.Accent,
                )
            }
        }
        if (state.searched.isNotBlank() && state.chats.isEmpty() && state.messages.isEmpty()) {
            NoResults(state.searched)
        } else {
            LazyColumn(Modifier.fillMaxSize()) {
                if (state.chats.isNotEmpty()) {
                    item(key = "chats") { SectionHeader(stringResource(R.string.search_chats, state.chats.size)) }
                    items(state.chats, key = { it.key }) { Result(it, onOpen) }
                }
                if (state.messages.isNotEmpty()) {
                    item(key = "messages") { SectionHeader(stringResource(R.string.search_messages, state.messages.size)) }
                    items(state.messages, key = { it.key }) { Result(it, onOpen) }
                }
            }
        }
    }
}

/** An inbox-style row (`.row`): the match in the preview is bold white. */
@Composable
private fun Result(
    hit: SearchHit,
    onOpen: (Long) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().clickable { onOpen(hit.threadId) }.padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Avatar(hit.title, hit.photoUri, 40.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row {
                Text(
                    hit.title,
                    style = BubbleType.RowName,
                    color = BubbleColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(hit.time, style = BubbleType.Meta, color = BubbleColors.TextSecondary)
            }
            Text(
                highlight(hit.text, hit.match),
                style = BubbleType.Preview,
                color = BubbleColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(bottom = 8.dp),
            )
            HorizontalDivider(thickness = Dp.Hairline, color = BubbleColors.Separator)
        }
    }
}

@Composable
private fun highlight(
    text: String,
    match: IntRange?,
): AnnotatedString =
    buildAnnotatedString {
        append(text)
        if (match != null) addStyle(SpanStyle(color = BubbleColors.TextPrimary, fontWeight = FontWeight.Bold), match.first, match.last + 1)
    }

/** Screen 28's layout for an empty search: "No results for “…”". */
@Composable
private fun NoResults(query: String) {
    Column(Modifier.fillMaxWidth().padding(top = 110.dp, start = 24.dp, end = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        FloatingCircleButton(BubbleIcons.Search, stringResource(R.string.inbox_search), {}, size = 84.dp, iconSize = 38.dp)
        Spacer(Modifier.height(16.dp))
        Text(
            stringResource(R.string.search_empty_title),
            style = BubbleType.Default.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold),
            color = BubbleColors.TextPrimary,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            stringResource(R.string.search_empty_body, query),
            style = BubbleType.Default.copy(fontSize = 13.sp, textAlign = TextAlign.Center),
            color = BubbleColors.TextSecondary,
        )
    }
}

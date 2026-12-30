package io.github.saif64.bubble.profile

import android.content.ActivityNotFoundException
import android.content.Intent
import android.util.Patterns
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import io.github.saif64.bubble.AppGraph
import io.github.saif64.bubble.R
import io.github.saif64.bubble.design.BubbleColors
import io.github.saif64.bubble.design.BubbleIcons
import io.github.saif64.bubble.design.Group
import io.github.saif64.bubble.design.GroupRow
import io.github.saif64.bubble.design.LazySettingsPage
import io.github.saif64.bubble.design.PhotoViewer
import io.github.saif64.bubble.design.RowIcon
import io.github.saif64.bubble.design.SectionHeader
import io.github.saif64.bubble.design.Segmented
import io.github.saif64.bubble.design.UriImage
import kotlinx.coroutines.withContext

/** A chat's photos and web links, newest first. */
data class Media(
    val title: String = "",
    val photos: List<String> = emptyList(),
    val links: List<String> = emptyList(),
)

/** Every web address written in [texts], newest text first, without repeats. */
fun linksIn(texts: List<String>): List<String> =
    texts
        .asReversed()
        .flatMap { text ->
            val matcher = Patterns.WEB_URL.matcher(text)
            buildList {
                while (matcher.find()) {
                    // "someone@example.com" is an address, not a link.
                    if (matcher.start() == 0 || text[matcher.start() - 1] != '@') add(matcher.group())
                }
            }
        }.distinct()

/** Screen 21. */
@Composable
fun MediaScreen(
    media: Media,
    onPhoto: (String) -> Unit,
    onLink: (String) -> Unit,
    onBack: () -> Unit,
) {
    var tab by remember { mutableStateOf(0) }
    LazySettingsPage(media.title, onBack) {
        item(key = "tabs") {
            Segmented(
                listOf(
                    stringResource(R.string.media_photos, media.photos.size),
                    stringResource(R.string.media_links, media.links.size),
                ),
                tab,
                { tab = it },
            )
            Spacer(Modifier.padding(top = 2.dp))
        }
        if (tab == 0) items(media.photos.chunked(3)) { row -> PhotoRow(row, onPhoto) }
        // The mockup lists the links under the photos too.
        if (media.links.isNotEmpty()) {
            if (tab == 0) item(key = "links") { SectionHeader(stringResource(R.string.media_links_header), top = 14.dp) }
            itemsIndexed(media.links, key = { _, link -> link }) { i, link ->
                // One group, drawn a row at a time: only its first and last rows have round corners.
                val top = if (i == 0) GROUP_CORNER else 0.dp
                val bottom = if (i == media.links.lastIndex) GROUP_CORNER else 0.dp
                GroupRow(
                    link,
                    Modifier
                        .padding(horizontal = 12.dp)
                        .clip(RoundedCornerShape(top, top, bottom, bottom))
                        .background(BubbleColors.Surface),
                    onClick = { onLink(link) },
                    last = i == media.links.lastIndex,
                    leading = { RowIcon(BubbleIcons.Link, BubbleColors.TextTertiary) },
                )
            }
        }
    }
}

/** The corners of [io.github.saif64.bubble.design.BubbleShapes.Group]. */
private val GROUP_CORNER = 14.dp

@Composable
private fun PhotoRow(
    row: List<String>,
    onPhoto: (String) -> Unit,
) {
    Row(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 3.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        row.forEach { uri ->
            UriImage(
                uri,
                Modifier
                    .weight(1f)
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { onPhoto(uri) },
                width = 300,
            )
        }
        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
    }
}

@Composable
fun MediaRoute(
    graph: AppGraph,
    threadId: Long,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val chatName =
        remember(threadId) {
            graph.conversations
                .known(threadId)
                ?.title
                .orEmpty()
        }
    val media by produceState(Media(title = chatName), threadId) {
        value =
            withContext(graph.io) {
                val chat = graph.conversations.conversation(threadId)
                val marks = graph.hidden.now()
                val messages = graph.messages.load(chat?.threadIds ?: listOf(threadId)).filterNot(marks::hidesAlone)
                Media(
                    title = chat?.title.orEmpty(),
                    photos = messages.asReversed().flatMap { m -> m.attachments.filter { it.isImage }.map { it.uri } },
                    links = linksIn(messages.map { it.body }),
                )
            }
    }
    var viewing by remember { mutableStateOf<String?>(null) }
    Box(Modifier.fillMaxSize()) {
        MediaScreen(
            media,
            onPhoto = { viewing = it },
            onLink = { link ->
                val url = if (link.contains("://")) link else "https://$link"
                try {
                    context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
                } catch (e: ActivityNotFoundException) {
                    // No browser installed.
                }
            },
            onBack = onBack,
        )
        viewing?.let { PhotoViewer(it) { viewing = null } }
    }
}

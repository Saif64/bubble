package io.github.saif64.bubble.profile

import android.content.ActivityNotFoundException
import android.content.Intent
import android.util.Patterns
import androidx.core.net.toUri
import io.github.saif64.bubble.Route
import io.github.saif64.bubble.rust.Answer
import io.github.saif64.bubble.rust.Record
import io.github.saif64.bubble.rust.record
import io.github.saif64.bubble.screen.Kind
import io.github.saif64.bubble.screen.Page
import io.github.saif64.bubble.screen.Screens
import kotlinx.coroutines.launch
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

/** A chat's photos and links; what they look like is `rust/src/app/media.rs`. */
internal class MediaPage(
    screens: Screens,
    private val media: Route.Media,
) : Page(screens, media, Kind.Media) {
    override fun start() {
        val name = graph.conversations.known(media.threadId)?.title
        tell(Media(title = name.orEmpty()).packed())
        scope.launch { tell(withContext(graph.io) { read() }.packed()) }
    }

    private suspend fun read(): Media {
        val chat = graph.conversations.conversation(media.threadId)
        val marks = graph.hidden.now()
        val messages = graph.messages.load(chat?.threadIds ?: listOf(media.threadId)).filterNot(marks::hidesAlone)
        return Media(
            title = chat?.title.orEmpty(),
            photos = messages.asReversed().flatMap { m -> m.attachments.filter { it.isImage }.map { it.uri } },
            links = linksIn(messages.map { it.body }),
        )
    }

    /** As `Said` in `rust/src/app/media.rs`. */
    override fun said(
        what: Int,
        with: Answer,
    ) {
        when (what) {
            0 -> back()
            1 -> with.text()?.let(::visit)
        }
    }

    private fun visit(link: String) {
        val url = if (link.contains("://")) link else "https://$link"
        try {
            activity.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
        } catch (e: ActivityNotFoundException) {
            // No browser installed.
        }
    }
}

/** As `Media::read` in `rust/src/app/media.rs` reads it. */
internal fun Media.packed(): Record = record(title, photos, links)

package io.github.saif64.bubble.island

import kotlin.math.max

/** One chat's newest unread text, as the island shows it. Held in memory only, never logged or stored (spec §8). */
data class IslandText(
    val threadId: Long,
    val address: String,
    val name: String,
    val photoUri: String?,
    val body: String,
    /** When it arrived, in milliseconds. */
    val at: Long,
    /** How many texts of this chat are unread. */
    val unread: Int = 1,
    /** The code, when the text is a verification code: it gets the lime island of its own. */
    val code: String? = null,
)

/** What the island holds, from the texts waiting in it. */
sealed interface IslandView {
    data object None : IslandView

    /** A code keeps its own island, whatever else is waiting. */
    data class Code(
        val text: IslandText,
    ) : IslandView

    data class One(
        val text: IslandText,
    ) : IslandView

    /** Two chats or more, newest first. */
    data class Several(
        val texts: List<IslandText>,
    ) : IslandView
}

/** How far open the island is. */
enum class IslandPhase {
    /** The pill round the camera: faces on the left, the count on the right. */
    Collapsed,

    /** A dot beside the camera, until the text is read. */
    Dot,

    /** The black card with the text and its buttons. */
    Expanded,

    /** A reply being typed inside the island. */
    Replying,

    /** The tick after a reply, before the island folds away. */
    Sent,
}

/** The newest text decides: a code shows as a code, otherwise one chat or several. */
fun islandView(pending: Collection<IslandText>): IslandView {
    val newest = pending.maxByOrNull { it.at } ?: return IslandView.None
    if (newest.code != null) return IslandView.Code(newest)
    val texts = pending.filter { it.code == null }.sortedByDescending { it.at }
    return if (texts.size == 1) IslandView.One(texts.single()) else IslandView.Several(texts)
}

/** The texts the collapsed pill shows faces for, newest first. */
fun IslandView.faces(): List<IslandText> =
    when (this) {
        IslandView.None -> emptyList()
        is IslandView.Code -> listOf(text)
        is IslandView.One -> listOf(text)
        is IslandView.Several -> texts.take(MAX_FACES)
    }

/** The count on the right of the pill. */
fun IslandView.unread(): Int =
    when (this) {
        IslandView.None -> 0
        is IslandView.Code -> text.unread
        is IslandView.One -> text.unread
        is IslandView.Several -> texts.sumOf { it.unread }
    }

/** [text] in place of whatever its chat had waiting. */
fun List<IslandText>.with(text: IslandText): List<IslandText> = filterNot { it.threadId == text.threadId } + text

fun List<IslandText>.without(threadId: Long): List<IslandText> = filterNot { it.threadId == threadId }

/** Where a new text opens the island. A reply being typed is never interrupted. */
fun phaseOnArrival(
    current: IslandPhase,
    showing: Boolean,
    wholeText: Boolean,
): IslandPhase =
    when {
        showing && (current == IslandPhase.Replying || current == IslandPhase.Sent) -> current
        wholeText -> IslandPhase.Expanded
        else -> IslandPhase.Collapsed
    }

/** Whether the island still has something to show in [phase]: a reply keeps it open even after its text was read. */
fun keepsWindow(
    pending: Collection<IslandText>,
    phase: IslandPhase,
): Boolean = pending.isNotEmpty() || phase == IslandPhase.Replying || phase == IslandPhase.Sent

/** Whole minutes since [at]; 0 is "now". */
fun minutesSince(
    at: Long,
    now: Long,
): Int = (max(0L, now - at) / 60_000L).toInt()

/** The pill's width in dp: the camera in the middle, room for the faces on one side and the count on the other. */
fun pillWidth(
    cameraDp: Float,
    faces: Int,
): Float = max(MIN_PILL_DP, cameraDp + 2 * (FACE_DP + STACK_DP * (faces.coerceIn(1, MAX_FACES) - 1) + PILL_GAP_DP))

/** The pill's height in dp: tall enough to wrap the camera. */
fun pillHeight(cameraDp: Float): Float = max(MIN_PILL_HEIGHT_DP, cameraDp + 10f)

/** How long after a text arrives the pill shrinks to a dot. */
const val COLLAPSE_AFTER_MS = 5_000L

/** How long a card that opened by itself stays open. */
const val AUTO_OPEN_MS = 8_000L

/** How long the tick shows after a reply. */
const val SENT_TICK_MS = 1_000L

const val MAX_FACES = 3
const val FACE_DP = 24f
const val STACK_DP = 12f
const val PILL_GAP_DP = 12f
const val MIN_PILL_DP = 150f
const val MIN_PILL_HEIGHT_DP = 34f

package io.github.saif64.bubble.inbox

import io.github.saif64.bubble.Route
import io.github.saif64.bubble.data.SwipeAction
import io.github.saif64.bubble.smart.SmartCategory
import io.github.saif64.bubble.smart.UpcomingKind
import java.time.LocalDate

/** One inbox row, already formatted for display (keeps the screen stateless and screenshot-stable). */
data class ConversationItem(
    val threadId: Long,
    val title: String,
    val snippet: String,
    val time: String,
    val unread: Boolean,
    val photoUri: String? = null,
    val muted: Boolean = false,
    /** Typed here and not sent yet. */
    val draft: String? = null,
    /** The newest text didn't go out. */
    val failed: Boolean = false,
)

data class InboxUiState(
    /** v2's sorted home; null while filtered or selecting, when [conversations] lists chats instead. */
    val home: Home? = null,
    val conversations: List<ConversationItem> = emptyList(),
    val pinnedIds: Set<Long> = emptySet(),
    val loading: Boolean = true,
    /** Select mode (screen 9): opened from Edit or by long-pressing a chat. */
    val selecting: Boolean = false,
    val selected: Set<Long> = emptySet(),
    val swipeRight: SwipeAction = SwipeAction.Pin,
    val swipeLeft: SwipeAction = SwipeAction.Delete,
    /** Chats waiting for the delete confirmation (screen 27). */
    val deleting: Set<Long> = emptySet(),
    /** Chats waiting for a category from the "Move to …" sheet. */
    val moving: Set<Long> = emptySet(),
    /** The smart inbox filter (screen 6): [Filters.ALL] or a category. */
    val filter: String = Filters.ALL,
    val filterOpen: Boolean = false,
    val filters: List<FilterEntry> = emptyList(),
    /** The newest code under five minutes old (v2). */
    val ticket: CodeTicketState? = null,
    /** A deleted code, or the [cleaned] texts, can still be brought back. */
    val undo: Boolean = false,
    /** How many texts a clean up waiting for its Undo takes; 0 when it's the ticket's code that waits. */
    val cleaned: Int = 0,
    /** v2.8: how many old offers and expired codes Clean up can delete; a kind with none isn't in it. */
    val cleanUp: Map<SmartCategory, Int> = emptyMap(),
    /** The Clean up sheet is open. */
    val cleaning: Boolean = false,
    /** The menu a long press on a home card or row opens. */
    val menu: ChatMenu? = null,
    /** v2.4: the newest parcel, read from its courier's texts. */
    val parcel: io.github.saif64.bubble.smart.Parcel? = null,
    /** v2.4: the unread bill's amount and due date, when its text gives them. */
    val bill: BillLine? = null,
    /** v2.5.1: each bank account's and wallet's last balance, newest first. */
    val balances: List<BalanceRow> = emptyList(),
    /** v2.8: chats whose newest text, already read, asks something; newest first. */
    val questions: List<QuestionRow> = emptyList(),
    /** v2.6: the days ahead that texts name, soonest first. */
    val comingUp: List<ComingUpRow> = emptyList(),
)

/** One account's last balance as the balances card shows it (v2.5.1). */
data class BalanceRow(
    val threadId: Long,
    /** "bKash", "DBBL". */
    val sender: String,
    /** "••7890 · 9:12", or just the time for a wallet. */
    val detail: String,
    /** "৳10,000". */
    val amount: String,
)

/** A bill as the For you widget shows it: both already formatted, each null when the text didn't say. */
data class BillLine(
    val amount: String?,
    val due: String?,
)

sealed interface InboxEvent {
    data class Open(
        val threadId: Long,
    ) : InboxEvent

    data object NewMessage : InboxEvent

    data object Search : InboxEvent

    data object Filter : InboxEvent

    data object Edit : InboxEvent

    data object Done : InboxEvent

    data object SelectAll : InboxEvent

    data class ToggleSelect(
        val threadId: Long,
    ) : InboxEvent

    data class LongPress(
        val threadId: Long,
    ) : InboxEvent

    data class Swipe(
        val threadId: Long,
        val right: Boolean,
    ) : InboxEvent

    data object Read : InboxEvent

    data object Pin : InboxEvent

    data object Mute : InboxEvent

    data object Delete : InboxEvent

    data object ConfirmDelete : InboxEvent

    data object Dismiss : InboxEvent

    /** A long press on the title opens Settings (the owner's choice: the mockups have no Settings button). */
    data object Settings : InboxEvent

    data class PickFilter(
        val key: String,
    ) : InboxEvent

    data object CloseFilter : InboxEvent

    /** A row of the card at the end of Money. */
    data class OpenPage(
        val page: Route,
    ) : InboxEvent

    /** The ticket's Copy: the host puts the code on the clipboard, the ticket then offers Delete. */
    data class CopyCode(
        val id: Long,
        val code: String,
    ) : InboxEvent

    data class DeleteCode(
        val id: Long,
    ) : InboxEvent

    data object UndoDelete : InboxEvent

    /** Opens the Clean up sheet. */
    data object AskCleanUp : InboxEvent

    data class CleanUp(
        val kinds: Set<SmartCategory>,
    ) : InboxEvent

    /** The tick on a Needs a reply line: takes it off for good. */
    data class ReplyDone(
        val row: QuestionRow,
    ) : InboxEvent

    /** The bell on a Coming up line: sets its reminder, or takes it away. */
    data class ToggleReminder(
        val row: ComingUpRow,
    ) : InboxEvent

    /** "Call" on a delivery's big card. */
    data class Call(
        val number: String,
    ) : InboxEvent

    /** Opens "Move to …" for one chat, or for the selected ones. */
    data class AskMove(
        val threadId: Long? = null,
    ) : InboxEvent

    data class Move(
        val category: SmartCategory,
    ) : InboxEvent

    /** A long press on the home screen: the chat's menu, instead of select mode. */
    data class Menu(
        val threadId: Long,
    ) : InboxEvent

    data object CloseMenu : InboxEvent

    /** A menu choice; the same actions a swipe can run. */
    data class Act(
        val threadId: Long,
        val action: SwipeAction,
    ) : InboxEvent

    /** Puts a chat behind the phone's lock. */
    data class Hide(
        val threadId: Long,
    ) : InboxEvent

    /** A section's "Mark read". */
    data class MarkRead(
        val threadIds: List<Long>,
    ) : InboxEvent
}

/** The chat a long press on the home screen opened its menu for. */
data class ChatMenu(
    val item: ConversationItem,
    val pinned: Boolean,
)

/** For you shows this many; the later ones move up as days pass. */
internal const val COMING_UP_SHOWN = 4

/** One line of Coming up: a day a text names, already formatted for display. */
data class ComingUpRow(
    /** The texts it is read from, newest first; a reminder goes on the newest. */
    val messageIds: List<Long>,
    /** The chat a tap opens. */
    val threadId: Long,
    val sender: String,
    val kind: UpcomingKind,
    /** "Thu" and "24". */
    val weekday: String,
    val date: String,
    /** Days from today, 0 for today. */
    val days: Int,
    /** "৳2,340", when there is something to pay. */
    val amount: String? = null,
    /** The day the bell reminds of; null once it is too late to remind. */
    val remindOf: LocalDate? = null,
    /** When a reminder on one of these texts will ring, set here or in the chat. */
    val reminder: Long? = null,
)

/** For you shows this many; the older ones move up as these are answered or ticked off. */
internal const val QUESTIONS_SHOWN = 3

/** One line of Needs a reply: a person's question, already formatted for display. */
data class QuestionRow(
    /** The chat a tap opens. */
    val threadId: Long,
    val name: String,
    val photoUri: String?,
    val question: String,
    /** "9:12", "Yest." */
    val time: String,
    /** When the question came. A later one from the same person shows again after a tick. */
    val date: Long,
) {
    /** What the tick stores. */
    val key: String get() = "$threadId:$date"
}

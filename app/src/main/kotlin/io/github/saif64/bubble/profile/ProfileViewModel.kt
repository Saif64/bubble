package io.github.saif64.bubble.profile

import android.net.Uri
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.saif64.bubble.data.BlockRepository
import io.github.saif64.bubble.data.BlockType
import io.github.saif64.bubble.data.ContactInfo
import io.github.saif64.bubble.data.ContactLookup
import io.github.saif64.bubble.data.Conversation
import io.github.saif64.bubble.data.ConversationRepository
import io.github.saif64.bubble.data.HiddenRepository
import io.github.saif64.bubble.data.ThreadPrefsRepository
import io.github.saif64.bubble.data.isBlocked
import io.github.saif64.bubble.design.maskedNumber
import io.github.saif64.bubble.design.taka
import io.github.saif64.bubble.notify.Notifier
import io.github.saif64.bubble.search.SearchIndex
import io.github.saif64.bubble.smart.MoneyDirection
import io.github.saif64.bubble.smart.PersonLine
import io.github.saif64.bubble.sms.carrierOf
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** "This year" lists this many payments and requests; its totals count them all. */
private const val LINES_SHOWN = 5

class ProfileViewModel(
    private val threadId: Long,
    private val conversations: ConversationRepository,
    private val contacts: ContactLookup,
    private val prefs: ThreadPrefsRepository,
    private val blocks: BlockRepository,
    private val hidden: HiddenRepository,
    private val notifier: Notifier,
    private val index: SearchIndex,
    private val io: CoroutineDispatcher,
    /** What went between the user and this person this year, newest first (v2.8). */
    private val moneyWith: suspend (Conversation) -> List<PersonLine> = { emptyList() },
) : ViewModel() {
    /** What the Block sheet will block; prefilled with this person's number. */
    val blockValue = TextFieldState()

    private val known = conversations.known(threadId)
    private val conversation = MutableStateFlow(known)
    private val contact = MutableStateFlow(ContactInfo(null, null))
    private val sound = MutableStateFlow<String?>(null)
    private val money = MutableStateFlow<MoneyBetween?>(null)
    private val sheet = MutableStateFlow<ProfileSheet?>(null)

    /** The contact for Android's editor, or null when this number isn't saved yet. */
    val contactUri: Uri? get() = contact.value.contactUri
    val address: String? get() = conversation.value?.addresses?.singleOrNull()
    val title: String get() = conversation.value?.title.orEmpty()

    /** Reloads what can change outside Bubble: the contact (after editing it) and the sound (after Android's settings). */
    fun refresh() {
        viewModelScope.launch {
            withContext(io) {
                address?.let(contacts::refresh)
                conversation.value = conversations.conversation(threadId)
                address?.let { contact.value = contacts.find(it) }
                sound.value = notifier.soundName(threadId)
                // Last: it reads a year of texts, and the rest of the profile is already on screen.
                money.value = conversation.value?.let { between(moneyWith(it)) }
            }
        }
    }

    private val header = combine(conversation, contact, sound) { c, info, s -> Triple(c, info, s) }

    val state: StateFlow<ProfileUiState> =
        combine(header, prefs.observe(threadId), blocks.rules(), sheet, hidden.items()) { (c, info, s), p, rules, open, marks ->
            val address = c?.addresses?.singleOrNull()
            ProfileUiState(
                title = c?.title.orEmpty(),
                photoUri = c?.photoUri,
                detail =
                    if (address == null) {
                        c?.addresses?.joinToString(", ").orEmpty()
                    } else {
                        listOfNotNull(info.label, carrierOf(address)).joinToString(" · ")
                    },
                maskedNumber = address?.takeIf(::isNumber)?.let(::maskedNumber),
                callNumber = address?.takeIf(::isNumber),
                address = address,
                pinned = p.pinnedAt != null,
                muted = p.mutedUntil != null,
                blocked =
                    address != null &&
                        (listOf(address) + c.aliases).any { isBlocked(rules.filter { r -> r.type == BlockType.Number }, it, "") },
                hidden = c != null && marks.hidesChat(c),
                bubbleColor = p.bubbleColor?.let(::Color),
                sound = s,
                sheet = open,
            )
        }.combine(money) { s, m -> s.copy(money = m) }
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5_000),
                // Every row that depends on the number is there from the first frame, so nothing moves under a finger.
                known?.addresses?.singleOrNull().let { address ->
                    ProfileUiState(
                        title = known?.title.orEmpty(),
                        photoUri = known?.photoUri,
                        detail = address?.let(::carrierOf).orEmpty(),
                        maskedNumber = address?.takeIf(::isNumber)?.let(::maskedNumber),
                        callNumber = address?.takeIf(::isNumber),
                        address = address,
                    )
                },
            )

    private fun between(lines: List<PersonLine>): MoneyBetween? {
        if (lines.isEmpty()) return null
        val format = DateTimeFormatter.ofPattern("d MMM", Locale.getDefault()).withZone(ZoneId.systemDefault())

        fun day(millis: Long) = format.format(Instant.ofEpochMilli(millis))

        fun total(way: MoneyDirection) =
            lines
                .filter { it.direction == way }
                .takeIf { it.isNotEmpty() }
                ?.let { all -> taka(all.sumOf { it.amountMinor }) }
        return MoneyBetween(
            sent = total(MoneyDirection.Out),
            received = total(MoneyDirection.In),
            lines =
                lines.take(LINES_SHOWN).map {
                    MoneyLine(it.threadId, it.direction, taka(it.amountMinor), day(it.date), it.paidOn?.let(::day))
                },
        )
    }

    fun toggleMute() =
        launch {
            val on = !state.value.muted
            threads().forEach { prefs.setMuted(it, on) }
        }

    fun togglePin() =
        launch {
            val on = !state.value.pinned
            threads().forEach { prefs.setPinned(it, on) }
        }

    /** Every Android thread of this chat, and every spelling of its sender (ADR-008). */
    private fun threads() = conversation.value?.threadIds ?: listOf(threadId)

    private fun isNumber(address: String) = address.any(Char::isDigit) && address.none(Char::isLetter)

    private fun senderNames() = listOfNotNull(address) + conversation.value?.aliases.orEmpty()

    /** Opens the Block sheet with the number filled in, or unblocks straight away when already blocked. */
    fun block() {
        val address = address ?: return
        if (state.value.blocked) {
            launch {
                senderNames().forEach { blocks.unblockNumber(it) }
                refile()
            }
        } else {
            blockValue.setTextAndPlaceCursorAtEnd(address)
            sheet.value = ProfileSheet.Block
        }
    }

    fun confirmBlock(
        type: BlockType,
        value: String,
    ) {
        sheet.value = null
        launch {
            blocks.block(type, value)
            // Blocking the sender blocks every spelling of it.
            if (type == BlockType.Number && value == address) conversation.value?.aliases?.forEach { blocks.block(type, it) }
            refile()
        }
    }

    /** Moves the chat into or out of Spam & blocked now, not when its next text comes. */
    private suspend fun refile() = withContext(io) { index.refile(threads()) }

    /** Hides the chat and calls [onHidden], or shows it again. */
    fun toggleHidden(onHidden: () -> Unit) {
        val chat = conversation.value ?: return
        val hide = !state.value.hidden
        launch { if (hide) hidden.hide(chat) else hidden.unhide(chat) }
        if (hide) onHidden()
    }

    fun askDelete() {
        sheet.value = ProfileSheet.Delete
    }

    fun confirmDelete(onDeleted: () -> Unit) {
        sheet.value = null
        viewModelScope.launch {
            conversations.delete(threads())
            onDeleted()
        }
    }

    fun dismissSheet() {
        sheet.value = null
    }

    private fun launch(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }
}

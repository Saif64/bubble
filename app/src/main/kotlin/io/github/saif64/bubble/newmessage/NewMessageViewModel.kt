package io.github.saif64.bubble.newmessage

import android.content.ContentResolver
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.snapshotFlow
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.saif64.bubble.chat.CodeGuard
import io.github.saif64.bubble.chat.SentCode
import io.github.saif64.bubble.data.Attachment
import io.github.saif64.bubble.data.ContactHit
import io.github.saif64.bubble.data.ContactLookup
import io.github.saif64.bubble.data.MessageRepository
import io.github.saif64.bubble.data.ScheduledMessage
import io.github.saif64.bubble.data.SettingsRepository
import io.github.saif64.bubble.schedule.Scheduler
import io.github.saif64.bubble.schedule.SendLater
import io.github.saif64.bubble.sms.Sim
import io.github.saif64.bubble.sms.Sims
import io.github.saif64.bubble.sms.SmsSender
import io.github.saif64.bubble.sms.carrierOf
import io.github.saif64.bubble.sms.mms.MmsPart
import io.github.saif64.bubble.sms.mms.MmsService
import io.github.saif64.bubble.sms.mms.contactPart
import io.github.saif64.bubble.sms.mms.imagePart
import io.github.saif64.bubble.sms.smsParts
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A typed recipient counts as a number when it has digits and nothing but phone punctuation. */
fun isPhoneNumber(text: String): Boolean = text.any(Char::isDigit) && text.all { it.isDigit() || it in "+-() " }

class NewMessageViewModel(
    private val contacts: ContactLookup,
    private val messages: MessageRepository,
    private val sender: SmsSender,
    private val sims: Sims,
    private val scheduler: Scheduler,
    private val mms: MmsService,
    private val resolver: ContentResolver,
    private val settings: SettingsRepository,
    private val io: CoroutineDispatcher,
    codeIn: suspend (String) -> SentCode?,
    to: List<String>,
    body: String,
) : ViewModel() {
    val query = TextFieldState()
    val draft = TextFieldState(body)

    /** Asks before a text with a code that has just come goes out. */
    val codes = CodeGuard(viewModelScope, codeIn)

    private val recipients = MutableStateFlow<List<Recipient>>(emptyList())
    private val activeSims = MutableStateFlow<List<Sim>>(emptyList())
    private val chosenSubId = MutableStateFlow<Int?>(null)
    private var defaultSubId = -1
    private val attachment = MutableStateFlow<Attachment?>(null)

    init {
        viewModelScope.launch {
            withContext(io) {
                recipients.value = to.map { Recipient(contacts.find(it).name ?: it, it) }
                activeSims.value = sims.active()
                defaultSubId = settings.settings
                    .first()
                    .sendFrom
                    .takeIf { it >= 0 } ?: sims.defaultSubId()
            }
        }
    }

    private val queryText = snapshotFlow { query.text.toString() }

    @OptIn(FlowPreview::class)
    private val results =
        queryText
            .debounce(SEARCH_DELAY_MS)
            .map { q -> contacts.search(q).map(::item) }
            .flowOn(io)

    private val sim =
        combine(activeSims, chosenSubId) { list, chosen ->
            if (list.size <
                2
            ) {
                null
            } else {
                list.find { it.subId == chosen } ?: list.find { it.subId == defaultSubId } ?: list.first()
            }
        }

    private val composing = combine(snapshotFlow { draft.text.toString() }, attachment, ::Pair)

    val state: StateFlow<NewMessageUiState> =
        combine(recipients, results, queryText, sim, composing) { to, found, q, s, (text, attached) ->
            val all = to.map { it.address } + listOfNotNull(q.trim().takeIf(::isPhoneNumber))
            NewMessageUiState(
                recipients = to,
                contacts = found,
                query = q,
                sim = s,
                parts = smsParts(text).takeIf { it.parts > 1 && attached == null },
                // Another app can prefill several numbers; sending to a group arrives in v1.1.
                canSend = all.size == 1 && (text.isNotBlank() || attached != null),
                attachment = attached,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), NewMessageUiState())

    fun attach(item: Attachment?) {
        attachment.value = item
    }

    fun pick(contact: ContactItem) = add(Recipient(contact.name, contact.number))

    fun pick(hit: ContactHit) = add(Recipient(hit.name, hit.number))

    fun addTyped() {
        val typed = query.text.toString().trim()
        if (isPhoneNumber(typed)) add(Recipient(typed, typed))
    }

    fun remove(recipient: Recipient) = recipients.update { it - recipient }

    fun switchSim() {
        val list = activeSims.value
        val current = state.value.sim ?: return
        chosenSubId.value = list[(list.indexOf(current) + 1) % list.size].subId
    }

    /** Sends to the one recipient and reports the thread it went to, or null if it couldn't be stored. */
    fun send(onSent: (threadId: Long) -> Unit) {
        if (state.value.canSend) codes.check(draft.text.toString()) { deliver(onSent) }
    }

    /** The answer to [codes]' question. [onSent] is the page's own now: it may have been drawn anew since the first tap. */
    fun sendAnyway(onSent: (threadId: Long) -> Unit) = codes.confirm { deliver(onSent) }

    private fun deliver(onSent: (threadId: Long) -> Unit) {
        if (!state.value.canSend) return
        val address = recipients.value.singleOrNull()?.address ?: query.text.toString().trim()
        val body = draft.text.toString().trim()
        val subId = state.value.sim?.subId ?: defaultSubId
        val attached = attachment.value
        viewModelScope.launch {
            val threadId =
                withContext(io) {
                    if (attached == null) {
                        sender
                            .send(address, body, subId, settings.settings.first().deliveryReports)
                            ?.lastPathSegment
                            ?.toLongOrNull()
                            ?.let { messages.find(it)?.threadId }
                    } else {
                        val uri = attached.uri.toUri()
                        val part = if (attached.isImage) imagePart(resolver, uri, mms.sizeLimit(subId)) else contactPart(resolver, uri)
                        part?.let { mms.send(address, listOfNotNull(it, body.takeIf(String::isNotEmpty)?.let(MmsPart::text)), subId) }
                    }
                }
            if (threadId != null) {
                draft.clearText()
                attachment.value = null
                onSent(threadId)
            }
        }
    }

    /** Send later: queues the text and opens its chat, where it shows as a dashed bubble. */
    fun schedule(
        later: SendLater,
        onScheduled: (threadId: Long) -> Unit,
    ) {
        val sendAt = later.sendAt ?: return
        if (!state.value.canSend) return
        val address = recipients.value.singleOrNull()?.address ?: query.text.toString().trim()
        val body = draft.text.toString().trim()
        val subId = state.value.sim?.subId ?: defaultSubId
        viewModelScope.launch {
            val threadId = withContext(io) { sender.threadId(address) }
            scheduler.schedule(
                ScheduledMessage(
                    recipients = address,
                    body = body,
                    subId = subId,
                    sendAt = sendAt,
                    repeat = later.repeat,
                    threadId = threadId,
                ),
            )
            draft.clearText()
            onScheduled(threadId)
        }
    }

    private fun add(recipient: Recipient) {
        // One person at a time until group chats arrive (v1.1): a new pick replaces the last.
        recipients.value = listOf(recipient)
        query.clearText()
    }

    private fun item(hit: ContactHit) =
        ContactItem(hit.name, hit.number, listOfNotNull(hit.label, carrierOf(hit.number)).joinToString(" · "), hit.photoUri)

    private companion object {
        const val SEARCH_DELAY_MS = 120L
    }
}

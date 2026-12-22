package io.github.saif64.bubble.chat

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.saif64.bubble.R
import io.github.saif64.bubble.design.ConfirmSheet
import io.github.saif64.bubble.inbox.purposeText
import io.github.saif64.bubble.smart.CodePurpose
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** A one-time code that has just come, found in a text about to go out. Both are null for a hidden chat's code. */
data class SentCode(
    val sender: String? = null,
    val purpose: CodePurpose? = null,
)

/**
 * Asks before a text with a fresh code goes out: whoever asks for a code is often after the account behind it. The
 * draft is touched only by the send itself, so not sending leaves it as it was typed.
 */
class CodeGuard(
    private val scope: CoroutineScope,
    private val codeIn: suspend (String) -> SentCode?,
) {
    private val question = MutableStateFlow<SentCode?>(null)

    /** The code to ask about, while the question is open. */
    val asking: StateFlow<SentCode?> = question
    private var held: () -> Unit = {}
    private var looking: Job? = null

    /** Runs [send] at once when [text] holds no fresh code, and otherwise only from [confirm]. */
    fun check(
        text: String,
        send: () -> Unit,
    ) {
        // No code is shorter than four digits, so most texts go out without a look.
        if (text.count(Char::isDigit) < 4) return send()
        // A second tap during the look mustn't send twice.
        if (looking?.isActive == true) return
        looking =
            scope.launch {
                val code = codeIn(text)
                if (code == null) {
                    send()
                } else {
                    held = send
                    question.value = code
                }
            }
    }

    fun confirm(send: () -> Unit = held) {
        if (question.value == null) return
        cancel()
        send()
    }

    fun cancel() {
        question.value = null
    }
}

@Composable
fun BoxScope.SentCodeSheet(
    code: SentCode,
    onSend: () -> Unit,
    onCancel: () -> Unit,
) = ConfirmSheet(
    message =
        when {
            code.sender == null -> stringResource(R.string.code_sending_hidden)
            code.purpose == null -> stringResource(R.string.code_sending, code.sender)
            else -> stringResource(R.string.code_sending_for, code.sender, purposeText(code.purpose))
        },
    action = stringResource(R.string.code_send_anyway),
    cancel = stringResource(R.string.code_dont_send),
    onConfirm = onSend,
    onDismiss = onCancel,
)

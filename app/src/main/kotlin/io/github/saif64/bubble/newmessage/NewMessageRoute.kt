package io.github.saif64.bubble.newmessage

import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.ContactsContract.CommonDataKinds.Phone
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.saif64.bubble.AppGraph
import io.github.saif64.bubble.chat.AttachOverlay
import io.github.saif64.bubble.chat.SentCodeSheet
import io.github.saif64.bubble.chat.rememberAttachState
import io.github.saif64.bubble.chat.rememberVoiceInput
import io.github.saif64.bubble.data.AppSettings
import io.github.saif64.bubble.design.heroContainer
import io.github.saif64.bubble.schedule.SendLater
import io.github.saif64.bubble.schedule.SendLaterOverlay
import io.github.saif64.bubble.schedule.quickTimes
import java.util.UUID

/** Connects [NewMessageScreen] to its ViewModel, the system contact picker and speech input. */
@Composable
fun NewMessageRoute(
    graph: AppGraph,
    key: String,
    to: List<String>,
    body: String,
    onClose: () -> Unit,
    onSent: (threadId: Long) -> Unit,
    onEditReplies: () -> Unit = {},
) {
    val resolver = LocalContext.current.applicationContext.contentResolver
    val attach = rememberAttachState()
    val settings by graph.settings.settings.collectAsStateWithLifecycle(AppSettings())
    // A filled-in message starts afresh each time it is opened; an empty one keeps what was typed.
    val opening = rememberSaveable { UUID.randomUUID().toString() }
    val vm =
        viewModel(key = if (body.isEmpty()) key else "$key/$opening") {
            NewMessageViewModel(
                graph.contacts,
                graph.messages,
                graph.sender,
                graph.sims,
                graph.scheduler,
                graph.mms,
                resolver,
                graph.settings,
                graph.io,
                graph::codeIn,
                to,
                body,
            )
        }
    var later by remember { mutableStateOf<SendLater?>(null) }
    val state by vm.state.collectAsStateWithLifecycle()
    val sentCode by vm.codes.asking.collectAsStateWithLifecycle()
    val voice = rememberVoiceInput(vm.draft)
    // The picker grants read access to the one number chosen, so no contacts permission is needed for it.
    val picker =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            result.data?.data?.let { uri -> graph.contacts.picked(uri)?.let(vm::pick) }
        }
    Box(Modifier.fillMaxSize()) {
        NewMessageScreen(state, vm.query, vm.draft, modifier = Modifier.heroContainer("compose"), onEvent = { event ->
            when (event) {
                NewMessageEvent.Close -> {
                    onClose()
                }

                is NewMessageEvent.Pick -> {
                    vm.pick(event.contact)
                }

                is NewMessageEvent.Remove -> {
                    vm.remove(event.recipient)
                }

                NewMessageEvent.AddTyped -> {
                    vm.addTyped()
                }

                NewMessageEvent.PickContact -> {
                    try {
                        picker.launch(Intent(Intent.ACTION_PICK, Phone.CONTENT_URI))
                    } catch (e: ActivityNotFoundException) {
                        // No contacts app: typing a number still works.
                    }
                }

                NewMessageEvent.Voice -> {
                    voice()
                }

                NewMessageEvent.Send -> {
                    vm.send(onSent)
                }

                NewMessageEvent.SwitchSim -> {
                    vm.switchSim()
                }

                NewMessageEvent.SendLater -> {
                    later = SendLater(sendAt = quickTimes().first())
                }

                NewMessageEvent.Attach -> {
                    attach.open()
                }

                NewMessageEvent.RemoveAttachment -> {
                    vm.attach(null)
                }
            }
        })
        AttachOverlay(
            attach,
            settings.quickReplies,
            onAttach = vm::attach,
            onQuickReply = { vm.draft.setTextAndPlaceCursorAtEnd(it) },
            onEditReplies = onEditReplies,
        )
        sentCode?.let { SentCodeSheet(it, onSend = { vm.sendAnyway(onSent) }, onCancel = vm.codes::cancel) }
        later?.let { chosen ->
            SendLaterOverlay(chosen, onChange = { later = it }, onSave = { vm.schedule(it, onSent) })
        }
    }
}

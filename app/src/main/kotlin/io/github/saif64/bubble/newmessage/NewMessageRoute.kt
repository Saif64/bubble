package io.github.saif64.bubble.newmessage

import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.ContactsContract.CommonDataKinds.Phone
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.saif64.bubble.AppGraph
import io.github.saif64.bubble.chat.rememberVoiceInput

/** Connects [NewMessageScreen] to its ViewModel, the system contact picker and speech input. */
@Composable
fun NewMessageRoute(
    graph: AppGraph,
    key: String,
    to: List<String>,
    body: String,
    onClose: () -> Unit,
    onSent: (threadId: Long) -> Unit,
) {
    val vm = viewModel(key = key) { NewMessageViewModel(graph.contacts, graph.messages, graph.sender, graph.sims, graph.io, to, body) }
    val state by vm.state.collectAsStateWithLifecycle()
    val voice = rememberVoiceInput(vm.draft)
    // The picker grants read access to the one number chosen, so no contacts permission is needed for it.
    val picker =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            result.data?.data?.let { uri -> graph.contacts.picked(uri)?.let(vm::pick) }
        }
    NewMessageScreen(state, vm.query, vm.draft, onEvent = { event ->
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

            NewMessageEvent.Attach -> {
                // shortcut: the + sheet (screen 3) arrives with slice 12b.
            }
        }
    })
}

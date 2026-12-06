package io.github.saif64.bubble.profile

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Phone
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.saif64.bubble.AppGraph
import io.github.saif64.bubble.chat.dial

/** Connects [ProfileScreen] to its ViewModel and to Android's contact editor, picker and conversation settings. */
@Composable
fun ProfileRoute(
    graph: AppGraph,
    threadId: Long,
    onBack: () -> Unit,
    onSearch: () -> Unit,
    onDeleted: () -> Unit,
) {
    val vm =
        viewModel(key = "profile/$threadId") {
            ProfileViewModel(threadId, graph.conversations, graph.contacts, graph.threadPrefs, graph.blocks, graph.notifier, graph.io)
        }
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    // Back from Android's contact editor or sound settings: show what changed there.
    LifecycleResumeEffect(threadId) {
        vm.refresh()
        onPauseOrDispose { }
    }
    val picker =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            result.data?.data?.let { uri -> graph.contacts.picked(uri)?.let { vm.blockValue.setTextAndPlaceCursorAtEnd(it.number) } }
        }
    ProfileScreen(state, vm.blockValue, onEvent = { event ->
        when (event) {
            ProfileEvent.Back -> {
                onBack()
            }

            ProfileEvent.Call -> {
                state.callNumber?.let { dial(context, it) }
            }

            ProfileEvent.Edit -> {
                vm.address?.let { context.launch(editContact(vm.contactUri, it)) }
            }

            ProfileEvent.Sound -> {
                vm.address?.let { context.launch(graph.notifier.conversationSettings(threadId, vm.title, it)) }
            }

            ProfileEvent.ToggleMute -> {
                vm.toggleMute()
            }

            ProfileEvent.TogglePin -> {
                vm.togglePin()
            }

            ProfileEvent.Block -> {
                vm.block()
            }

            is ProfileEvent.ConfirmBlock -> {
                vm.confirmBlock(event.type, event.value)
            }

            ProfileEvent.PickContact -> {
                context.launch(Intent(Intent.ACTION_PICK, Phone.CONTENT_URI), picker::launch)
            }

            ProfileEvent.Delete -> {
                vm.askDelete()
            }

            ProfileEvent.ConfirmDelete -> {
                vm.confirmDelete(onDeleted)
            }

            ProfileEvent.DismissSheet -> {
                vm.dismissSheet()
            }

            ProfileEvent.Search -> {
                onSearch()
            }

            // shortcut: bubble colour (screen 24, slice 11) and photos & links (screen 21, slice 12b).
            ProfileEvent.BubbleColour, ProfileEvent.PhotosAndLinks -> {}
        }
    })
}

/** Android's contact editor: the saved contact, or a new one with this number filled in. Bubble never writes contacts. */
private fun editContact(
    contactUri: Uri?,
    address: String,
): Intent =
    if (contactUri != null) {
        Intent(Intent.ACTION_EDIT, contactUri)
    } else {
        Intent(Intent.ACTION_INSERT, ContactsContract.Contacts.CONTENT_URI).putExtra(ContactsContract.Intents.Insert.PHONE, address)
    }

private fun Context.launch(
    intent: Intent,
    start: (Intent) -> Unit = ::startActivity,
) {
    try {
        start(intent)
    } catch (e: ActivityNotFoundException) {
        // No app on this phone handles it: the tap does nothing.
    }
}

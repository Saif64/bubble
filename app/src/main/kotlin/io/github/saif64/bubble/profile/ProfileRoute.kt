package io.github.saif64.bubble.profile

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.saif64.bubble.AppGraph
import io.github.saif64.bubble.R
import io.github.saif64.bubble.chat.dial
import io.github.saif64.bubble.design.BubbleColors
import io.github.saif64.bubble.design.ColorSheet
import io.github.saif64.bubble.design.avatarHeroKey
import io.github.saif64.bubble.design.hero
import io.github.saif64.bubble.design.heroText
import io.github.saif64.bubble.design.nameHeroKey
import io.github.saif64.bubble.hidden.HideGuardSheet
import io.github.saif64.bubble.hidden.rememberHideGuard
import io.github.saif64.bubble.notify.copyText
import kotlinx.coroutines.launch

/** Connects [ProfileScreen] to its ViewModel and to Android's contact editor, picker and conversation settings. */
@Composable
fun ProfileRoute(
    graph: AppGraph,
    threadId: Long,
    onBack: () -> Unit,
    onSearch: () -> Unit,
    onDeleted: () -> Unit,
    onHidden: () -> Unit,
    onMedia: () -> Unit = {},
    onOpen: (threadId: Long) -> Unit = {},
) {
    val vm =
        viewModel(key = "profile/$threadId") {
            ProfileViewModel(
                threadId,
                graph.conversations,
                graph.contacts,
                graph.threadPrefs,
                graph.blocks,
                graph.hidden,
                graph.notifier,
                graph.search,
                graph.io,
                graph::moneyWith,
            )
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
    val label = stringResource(R.string.profile_number)
    val guard = rememberHideGuard()
    var picking by remember { mutableStateOf(false) }

    fun colour(argb: Int?) {
        graph.scope.launch { graph.threadPrefs.setBubbleColor(threadId, argb) }
        picking = false
    }
    Box(Modifier.fillMaxSize()) {
        val avatar = Modifier.hero(avatarHeroKey(threadId))
        val name = Modifier.heroText(nameHeroKey(threadId))
        ProfileScreen(state, vm.blockValue, avatarModifier = avatar, nameModifier = name, onEvent = { event ->
            when (event) {
                ProfileEvent.Back -> {
                    onBack()
                }

                ProfileEvent.Call -> {
                    state.callNumber?.let { dial(context, it) }
                }

                ProfileEvent.CopyNumber -> {
                    // Sensitive, so Android's clipboard preview keeps it masked too.
                    state.callNumber?.let { copyText(context, label, it, sensitive = true) }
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

                ProfileEvent.Hide -> {
                    // Showing it again needs no lock: it is open already.
                    if (state.hidden) vm.toggleHidden(onHidden) else guard.hide { vm.toggleHidden(onHidden) }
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

                is ProfileEvent.OpenChat -> {
                    onOpen(event.threadId)
                }

                // shortcut: bubble colour (screen 24, slice 11) and photos & links (screen 21, slice 12b).
                ProfileEvent.BubbleColour -> {
                    picking = true
                }

                ProfileEvent.PhotosAndLinks -> {
                    onMedia()
                }
            }
        })
        HideGuardSheet(guard)
        if (picking) {
            ColorSheet(
                stringResource(R.string.colour_title_theirs),
                state.bubbleColor ?: BubbleColors.Accent,
                onDone = ::colour,
                onDismiss = { picking = false },
                onDefault = if (state.bubbleColor != null) ({ colour(null) }) else null,
            )
        }
    }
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

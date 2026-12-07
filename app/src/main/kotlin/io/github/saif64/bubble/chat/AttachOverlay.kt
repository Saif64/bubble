package io.github.saif64.bubble.chat

import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.FileProvider
import io.github.saif64.bubble.R
import io.github.saif64.bubble.data.Attachment
import io.github.saif64.bubble.design.BottomSheet
import io.github.saif64.bubble.design.BubbleColors
import io.github.saif64.bubble.design.BubbleIcons
import io.github.saif64.bubble.design.Group
import io.github.saif64.bubble.design.GroupRow
import io.github.saif64.bubble.design.RowIcon
import java.io.File

/** Screen 3's rows. Photos and contacts go as MMS. */
@Composable
fun BoxScope.AttachSheet(
    onPhotos: () -> Unit,
    onCamera: () -> Unit,
    onContact: () -> Unit,
    onQuickReplies: () -> Unit,
    onSendLater: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    BottomSheet(onDismiss) {
        Group(color = BubbleColors.Surface2) {
            GroupRow(
                stringResource(R.string.attach_photos),
                onClick = onPhotos,
                value = stringResource(R.string.attach_mms),
                leading = { RowIcon(BubbleIcons.Image, BubbleColors.Blue) },
            )
            GroupRow(
                stringResource(R.string.attach_camera),
                onClick = onCamera,
                leading = { RowIcon(BubbleIcons.Camera, BubbleColors.TextSecondary) },
            )
            GroupRow(
                stringResource(R.string.attach_contact),
                onClick = onContact,
                leading = { RowIcon(BubbleIcons.Contact, BubbleColors.Orange) },
            )
            GroupRow(
                stringResource(R.string.quick_replies_title),
                onClick = onQuickReplies,
                last = onSendLater == null,
                leading = { RowIcon(BubbleIcons.Zap, BubbleColors.Purple) },
            )
            if (onSendLater != null) {
                GroupRow(
                    stringResource(R.string.schedule_title),
                    onClick = onSendLater,
                    last = true,
                    leading = { RowIcon(BubbleIcons.Scheduled, BubbleColors.Green) },
                )
            }
        }
    }
}

private enum class AttachStep { Closed, Menu, Replies }

/** What [AttachOverlay] is asked to do from outside. */
class AttachState {
    internal var opened by mutableStateOf(false)

    fun open() {
        opened = true
    }
}

@Composable
fun rememberAttachState() = remember { AttachState() }

/**
 * The + sheet with its pickers and the quick-reply list. Always composed, so a picker's answer still arrives after
 * the sheet has closed.
 */
@Composable
fun BoxScope.AttachOverlay(
    state: AttachState,
    quickReplies: List<String>,
    onAttach: (Attachment) -> Unit,
    onQuickReply: (String) -> Unit,
    onEditReplies: () -> Unit,
    onSendLater: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    var replies by remember { mutableStateOf(false) }
    // Saved: the camera app can push Bubble out of memory before the shot comes back.
    var shot by rememberSaveable { mutableStateOf("") }
    val photos =
        rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) onAttach(Attachment(uri.toString(), "image/jpeg"))
        }
    val camera =
        rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
            if (taken && shot.isNotEmpty()) onAttach(Attachment(shot, "image/jpeg"))
        }
    val contact =
        rememberLauncherForActivityResult(ActivityResultContracts.PickContact()) { uri ->
            if (uri != null) onAttach(Attachment(uri.toString(), "text/x-vcard"))
        }

    fun close() {
        state.opened = false
        replies = false
    }

    fun launch(start: () -> Unit) {
        close()
        try {
            start()
        } catch (e: ActivityNotFoundException) {
            // No camera, gallery or contacts app: nothing to attach from.
        }
    }
    val step =
        when {
            !state.opened -> AttachStep.Closed
            replies -> AttachStep.Replies
            else -> AttachStep.Menu
        }
    when (step) {
        AttachStep.Closed -> {
            Unit
        }

        AttachStep.Menu -> {
            AttachSheet(
                onPhotos = { launch { photos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) } },
                onCamera = {
                    launch {
                        val file = File(context.cacheDir, "mms").apply { mkdirs() }.resolve("camera-${System.currentTimeMillis()}.jpg")
                        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
                        shot = uri.toString()
                        camera.launch(uri)
                    }
                },
                onContact = { launch { contact.launch(null) } },
                onQuickReplies = { replies = true },
                onSendLater =
                    onSendLater?.let {
                        {
                            close()
                            it()
                        }
                    },
                onDismiss = ::close,
            )
        }

        AttachStep.Replies -> {
            BottomSheet(::close, title = stringResource(R.string.quick_replies_title)) {
                Group(color = BubbleColors.Surface2) {
                    quickReplies.forEach { reply ->
                        GroupRow(reply, onClick = {
                            close()
                            onQuickReply(reply)
                        })
                    }
                    GroupRow(
                        stringResource(R.string.quick_replies_edit),
                        onClick = {
                            close()
                            onEditReplies()
                        },
                        color = BubbleColors.Accent,
                        last = true,
                    )
                }
            }
        }
    }
}

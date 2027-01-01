package io.github.saif64.bubble.chat

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.speech.RecognizerIntent
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import io.github.saif64.bubble.data.Attachment
import io.github.saif64.bubble.screen.Page
import io.github.saif64.bubble.screen.Shared
import java.io.File

/** What a message being written can take from other apps: a photo, a contact card, spoken words. */
internal class Pickers(
    private val page: Page,
    kept: Bundle?,
    private val onAttach: (Attachment) -> Unit,
) {
    /** Where the camera puts its photo. Kept: the camera app can push Bubble out of memory before the shot comes back. */
    private var shot = kept?.getString(KEY_SHOT).orEmpty()

    private val photos =
        page.launcher("photos", ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let { attach(it.toString(), PHOTO) } }
    private val camera =
        page.launcher("camera", ActivityResultContracts.TakePicture()) { taken ->
            if (taken && shot.isNotEmpty()) attach(shot, PHOTO)
        }
    private val contact =
        page.launcher("contact", ActivityResultContracts.PickContact()) { uri -> uri?.let { attach(it.toString(), "text/x-vcard") } }
    private val speech =
        page.launcher("speech", ActivityResultContracts.StartActivityForResult()) { result ->
            val said = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            said?.let(page.screens.view::insert)
        }

    private fun attach(
        from: String,
        type: String,
    ) = onAttach(Attachment(from, type))

    fun save() = Bundle().apply { putString(KEY_SHOT, shot) }

    /** True when [what] was tapped on the + sheet. */
    fun said(what: Shared): Boolean {
        when (what) {
            Shared.Photos -> photos.start(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            Shared.Camera -> camera.start(newShot())
            Shared.Contact -> contact.start(null)
            else -> return false
        }
        return true
    }

    /** Dictates into the message with the system's speech recogniser, at the cursor. */
    fun listen() =
        speech.start(
            Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM),
        )

    private fun newShot(): Uri {
        val context = page.activity
        val file = File(context.cacheDir, "mms").apply { mkdirs() }.resolve("camera-${System.currentTimeMillis()}.jpg")
        return FileProvider.getUriForFile(context, "${context.packageName}.files", file).also { shot = it.toString() }
    }

    private fun <I> ActivityResultLauncher<I>.start(input: I) {
        try {
            launch(input)
        } catch (e: ActivityNotFoundException) {
            // No camera, gallery, contacts app or speech recogniser: nothing to take it from.
        }
    }

    private companion object {
        const val KEY_SHOT = "shot"
        const val PHOTO = "image/jpeg"
    }
}

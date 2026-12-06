package io.github.saif64.bubble.notify

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.PersistableBundle

/** Copies [text]. A [sensitive] copy (codes) is hidden in Android's clipboard preview (spec §8). */
fun copyText(
    context: Context,
    label: String,
    text: String,
    sensitive: Boolean = false,
) {
    val clip = ClipData.newPlainText(label, text)
    if (sensitive) clip.description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
}

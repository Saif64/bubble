package io.github.saif64.bubble.chat

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import io.github.saif64.bubble.data.Attachment
import io.github.saif64.bubble.smart.TextLink
import java.io.File
import java.io.IOException

/** Hands a contact card or other file to the app that opens it, as a copy in the shared cache folder. */
internal fun openFile(
    context: Context,
    attachment: Attachment,
) {
    try {
        val name = if (attachment.type.contains("vcard", ignoreCase = true)) "contact.vcf" else "attachment"
        val file = File(context.cacheDir, "mms").apply { mkdirs() }.resolve(name)
        context.contentResolver.openInputStream(attachment.uri.toUri())?.use { input -> file.outputStream().use { input.copyTo(it) } }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        context.startActivity(
            Intent(Intent.ACTION_VIEW).setDataAndType(uri, attachment.type).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
        )
    } catch (e: ActivityNotFoundException) {
        // Nothing on this phone opens that kind of file.
    } catch (e: IOException) {
        // The part couldn't be read.
    }
}

/** Hands a link in a message to the browser, the mail app or the dialer. Bubble itself never goes online (ADR-003). */
internal fun openLink(
    context: Context,
    link: TextLink,
) {
    val intent =
        when (link.kind) {
            TextLink.Kind.Web -> Intent(Intent.ACTION_VIEW, link.target.toUri()).addCategory(Intent.CATEGORY_BROWSABLE)
            TextLink.Kind.Email -> Intent(Intent.ACTION_SENDTO, Uri.fromParts("mailto", link.target, null))
            TextLink.Kind.Phone -> return dial(context, link.target)
        }
    try {
        context.startActivity(intent)
    } catch (e: ActivityNotFoundException) {
        // Nothing on this phone opens that kind of link.
    }
}

/** ACTION_DIAL opens the dialer with the number filled in, so Bubble needs no call permission. */
fun dial(
    context: Context,
    number: String,
) {
    try {
        context.startActivity(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null)))
    } catch (e: ActivityNotFoundException) {
        // No dialer on this phone: the tap does nothing.
    }
}

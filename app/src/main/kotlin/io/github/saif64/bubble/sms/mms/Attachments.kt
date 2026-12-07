package io.github.saif64.bubble.sms.mms

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.provider.ContactsContract
import java.io.ByteArrayOutputStream
import java.io.IOException

/** The photo as a JPEG small enough for [maxBytes], upright, or null if it can't be read or shrunk enough. */
fun imagePart(
    resolver: ContentResolver,
    uri: Uri,
    maxBytes: Int,
): MmsPart? =
    try {
        var width = 1280
        var result: MmsPart? = null
        while (result == null && width >= 320) {
            val bitmap =
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    if (info.size.width > width) decoder.setTargetSize(width, info.size.height * width / info.size.width)
                }
            result =
                listOf(85, 70, 55)
                    .asSequence()
                    .map { quality -> ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, quality, it) } }
                    .firstOrNull { it.size() <= maxBytes }
                    ?.let { MmsPart("image/jpeg", it.toByteArray(), name = "photo.jpg") }
            width /= 2
        }
        result
    } catch (e: IOException) {
        null
    } catch (e: SecurityException) {
        null
    }

/** A picked contact as a vCard, or null if it can't be read. */
fun contactPart(
    resolver: ContentResolver,
    contact: Uri,
): MmsPart? {
    val key =
        resolver
            .query(contact, arrayOf(ContactsContract.Contacts.LOOKUP_KEY), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null } ?: return null
    return try {
        resolver
            .openInputStream(Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_VCARD_URI, key))
            ?.use { MmsPart("text/x-vCard", it.readBytes(), name = "contact.vcf") }
    } catch (e: IOException) {
        null
    }
}

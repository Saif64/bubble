package io.github.saif64.bubble.data

import android.Manifest
import android.content.ContentResolver
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract.PhoneLookup
import java.util.concurrent.ConcurrentHashMap

data class ContactInfo(
    val name: String?,
    val photoUri: String?,
)

/** Resolves phone numbers to contact names and photos. Falls back to the raw number without contacts permission. */
class ContactLookup(
    private val context: Context,
    private val resolver: ContentResolver = context.contentResolver,
) {
    private val cache = ConcurrentHashMap<String, ContactInfo>()

    fun find(address: String): ContactInfo {
        if (!hasPermission()) return ContactInfo(null, null)
        return cache.getOrPut(address) { query(address) }
    }

    fun clear() = cache.clear()

    private fun hasPermission() = context.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    private fun query(address: String): ContactInfo {
        if (address.isBlank()) return ContactInfo(null, null)
        val uri = Uri.withAppendedPath(PhoneLookup.CONTENT_FILTER_URI, Uri.encode(address))
        resolver.query(uri, arrayOf(PhoneLookup.DISPLAY_NAME, PhoneLookup.PHOTO_THUMBNAIL_URI), null, null, null)?.use { c ->
            if (c.moveToFirst()) return ContactInfo(c.getString(0), c.getString(1))
        }
        return ContactInfo(null, null)
    }
}

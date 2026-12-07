package io.github.saif64.bubble.data

import android.Manifest
import android.content.ContentResolver
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.net.Uri
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.Contacts
import android.provider.ContactsContract.PhoneLookup
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import java.text.Collator
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

data class ContactInfo(
    val name: String?,
    val photoUri: String?,
    /** The number's type, like "Mobile". */
    val label: String? = null,
    /** The contact itself, for Android's contact editor. */
    val contactUri: Uri? = null,
)

/** One phone number of a contact, for picking recipients. [label] is the number's type, like "Mobile". */
data class ContactHit(
    val name: String,
    val number: String,
    val label: String,
    val photoUri: String?,
)

/** Resolves phone numbers to contact names and photos. Falls back to the raw number without contacts permission. */
class ContactLookup(
    private val context: Context,
    private val resolver: ContentResolver = context.contentResolver,
) {
    private val cache = ConcurrentHashMap<String, ContactInfo>()
    private val changed = MutableStateFlow(0)

    /** Bumped whenever looked-up names and photos are dropped, so lists showing them can reload. */
    val version: StateFlow<Int> = changed

    private val watching = AtomicBoolean(false)
    private val observer =
        object : ContentObserver(null) {
            override fun onChange(selfChange: Boolean) = clear()
        }

    fun find(address: String): ContactInfo {
        if (!hasPermission()) return ContactInfo(null, null)
        // Watched only once the permission is held: the contacts provider refuses observers without it.
        if (watching.compareAndSet(false, true)) resolver.registerContentObserver(Contacts.CONTENT_URI, true, observer)
        return cache.getOrPut(address) { query(address) }
    }

    fun clear() {
        cache.clear()
        changed.update { it + 1 }
    }

    /** Looks [address] up again next time, after it was edited in Android's contact editor. */
    fun forget(address: String) {
        cache.remove(address)
    }

    /**
     * Contacts whose name or number matches [query] (all of them for a blank query), one row per number,
     * sorted by name for the device's language (spec §9). Empty without contacts permission.
     */
    fun search(query: String): List<ContactHit> {
        if (!hasPermission()) return emptyList()
        val uri = if (query.isBlank()) Phone.CONTENT_URI else Uri.withAppendedPath(Phone.CONTENT_FILTER_URI, Uri.encode(query.trim()))
        return hits(uri).distinctBy { it.name to it.number.filter(Char::isDigit) }.sortedWith(compareBy(Collator.getInstance()) { it.name })
    }

    /** The number the user chose in the system contact picker (Bubble gets read access to that one row). */
    fun picked(uri: Uri): ContactHit? = hits(uri).firstOrNull()

    private fun hits(uri: Uri): List<ContactHit> {
        val result = mutableListOf<ContactHit>()
        val projection = arrayOf(Phone.DISPLAY_NAME, Phone.NUMBER, Phone.TYPE, Phone.LABEL, Phone.PHOTO_THUMBNAIL_URI)
        try {
            resolver.query(uri, projection, null, null, null)?.use { c ->
                while (c.moveToNext()) {
                    val number = c.getString(1) ?: continue
                    val label = Phone.getTypeLabel(context.resources, c.getInt(2), c.getString(3)).toString()
                    result += ContactHit(c.getString(0) ?: number, number, label, c.getString(4))
                }
            }
        } catch (e: SecurityException) {
            // Permission was revoked, or the picker's grant has expired: no contacts rather than a crash.
        }
        return result
    }

    private fun hasPermission() = context.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    private fun query(address: String): ContactInfo {
        if (address.isBlank()) return ContactInfo(null, null)
        val uri = Uri.withAppendedPath(PhoneLookup.CONTENT_FILTER_URI, Uri.encode(address))
        val projection =
            arrayOf(
                PhoneLookup.DISPLAY_NAME,
                PhoneLookup.PHOTO_THUMBNAIL_URI,
                PhoneLookup.TYPE,
                PhoneLookup.LABEL,
                PhoneLookup._ID,
                PhoneLookup.LOOKUP_KEY,
            )
        resolver.query(uri, projection, null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val label = Phone.getTypeLabel(context.resources, c.getInt(2), c.getString(3)).toString()
                return ContactInfo(c.getString(0), c.getString(1), label, Contacts.getLookupUri(c.getLong(4), c.getString(5)))
            }
        }
        return ContactInfo(null, null)
    }
}

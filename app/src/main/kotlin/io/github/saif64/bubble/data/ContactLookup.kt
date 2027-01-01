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

/** Two ways of writing one number: "+8801712345678" and "01712-345678" are the same, and a short code is only itself. */
internal fun sameNumber(
    one: String,
    other: String,
): Boolean {
    val (short, long) = listOf(one.filter(Char::isDigit), other.filter(Char::isDigit)).sortedBy { it.length }
    if (short == long) return short.isNotEmpty()
    // Without its leading 0, as after a country code.
    val own = short.trimStart('0')
    return own.length >= MATCHED_DIGITS && long.endsWith(own) && long.dropLast(own.length).trimStart('0').length <= COUNTRY_DIGITS
}

/** Two numbers can only be the same when they end in the same this many digits; Android compares callers by as many. */
private const val MATCHED_DIGITS = 7
private const val COUNTRY_DIGITS = 3

/** Every saved number, for naming a whole list of chats without asking Android once for each. */
internal class PhoneBook<T>(
    saved: List<Pair<String, T>>,
) {
    private val byKey = saved.groupBy { (number, _) -> keyOf(number) }

    fun find(address: String): T? {
        val near = byKey[keyOf(address)].orEmpty()
        val digits = address.filter(Char::isDigit)
        return when {
            address.any(Char::isLetter) -> near.firstOrNull()
            digits.isEmpty() -> null
            else -> near.firstOrNull { it.first.filter(Char::isDigit) == digits } ?: near.firstOrNull { sameNumber(it.first, address) }
        }?.second
    }

    /** A number's last digits. A sender name stays as it is written: Android would read it as digits on a keypad. */
    private fun keyOf(address: String) =
        if (address.any(Char::isLetter)) address.trim().lowercase() else address.filter(Char::isDigit).takeLast(MATCHED_DIGITS)
}

/** Resolves phone numbers to contact names and photos. Falls back to the raw number without contacts permission. */
class ContactLookup(
    private val context: Context,
    private val resolver: ContentResolver = context.contentResolver,
) {
    private val cache = ConcurrentHashMap<String, ContactInfo>()
    private val changed = MutableStateFlow(0)

    /** Everyone saved, once a whole list has needed names; null again after contacts change. */
    @Volatile private var book: PhoneBook<ContactInfo>? = null

    /** Bumped whenever looked-up names and photos are dropped, so lists showing them can reload. */
    val version: StateFlow<Int> = changed

    private val watching = AtomicBoolean(false)
    private val observer =
        object : ContentObserver(null) {
            override fun onChange(selfChange: Boolean) = clear()
        }

    fun find(address: String): ContactInfo {
        if (!hasPermission()) return NOBODY
        watch()
        return cache.getOrPut(address) {
            val all = book
            if (all == null) query(address) else all.find(address) ?: NOBODY
        }
    }

    /**
     * Reads every saved number in one go, so naming the inbox's chats doesn't ask Android about each: with 600 chats
     * that was 600 questions, on every start and after every change to any contact.
     */
    fun readAll() {
        if (book != null || !hasPermission()) return
        watch()
        val before = changed.value
        val everyone = PhoneBook(everyone() ?: return)
        // Contacts that changed meanwhile are read again by whoever follows [version].
        if (changed.value == before) book = everyone
    }

    fun clear() {
        book = null
        cache.clear()
        changed.update { it + 1 }
    }

    /** Looks [address] up now, after it was edited in Android's contact editor. Off the main thread only. */
    fun refresh(address: String) {
        if (hasPermission()) cache[address] = query(address)
    }

    /** Watched only once the permission is held: the contacts provider refuses observers without it. */
    private fun watch() {
        if (watching.compareAndSet(false, true)) resolver.registerContentObserver(Contacts.CONTENT_URI, true, observer)
    }

    private fun everyone(): List<Pair<String, ContactInfo>>? {
        val projection =
            arrayOf(
                Phone.NUMBER,
                Phone.DISPLAY_NAME,
                Phone.PHOTO_THUMBNAIL_URI,
                Phone.TYPE,
                Phone.LABEL,
                Phone.CONTACT_ID,
                Phone.LOOKUP_KEY,
            )
        return try {
            resolver.query(Phone.CONTENT_URI, projection, null, null, null)?.use { c ->
                buildList {
                    while (c.moveToNext()) {
                        val number = c.getString(0) ?: continue
                        val label = Phone.getTypeLabel(context.resources, c.getInt(3), c.getString(4)).toString()
                        val contact = Contacts.getLookupUri(c.getLong(5), c.getString(6))
                        add(number to ContactInfo(c.getString(1), c.getString(2), label, contact))
                    }
                }
            }
        } catch (e: SecurityException) {
            // Permission was revoked a moment ago: each number is asked about by itself, and gets no name.
            null
        }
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
        if (address.isBlank()) return NOBODY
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
        return NOBODY
    }

    private companion object {
        val NOBODY = ContactInfo(null, null)
    }
}

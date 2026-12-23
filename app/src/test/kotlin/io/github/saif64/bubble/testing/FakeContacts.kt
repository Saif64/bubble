package io.github.saif64.bubble.testing

import android.Manifest
import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.provider.ContactsContract
import android.provider.ContactsContract.PhoneLookup
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowContentResolver

/** Enough of Android's contacts to look a number up by itself. */
class FakeContacts : ContentProvider() {
    /** Names by number, spelled as the texts spell it. */
    val names = mutableMapOf<String, String>()

    override fun onCreate() = true

    override fun getType(uri: Uri): String? = null

    override fun query(
        uri: Uri,
        projection: Array<String>?,
        selection: String?,
        selectionArgs: Array<String>?,
        sortOrder: String?,
    ): Cursor {
        val columns = projection.orEmpty()
        val cursor = MatrixCursor(columns)
        val name = names[uri.lastPathSegment] ?: return cursor
        cursor.addRow(
            columns.map {
                when (it) {
                    PhoneLookup.DISPLAY_NAME -> name
                    PhoneLookup._ID -> 1L
                    PhoneLookup.LOOKUP_KEY -> "key"
                    else -> null
                }
            },
        )
        return cursor
    }

    override fun insert(
        uri: Uri,
        values: ContentValues?,
    ): Uri? = null

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<String>?,
    ) = 0

    override fun delete(
        uri: Uri,
        selection: String?,
        selectionArgs: Array<String>?,
    ) = 0

    companion object {
        /** Puts empty contacts behind Android's, with Bubble allowed to read them. */
        fun install(): FakeContacts {
            shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(Manifest.permission.READ_CONTACTS)
            return FakeContacts().also { ShadowContentResolver.registerProviderInternal(ContactsContract.AUTHORITY, it) }
        }
    }
}

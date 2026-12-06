package io.github.saif64.bubble.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** What swiping an inbox row does (screen 16). Delete always asks first. */
enum class SwipeAction { Pin, Read, Mute, Delete, Off }

/** App-wide settings (spec §8: Preferences DataStore). Defaults are the approved mockups'. */
data class AppSettings(
    val swipeRight: SwipeAction = SwipeAction.Pin,
    val swipeLeft: SwipeAction = SwipeAction.Delete,
    /** Reactions go to the other person as iOS-style text ("Loved “…”"); off keeps them on this phone. */
    val reactionsAsText: Boolean = true,
    val deliveryReports: Boolean = true,
)

private val Context.store: DataStore<Preferences> by preferencesDataStore("settings")

class SettingsRepository(
    context: Context,
) {
    private val store = context.store

    val settings: Flow<AppSettings> =
        store.data.map { p ->
            AppSettings(
                swipeRight = p[SWIPE_RIGHT]?.let(::swipe) ?: SwipeAction.Pin,
                swipeLeft = p[SWIPE_LEFT]?.let(::swipe) ?: SwipeAction.Delete,
                reactionsAsText = p[REACTIONS_AS_TEXT] ?: true,
                deliveryReports = p[DELIVERY_REPORTS] ?: true,
            )
        }

    suspend fun setSwipe(
        right: Boolean,
        action: SwipeAction,
    ) = store.edit { it[if (right) SWIPE_RIGHT else SWIPE_LEFT] = action.name }

    suspend fun setReactionsAsText(on: Boolean) = store.edit { it[REACTIONS_AS_TEXT] = on }

    suspend fun setDeliveryReports(on: Boolean) = store.edit { it[DELIVERY_REPORTS] = on }

    private fun swipe(name: String) = SwipeAction.entries.find { it.name == name }

    private companion object {
        val SWIPE_RIGHT = stringPreferencesKey("swipe_right")
        val SWIPE_LEFT = stringPreferencesKey("swipe_left")
        val REACTIONS_AS_TEXT = booleanPreferencesKey("reactions_as_text")
        val DELIVERY_REPORTS = booleanPreferencesKey("delivery_reports")
    }
}

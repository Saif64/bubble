package io.github.saif64.bubble.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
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
    /** Smart inbox categories (screen 17); one switched off files its texts under People. */
    val smartCodes: Boolean = true,
    val smartMoney: Boolean = true,
    val smartPromos: Boolean = true,
    val smartUnknown: Boolean = true,
    /** Codes delete themselves this long after arriving; 0 = never (spec §17: 24 h by default). */
    val codeHours: Int = 24,
    /** Promos delete themselves after this many days; 0 = never (30 by default). */
    val promoDays: Int = 30,
    val promosOutOfInbox: Boolean = true,
    /** Cleanups stay paused until the user agrees once per kind (spec §12). */
    val codeCleanupAgreed: Boolean = false,
    val promoCleanupAgreed: Boolean = false,
    /** What auto-deletion removed, newest first: "6 Dec · 6 codes". */
    val deletionLog: List<String> = emptyList(),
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
                smartCodes = p[SMART_CODES] ?: true,
                smartMoney = p[SMART_MONEY] ?: true,
                smartPromos = p[SMART_PROMOS] ?: true,
                smartUnknown = p[SMART_UNKNOWN] ?: true,
                codeHours = p[CODE_HOURS] ?: 24,
                promoDays = p[PROMO_DAYS] ?: 30,
                promosOutOfInbox = p[PROMOS_OUT] ?: true,
                codeCleanupAgreed = p[CODE_AGREED] ?: false,
                promoCleanupAgreed = p[PROMO_AGREED] ?: false,
                deletionLog = p[DELETION_LOG]?.split('\n')?.filter(String::isNotEmpty).orEmpty(),
            )
        }

    /** Changes any settings at once, from their current values. */
    suspend fun update(change: (AppSettings) -> AppSettings) =
        store.edit { p ->
            val now = change(settings.first())
            p[SWIPE_RIGHT] = now.swipeRight.name
            p[SWIPE_LEFT] = now.swipeLeft.name
            p[REACTIONS_AS_TEXT] = now.reactionsAsText
            p[DELIVERY_REPORTS] = now.deliveryReports
            p[SMART_CODES] = now.smartCodes
            p[SMART_MONEY] = now.smartMoney
            p[SMART_PROMOS] = now.smartPromos
            p[SMART_UNKNOWN] = now.smartUnknown
            p[CODE_HOURS] = now.codeHours
            p[PROMO_DAYS] = now.promoDays
            p[PROMOS_OUT] = now.promosOutOfInbox
            p[CODE_AGREED] = now.codeCleanupAgreed
            p[PROMO_AGREED] = now.promoCleanupAgreed
            p[DELETION_LOG] = now.deletionLog.take(LOG_SIZE).joinToString("\n")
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
        val SMART_CODES = booleanPreferencesKey("smart_codes")
        val SMART_MONEY = booleanPreferencesKey("smart_money")
        val SMART_PROMOS = booleanPreferencesKey("smart_promos")
        val SMART_UNKNOWN = booleanPreferencesKey("smart_unknown")
        val CODE_HOURS = intPreferencesKey("code_hours")
        val PROMO_DAYS = intPreferencesKey("promo_days")
        val PROMOS_OUT = booleanPreferencesKey("promos_out_of_inbox")
        val CODE_AGREED = booleanPreferencesKey("code_cleanup_agreed")
        val PROMO_AGREED = booleanPreferencesKey("promo_cleanup_agreed")
        val DELETION_LOG = stringPreferencesKey("deletion_log")
        const val LOG_SIZE = 50
    }
}

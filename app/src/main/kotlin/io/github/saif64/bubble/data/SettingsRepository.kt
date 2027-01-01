package io.github.saif64.bubble.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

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
    /** Codes delete themselves this long after arriving; 0 = never, the default: only the user turns it on. */
    val codeHours: Int = 0,
    /** Promos delete themselves after this many days; 0 = never, the default. */
    val promoDays: Int = 0,
    val promosOutOfInbox: Boolean = true,
    /** What auto-deletion removed, newest first: "6 Dec · 6 codes". */
    val deletionLog: List<String> = emptyList(),
    /** Questions ticked off in Needs a reply, newest first: the chat and when its text came, "12:1766390400000" (v2.8). */
    val repliesDone: List<String> = emptyList(),
    // Appearance.
    val theme: ThemeMode = ThemeMode.Auto,
    /** Accent and own-bubble colour as ARGB; null is Bubble's green. */
    val accent: Int? = null,
    /** Index into the "Their bubbles" swatches. */
    val theirBubble: Int = 0,
    val textScale: Float = 1f,
    val highContrast: Boolean = false,
    /** 0 none, 1–4 the gradient presets, [WALLPAPER_PHOTO] the picked photo. */
    val wallpaper: Int = 0,
    val wallpaperDim: Float = 0.3f,
    val appIcon: Int = 0,
    val quickReplies: List<String> = DEFAULT_REPLIES,
    /** The SIM new messages go from; -1 follows the thread's last one, else the phone's default. */
    val sendFrom: Int = -1,
    val codeCopyButton: Boolean = true,
    val silentPromos: Boolean = true,
    val silentUnknown: Boolean = false,
    /** A money text that leaves a balance under [lowBalanceMinor] says so in its notification (v2.7). */
    val lowBalanceAlert: Boolean = true,
    val lowBalanceMinor: Long = DEFAULT_LOW_BALANCE,
    /** Balance jumps the user said they know about, by the id of the text after the jump. */
    val knownGaps: Set<Long> = emptySet(),
)

/** ৳2,000: under this a balance shows as low until the user picks their own line. */
const val DEFAULT_LOW_BALANCE = 200_000L

/**
 * A deletion window, 0 meaning never. v1.0.0 stored 24 h and 30 days but deleted only after a one-time yes
 * ([legacyAgreed]): a window the user agreed to keeps working, one they never agreed to becomes never.
 */
fun deletionWindow(
    stored: Int?,
    legacy: Int?,
    legacyAgreed: Boolean?,
    legacyDefault: Int,
): Int = stored ?: if (legacyAgreed == true) legacy ?: legacyDefault else 0

/** Screen 20's starting list. */
val DEFAULT_REPLIES = listOf("On my way 🚗", "Call you back in 5 minutes", "Can't talk now, text me", "পৌঁছে গেছি, ধন্যবাদ!")

enum class ThemeMode { Light, Dark, Black, Auto }

const val WALLPAPER_PHOTO = 5

private val Context.store: DataStore<Preferences> by preferencesDataStore("settings")

class SettingsRepository(
    context: Context,
    /** Lives as long as the app, for [latest]. */
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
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
                codeHours = deletionWindow(p[CODE_WINDOW], p[CODE_HOURS], p[CODE_AGREED], legacyDefault = 24),
                promoDays = deletionWindow(p[PROMO_WINDOW], p[PROMO_DAYS], p[PROMO_AGREED], legacyDefault = 30),
                promosOutOfInbox = p[PROMOS_OUT] ?: true,
                deletionLog = p[DELETION_LOG]?.split('\n')?.filter(String::isNotEmpty).orEmpty(),
                repliesDone = p[REPLIES_DONE]?.split('\n')?.filter(String::isNotEmpty).orEmpty(),
                theme = ThemeMode.entries.find { it.name == p[THEME] } ?: ThemeMode.Auto,
                accent = p[ACCENT],
                theirBubble = p[THEIR_BUBBLE] ?: 0,
                textScale = p[TEXT_SCALE] ?: 1f,
                highContrast = p[HIGH_CONTRAST] ?: false,
                wallpaper = p[WALLPAPER] ?: 0,
                wallpaperDim = p[WALLPAPER_DIM] ?: 0.3f,
                appIcon = p[APP_ICON] ?: 0,
                quickReplies = p[QUICK_REPLIES]?.split('\n')?.filter(String::isNotEmpty) ?: DEFAULT_REPLIES,
                sendFrom = p[SEND_FROM] ?: -1,
                codeCopyButton = p[CODE_COPY] ?: true,
                silentPromos = p[SILENT_PROMOS] ?: true,
                silentUnknown = p[SILENT_UNKNOWN] ?: false,
                lowBalanceAlert = p[LOW_BALANCE_ALERT] ?: true,
                lowBalanceMinor = p[LOW_BALANCE] ?: DEFAULT_LOW_BALANCE,
                knownGaps =
                    p[KNOWN_GAPS]
                        ?.split(',')
                        ?.mapNotNull(String::toLongOrNull)
                        ?.toSet()
                        .orEmpty(),
            )
        }

    /**
     * The settings as last read, null only until the file has been read once. A screen's first frame uses these, so
     * none is drawn with the defaults and then jumps to what the user chose.
     */
    val latest: StateFlow<AppSettings?> =
        // A file that can't be read mustn't keep the app from opening, or a code from being announced.
        settings.catch { emit(AppSettings()) }.stateIn(scope, SharingStarted.Eagerly, null)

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
            p[CODE_WINDOW] = now.codeHours
            p[PROMO_WINDOW] = now.promoDays
            p[PROMOS_OUT] = now.promosOutOfInbox
            p[DELETION_LOG] = now.deletionLog.take(LOG_SIZE).joinToString("\n")
            p[REPLIES_DONE] = now.repliesDone.take(LOG_SIZE).joinToString("\n")
            p[THEME] = now.theme.name
            val accent = now.accent
            if (accent == null) p.remove(ACCENT) else p[ACCENT] = accent
            p[THEIR_BUBBLE] = now.theirBubble
            p[TEXT_SCALE] = now.textScale
            p[HIGH_CONTRAST] = now.highContrast
            p[WALLPAPER] = now.wallpaper
            p[WALLPAPER_DIM] = now.wallpaperDim
            p[APP_ICON] = now.appIcon
            p[QUICK_REPLIES] = now.quickReplies.joinToString("\n") { it.replace('\n', ' ') }
            p[SEND_FROM] = now.sendFrom
            p[CODE_COPY] = now.codeCopyButton
            p[SILENT_PROMOS] = now.silentPromos
            p[SILENT_UNKNOWN] = now.silentUnknown
            p[LOW_BALANCE_ALERT] = now.lowBalanceAlert
            p[LOW_BALANCE] = now.lowBalanceMinor
            p[KNOWN_GAPS] =
                now.knownGaps
                    .toList()
                    .takeLast(KNOWN_GAPS_KEPT)
                    .joinToString(",")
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
        val CODE_WINDOW = intPreferencesKey("code_window_hours")
        val PROMO_WINDOW = intPreferencesKey("promo_window_days")
        val PROMOS_OUT = booleanPreferencesKey("promos_out_of_inbox")

        // v1.0.0's windows and agreements, read only to carry them over (see deletionWindow).
        val CODE_HOURS = intPreferencesKey("code_hours")
        val PROMO_DAYS = intPreferencesKey("promo_days")
        val CODE_AGREED = booleanPreferencesKey("code_cleanup_agreed")
        val PROMO_AGREED = booleanPreferencesKey("promo_cleanup_agreed")
        val DELETION_LOG = stringPreferencesKey("deletion_log")
        val REPLIES_DONE = stringPreferencesKey("replies_done")
        val THEME = stringPreferencesKey("theme")
        val ACCENT = intPreferencesKey("accent")
        val THEIR_BUBBLE = intPreferencesKey("their_bubble")
        val TEXT_SCALE = floatPreferencesKey("text_scale")
        val HIGH_CONTRAST = booleanPreferencesKey("high_contrast")
        val WALLPAPER = intPreferencesKey("wallpaper")
        val WALLPAPER_DIM = floatPreferencesKey("wallpaper_dim")
        val APP_ICON = intPreferencesKey("app_icon")
        val QUICK_REPLIES = stringPreferencesKey("quick_replies")
        val SEND_FROM = intPreferencesKey("send_from")
        val CODE_COPY = booleanPreferencesKey("code_copy_button")
        val SILENT_PROMOS = booleanPreferencesKey("silent_promos")
        val SILENT_UNKNOWN = booleanPreferencesKey("silent_unknown")
        val LOW_BALANCE_ALERT = booleanPreferencesKey("low_balance_alert")
        val LOW_BALANCE = longPreferencesKey("low_balance")
        val KNOWN_GAPS = stringPreferencesKey("known_gaps")
        const val LOG_SIZE = 50
        const val KNOWN_GAPS_KEPT = 200
    }
}

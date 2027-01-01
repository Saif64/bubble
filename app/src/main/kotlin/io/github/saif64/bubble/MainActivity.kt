package io.github.saif64.bubble

import android.Manifest
import android.app.UiModeManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.view.View
import android.view.ViewTreeObserver
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.edit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.saif64.bubble.data.AppSettings
import io.github.saif64.bubble.data.ThemeMode
import io.github.saif64.bubble.inbox.InboxTab
import io.github.saif64.bubble.inbox.InboxViewModel
import io.github.saif64.bubble.screen.Screens
import io.github.saif64.bubble.smart.SmartCategory
import io.github.saif64.bubble.sms.SmsRole
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Bubble's one activity: a view with every screen in it (ADR-018), and what only an activity can do. */
class MainActivity : ComponentActivity() {
    private val graph get() = (application as BubbleApp).graph
    private val prefs by lazy { getSharedPreferences(PREFS, MODE_PRIVATE) }
    private lateinit var screens: Screens
    private var settings: AppSettings? = null
    private var isDefault = false

    /** A screen asked for from outside while Bubble wasn't the SMS app yet: a chat, or a prefilled new message. */
    private var wanted: Route? = null

    private val askPermissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { graph.contacts.clear() }

    /**
     * Android 13+ blocks the SMS role for apps installed from a file until "Allow restricted settings" is on. The
     * request then just comes back without the role, so after one, the welcome screen explains the way out.
     */
    var blocked = false
        private set
    private val askRole =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            blocked = !SmsRole.isHeld(this)
            checkRole()
            if (isDefault) askPermissions.launch(RUNTIME_PERMISSIONS)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // After a restore the back stack already holds that screen; don't open it again.
        val kept = savedInstanceState?.getStringArrayList(KEY_STACK)
        if (kept == null) {
            wanted = routeOf(intent)?.let(::shownAs)
            tabOf(intent)?.let { graph.openTab.value = it }
        }
        isDefault = SmsRole.isHeld(this)
        val restored = kept?.let { BackStack.of(it).all }
        screens =
            Screens(this, graph, if (isDefault) restored ?: opening() else listOf(unwelcome()), savedInstanceState?.getBundle(KEY_SCREENS))
        setContentView(screens.view)
        lifecycleScope.launch { repeatOnLifecycle(Lifecycle.State.STARTED) { graph.keepIndexed() } }
        // Nothing is drawn with the default theme and then in the user's: Android's opening screen stays until then.
        holdFirstFrame { settings != null }
        lifecycleScope.launch {
            graph.settings.latest.filterNotNull().collect {
                settings = it
                dress()
                tellAndroid(it.theme)
            }
        }
        // The screens start reading now, rather than once the first frame is there.
        screens.changed()
    }

    /** What Bubble was opened for is its first screen: a notification's chat doesn't show the inbox on the way. */
    private fun opening() = listOfNotNull(Route.Inbox, wanted).distinct().also { wanted = null }

    /** A notification names one Android thread; it opens the chat that thread is shown in (ADR-008). */
    private fun shownAs(route: Route) =
        if (route is Route.Chat && SmsRole.isHeld(this)) Route.Chat(graph.conversations.primary(route.threadId)) else route

    private fun unwelcome() = if (prefs.getBoolean(KEY_WAS_DEFAULT, false)) Route.NotDefault else Route.Welcome

    /** The welcome or "no longer default" screen shows until Bubble holds the SMS role, then the app. */
    private fun checkRole() {
        val held = SmsRole.isHeld(this)
        if (held) prefs.edit { putBoolean(KEY_WAS_DEFAULT, true) }
        if (held != isDefault) {
            isDefault = held
            screens.stack.reset(if (held) opening() else listOf(unwelcome()))
        }
    }

    fun requestRole() = askRole.launch(SmsRole.requestIntent(this))

    override fun onResume() {
        super.onResume()
        checkRole()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        dress()
    }

    /** The screens in the chosen theme, with status and navigation bar icons that stay visible on it. */
    private fun dress() {
        val settings = settings ?: return
        val night = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        screens.dress(settings, night)
        val light = settings.theme == ThemeMode.Light || (settings.theme == ThemeMode.Auto && !night)
        val style = if (light) SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT) else SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        if (!isDefault) return
        outState.putStringArrayList(KEY_STACK, ArrayList(screens.stack.keys))
        outState.putBundle(KEY_SCREENS, screens.save())
    }

    override fun onDestroy() {
        super.onDestroy()
        screens.close()
    }

    /** Keeps Android's opening screen up until [ready], and never for longer than [HOLD_MS]. */
    private fun holdFirstFrame(ready: () -> Boolean) {
        val content = findViewById<View>(android.R.id.content)
        val end = SystemClock.uptimeMillis() + HOLD_MS
        content.viewTreeObserver.addOnPreDrawListener(
            object : ViewTreeObserver.OnPreDrawListener {
                override fun onPreDraw(): Boolean {
                    if (!ready() && SystemClock.uptimeMillis() < end) return false
                    content.viewTreeObserver.removeOnPreDrawListener(this)
                    return true
                }
            },
        )
    }

    /**
     * Android draws the screen an app opens with before any of the app runs, and draws date and time pickers itself. It
     * remembers the theme it is told here, so both match a theme chosen in Bubble rather than the phone's.
     */
    private fun tellAndroid(theme: ThemeMode) {
        val mode =
            when (theme) {
                ThemeMode.Light -> UiModeManager.MODE_NIGHT_NO

                ThemeMode.Dark, ThemeMode.Black -> UiModeManager.MODE_NIGHT_YES

                // For one app this means "as the phone".
                ThemeMode.Auto -> UiModeManager.MODE_NIGHT_AUTO
            }
        if (prefs.getInt(KEY_NIGHT, UiModeManager.MODE_NIGHT_AUTO) == mode) return
        getSystemService(UiModeManager::class.java).setApplicationNightMode(mode)
        prefs.edit { putInt(KEY_NIGHT, mode) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val route = routeOf(intent)?.let(::shownAs)
        if (isDefault) route?.let(screens.stack::show) else wanted = route
        tabOf(intent)?.let { graph.openTab.value = it }
    }

    override fun onStop() {
        super.onStop()
        // Out of sight, hidden messages lock again. Turning the phone isn't leaving.
        if (!isChangingConfigurations) graph.hidden.lock()
    }

    companion object {
        private const val EXTRA_THREAD_ID = "thread_id"
        private const val EXTRA_TAB = "tab"
        private const val HOLD_MS = 500L
        private val RUNTIME_PERMISSIONS =
            arrayOf(Manifest.permission.READ_CONTACTS, Manifest.permission.POST_NOTIFICATIONS, Manifest.permission.READ_PHONE_STATE)

        private const val PREFS = "bubble"
        private const val KEY_NIGHT = "night_mode"
        private const val KEY_WAS_DEFAULT = "was_default"
        private const val KEY_STACK = "stack"
        private const val KEY_SCREENS = "screens"

        /** The inbox tab [intent] asks for: the home-screen widget opens Money. */
        private fun tabOf(intent: Intent?): InboxTab? =
            intent?.getStringExtra(EXTRA_TAB)?.let { name ->
                InboxTab.entries.find {
                    it.name ==
                        name
                }
            }

        /** Opens Bubble's inbox on one tab, over whatever screen was open. Explicit, so only Bubble handles it. */
        fun openTab(
            context: Context,
            tab: InboxTab,
        ): Intent =
            Intent(context, MainActivity::class.java)
                .setAction(Intent.ACTION_VIEW)
                .putExtra(EXTRA_TAB, tab.name)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        /** The screen [intent] asks for: Bubble's own chat links, or `SENDTO` / `SEND` / `VIEW` from other apps. */
        fun routeOf(intent: Intent?): Route? {
            if (intent == null) return null
            if (tabOf(intent) != null) return Route.Inbox
            val thread = intent.getLongExtra(EXTRA_THREAD_ID, -1L)
            if (thread >= 0) return Route.Chat(thread)
            if (intent.action !in setOf(Intent.ACTION_SENDTO, Intent.ACTION_SEND, Intent.ACTION_VIEW)) return null
            val data = intent.data
            if (data == null && intent.action != Intent.ACTION_SEND) return null
            // sms:/smsto: links are opaque: "smsto:017…,018…?body=Hi".
            val part = data?.schemeSpecificPart.orEmpty()
            val to =
                part
                    .substringBefore('?')
                    .split(',', ';')
                    .map { it.trim() }
                    .filter(String::isNotEmpty)
            val linkBody =
                part
                    .substringAfter('?', "")
                    .split('&')
                    .firstOrNull { it.startsWith("body=") }
                    ?.removePrefix("body=")
            val body = intent.getStringExtra("sms_body") ?: intent.getStringExtra(Intent.EXTRA_TEXT) ?: linkBody?.let(Uri::decode)
            return Route.NewMessage(to, body.orEmpty())
        }

        /** Opens Bubble on one chat. Explicit, so only Bubble handles it. */
        fun openThread(
            context: Context,
            threadId: Long,
        ): Intent = Intent(context, MainActivity::class.java).setAction(Intent.ACTION_VIEW).putExtra(EXTRA_THREAD_ID, threadId)
    }
}

/** Bubble's App info page, where the ⋮ menu has "Allow restricted settings". */
internal fun openAppInfo(context: Context) {
    try {
        context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
    } catch (e: ActivityNotFoundException) {
        // No settings app: nothing to open.
    }
}

/** The inbox's ViewModel: the same one for as long as the activity lives, made by whoever asks first. */
internal fun ComponentActivity.inboxModel(graph: AppGraph): InboxViewModel {
    val res = applicationContext.resources
    val today = { DateTimeFormatter.ofPattern("d MMM", Locale.getDefault()).format(LocalDate.now()) }
    val factory =
        viewModelFactory {
            initializer {
                InboxViewModel(
                    graph.conversations,
                    graph.threadPrefs,
                    graph.messages,
                    graph.settings,
                    graph.smart,
                    graph.search,
                    graph.blocks,
                    graph.hidden,
                    graph.drafts.all(),
                    graph.scheduled().map { it.size },
                    { graph.contacts.find(it).name ?: it },
                    res.getString(R.string.time_yesterday),
                    { month -> res.getString(R.string.money_month, month) },
                    balances = graph::balances,
                    comingUp = graph::comingUp,
                    reminders = graph.reminders,
                    logLine = { kind, n ->
                        res.getQuantityString(if (kind == SmartCategory.Codes) R.plurals.log_codes else R.plurals.log_promos, n, today(), n)
                    },
                )
            }
        }
    return ViewModelProvider(this, factory)[InboxViewModel::class.java]
}

package io.github.saif64.bubble

import android.Manifest
import android.app.UiModeManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.view.View
import android.view.ViewTreeObserver
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.SeekableTransitionState
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.core.content.edit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.saif64.bubble.chat.ChatRoute
import io.github.saif64.bubble.chat.dial
import io.github.saif64.bubble.data.ThemeMode
import io.github.saif64.bubble.design.BubbleColors
import io.github.saif64.bubble.design.BubbleTheme
import io.github.saif64.bubble.design.LocalBackSwipe
import io.github.saif64.bubble.design.LocalHeroVisibility
import io.github.saif64.bubble.design.LocalPalette
import io.github.saif64.bubble.design.LocalSharedScope
import io.github.saif64.bubble.design.screenMotion
import io.github.saif64.bubble.design.swipeMotion
import io.github.saif64.bubble.hidden.Access
import io.github.saif64.bubble.hidden.HiddenRoute
import io.github.saif64.bubble.hidden.HideGuardSheet
import io.github.saif64.bubble.hidden.LockedRoute
import io.github.saif64.bubble.hidden.rememberAccess
import io.github.saif64.bubble.hidden.rememberHideGuard
import io.github.saif64.bubble.inbox.Filters
import io.github.saif64.bubble.inbox.InboxEvent
import io.github.saif64.bubble.inbox.InboxScreen
import io.github.saif64.bubble.inbox.InboxTab
import io.github.saif64.bubble.inbox.InboxViewModel
import io.github.saif64.bubble.newmessage.NewMessageRoute
import io.github.saif64.bubble.notify.copyText
import io.github.saif64.bubble.profile.MediaRoute
import io.github.saif64.bubble.profile.ProfileRoute
import io.github.saif64.bubble.schedule.ScheduledRoute
import io.github.saif64.bubble.search.SearchRoute
import io.github.saif64.bubble.settings.SettingsPageId
import io.github.saif64.bubble.settings.SettingsRoute
import io.github.saif64.bubble.smart.SmartCategory
import io.github.saif64.bubble.smartinbox.CodesRoute
import io.github.saif64.bubble.smartinbox.FeesRoute
import io.github.saif64.bubble.smartinbox.MoneyFileRoute
import io.github.saif64.bubble.smartinbox.MoneyRoute
import io.github.saif64.bubble.smartinbox.PaidServicesRoute
import io.github.saif64.bubble.sms.SmsRole
import io.github.saif64.bubble.welcome.NotDefaultScreen
import io.github.saif64.bubble.welcome.WelcomeScreen
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

class MainActivity : ComponentActivity() {
    /** A screen asked for from outside: a chat (notification, shortcut) or a prefilled new message (another app). */
    private var pending by mutableStateOf<Route?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        PerfLog.mark("activity create")
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val graph = (application as BubbleApp).graph
        // After a restore the back stack already holds that screen; don't open it again.
        if (savedInstanceState == null) {
            pending = routeOf(intent)
            tabOf(intent)?.let { graph.openTab.value = it }
        }
        lifecycleScope.launch { repeatOnLifecycle(Lifecycle.State.STARTED) { graph.keepIndexed() } }
        // The chats are read while the first frame is being made, rather than once it is on screen.
        if (SmsRole.isHeld(this)) lifecycleScope.launch { inboxModel(graph).state.first { !it.loading } }
        var themed = false
        // Nothing is drawn with the default theme and then in the user's: Android's opening screen stays until then.
        holdFirstFrame { themed }
        setContent {
            val read by graph.settings.latest.collectAsStateWithLifecycle()
            val settings = read ?: return@setContent
            SideEffect {
                if (!themed) PerfLog.mark("theme known, first composition")
                themed = true
            }
            LaunchedEffect(settings.theme) { tellAndroid(settings.theme) }
            BubbleTheme(settings) {
                SystemBarsFor(LocalPalette.current.light)
                BubbleRoot(graph, pending, onOpened = { pending = null })
            }
        }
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
        val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
        if (prefs.getInt(KEY_NIGHT, UiModeManager.MODE_NIGHT_AUTO) == mode) return
        getSystemService(UiModeManager::class.java).setApplicationNightMode(mode)
        prefs.edit { putInt(KEY_NIGHT, mode) }
    }

    override fun onRestart() {
        super.onRestart()
        PerfLog.base = SystemClock.uptimeMillis()
        PerfLog.mark("back on screen")
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        pending = routeOf(intent)
        tabOf(intent)?.let { (application as BubbleApp).graph.openTab.value = it }
    }

    override fun onStop() {
        super.onStop()
        // Out of sight, hidden messages lock again. Turning the phone isn't leaving.
        if (!isChangingConfigurations) (application as BubbleApp).graph.hidden.lock()
    }

    companion object {
        private const val EXTRA_THREAD_ID = "thread_id"
        private const val EXTRA_TAB = "tab"
        private const val HOLD_MS = 500L
        private const val KEY_NIGHT = "night_mode"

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

private val RuntimePermissions =
    arrayOf(Manifest.permission.READ_CONTACTS, Manifest.permission.POST_NOTIFICATIONS, Manifest.permission.READ_PHONE_STATE)

/** Shows the welcome or "no longer default" screen until Bubble holds the SMS role, then the app. */
@Composable
private fun BubbleRoot(
    graph: AppGraph,
    pending: Route?,
    onOpened: () -> Unit,
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(PREFS, 0) }
    var isDefault by remember { mutableStateOf(SmsRole.isHeld(context)) }
    LifecycleResumeEffect(Unit) {
        isDefault = SmsRole.isHeld(context)
        if (isDefault) prefs.edit { putBoolean(KEY_WAS_DEFAULT, true) }
        onPauseOrDispose { }
    }
    val askPermissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { graph.contacts.clear() }
    // Android 13+ blocks the SMS role for apps installed from a file until "Allow restricted settings" is on.
    // The request then just comes back without the role, so after one, the welcome screen explains the way out.
    var blocked by rememberSaveable { mutableStateOf(false) }
    val askRole =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            isDefault = SmsRole.isHeld(context)
            blocked = !isDefault
            if (isDefault) askPermissions.launch(RuntimePermissions)
        }
    val requestRole = { askRole.launch(SmsRole.requestIntent(context)) }

    when {
        !isDefault && prefs.getBoolean(KEY_WAS_DEFAULT, false) -> {
            NotDefaultScreen(onMakeDefault = requestRole)
        }

        !isDefault -> {
            WelcomeScreen(onSetDefault = requestRole, blocked = blocked, onOpenAppInfo = { openAppInfo(context) })
        }

        else -> {
            AppScreens(graph, pending, onOpened)
        }
    }
}

/** The app once Bubble is the default SMS app: a back stack of screens, each keeping its scroll and saved state. */
@Composable
private fun AppScreens(
    graph: AppGraph,
    pending: Route?,
    onOpened: () -> Unit,
) {
    // A notification names one Android thread; it opens the chat that thread is shown in (ADR-008).
    fun shownAs(route: Route) = (route as? Route.Chat)?.let { Route.Chat(graph.conversations.primary(it.threadId)) } ?: route

    // What Bubble was opened for is its first screen: a notification's chat doesn't show the inbox on the way.
    val first = remember { pending }
    val stack = rememberSaveable(saver = BackStack.Saver) { BackStack(listOfNotNull(Route.Inbox, first?.let(::shownAs)).distinct()) }
    LaunchedEffect(pending) {
        if (pending == null) return@LaunchedEffect
        if (pending !== first) stack.show(shownAs(pending))
        onOpened()
    }
    val saved = rememberSaveableStateHolder()
    val pop = {
        saved.removeState(stack.top.key)
        stack.pop()
    }
    // Back follows the finger (ADR-007): the swipe seeks the screen transition, letting go finishes or undoes it.
    val screens = remember { SeekableTransitionState(stack.top) }
    val transition = rememberTransition(screens, label = "screen")
    var swipe by remember { mutableStateOf<Float?>(null) }
    PredictiveBackHandler(enabled = stack.canPop) { events ->
        try {
            events.collect { swipe = it.progress }
            swipe = null
            pop()
        } catch (e: CancellationException) {
            swipe = null
            throw e
        }
    }
    val progress = swipe
    if (progress != null) {
        LaunchedEffect(progress) { stack.previous?.let { screens.seekTo(progress, it) } }
    } else {
        LaunchedEffect(stack.top) {
            if (screens.currentState != stack.top) {
                screens.animateTo(stack.top)
            } else if (screens.targetState != stack.top) {
                // A swipe let go of: play it back to where it started, then settle on the screen that stayed.
                val ms = (screens.fraction * transition.totalDurationNanos / 1_000_000).toInt()
                animate(screens.fraction, 0f, animationSpec = tween(ms)) { value, _ ->
                    launch { if (value > 0f) screens.seekTo(value) else screens.snapTo(stack.top) }
                }
            }
        }
    }
    SharedTransitionLayout(Modifier.background(BubbleColors.Background)) {
        transition.AnimatedContent(
            transitionSpec = { screenTransition(forward = stack.holds(initialState), initialState, targetState, swiping = swipe != null) },
            contentKey = { it.key },
        ) { route ->
            CompositionLocalProvider(
                LocalSharedScope provides this@SharedTransitionLayout,
                LocalHeroVisibility provides this,
                LocalBackSwipe provides { swipe != null },
            ) {
                saved.SaveableStateProvider(route.key) {
                    // Whichever way a hidden chat's screen was reached, the phone's lock comes first (ADR-014).
                    val access = rememberAccess(graph, route)
                    if (access != Access.Open) {
                        LockedRoute(graph, access, onLeave = { stack.popToRoot() })
                        return@SaveableStateProvider
                    }

                    // A screen that is already leaving takes no more taps: a second one on a chat opened it twice, and
                    // a second one on Back left two screens.
                    fun open(next: Route) {
                        if (stack.top == route) stack.push(next)
                    }
                    val back = { if (stack.top == route) pop() }
                    when (route) {
                        Route.Inbox -> {
                            val inbox = rememberInbox(graph)
                            val state by inbox.state.collectAsStateWithLifecycle()
                            val context = LocalContext.current
                            val appName = stringResource(R.string.app_name)
                            val guard = rememberHideGuard()
                            val openTab by graph.openTab.collectAsStateWithLifecycle()
                            InboxScreen(state, openTab = openTab, onTabOpened = { graph.openTab.value = null }, onEvent = { event ->
                                when (event) {
                                    is InboxEvent.Hide -> {
                                        guard.hide { inbox.onEvent(event) }
                                        if (guard.asking) inbox.onEvent(InboxEvent.CloseMenu)
                                    }

                                    is InboxEvent.CopyCode -> {
                                        copyText(context, appName, event.code, sensitive = true)
                                        inbox.onEvent(event)
                                    }

                                    is InboxEvent.Call -> {
                                        dial(context, event.number)
                                    }

                                    is InboxEvent.Open -> {
                                        open(Route.Chat(event.threadId))
                                    }

                                    InboxEvent.NewMessage -> {
                                        open(Route.NewMessage())
                                    }

                                    InboxEvent.Settings -> {
                                        open(Route.Settings())
                                    }

                                    is InboxEvent.OpenPage -> {
                                        open(event.page)
                                    }

                                    is InboxEvent.PickFilter -> {
                                        when (event.key) {
                                            SmartCategory.Codes.name -> {
                                                open(Route.Codes).also { inbox.onEvent(InboxEvent.CloseFilter) }
                                            }

                                            SmartCategory.Money.name -> {
                                                open(Route.Money).also { inbox.onEvent(InboxEvent.CloseFilter) }
                                            }

                                            Filters.SCHEDULED -> {
                                                open(Route.Scheduled).also { inbox.onEvent(InboxEvent.CloseFilter) }
                                            }

                                            Filters.HIDDEN -> {
                                                open(Route.Hidden).also { inbox.onEvent(InboxEvent.CloseFilter) }
                                            }

                                            else -> {
                                                inbox.onEvent(event)
                                            }
                                        }
                                    }

                                    InboxEvent.Search -> {
                                        open(Route.Search())
                                    }

                                    else -> {
                                        inbox.onEvent(event)
                                    }
                                }
                            })
                            Box(Modifier.fillMaxSize()) { HideGuardSheet(guard) }
                        }

                        is Route.Chat -> {
                            ChatRoute(
                                graph,
                                route.threadId,
                                onBack = back,
                                onProfile = { open(Route.Profile(route.threadId)) },
                                onForward = { open(Route.NewMessage(body = it)) },
                                onEditReplies = { open(Route.Settings(SettingsPageId.QuickReplies.key)) },
                            )
                        }

                        Route.Codes, Route.Money -> {
                            val inbox = rememberInbox(graph)
                            // The filter button goes back to the inbox with its menu open.
                            val filter = {
                                back()
                                inbox.onEvent(InboxEvent.Filter)
                            }
                            val chat = { id: Long -> open(Route.Chat(graph.conversations.primary(id))) }
                            if (route == Route.Codes) CodesRoute(graph, chat, back, filter) else MoneyRoute(graph, chat, back, filter)
                        }

                        Route.Fees -> {
                            FeesRoute(graph, onOpen = { open(Route.Chat(graph.conversations.primary(it))) }, onBack = back)
                        }

                        Route.PaidServices -> {
                            PaidServicesRoute(
                                graph,
                                onOpen = { open(Route.Chat(graph.conversations.primary(it))) },
                                onStop = { open(Route.NewMessage(listOf(it.number), it.text)) },
                                onBack = back,
                            )
                        }

                        Route.MoneyFile -> {
                            MoneyFileRoute(graph, onBack = back)
                        }

                        Route.Scheduled -> {
                            ScheduledRoute(graph, onBack = back)
                        }

                        Route.Hidden -> {
                            HiddenRoute(graph, onOpen = { open(Route.Chat(it)) }, onBack = back)
                        }

                        is Route.Search -> {
                            SearchRoute(graph, route.threadId.takeIf { it >= 0 }, onOpen = { open(Route.Chat(it)) }, onCancel = back)
                        }

                        is Route.Settings -> {
                            SettingsRoute(graph, route.page, onOpen = { open(Route.Settings(it)) }, onBack = back)
                        }

                        is Route.Profile -> {
                            ProfileRoute(
                                graph,
                                route.threadId,
                                onBack = back,
                                onSearch = { open(Route.Search(route.threadId)) },
                                onDeleted = { stack.popToRoot() },
                                onHidden = { stack.popToRoot() },
                                onMedia = { open(Route.Media(route.threadId)) },
                                onOpen = { open(Route.Chat(graph.conversations.primary(it))) },
                            )
                        }

                        is Route.Media -> {
                            MediaRoute(graph, route.threadId, onBack = back)
                        }

                        is Route.NewMessage -> {
                            NewMessageRoute(
                                graph,
                                route.key,
                                route.to,
                                route.body,
                                onClose = back,
                                onSent = { threadId ->
                                    saved.removeState(route.key)
                                    stack.replaceTop(Route.Chat(threadId))
                                },
                                onEditReplies = { open(Route.Settings(SettingsPageId.QuickReplies.key)) },
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Screens that grow out of what was tapped (New message, Search) cross-fade while their bounds move; the rest slide
 * over each other as on iOS, with the one underneath moving a quarter as far.
 */
private fun screenTransition(
    forward: Boolean,
    from: Route,
    to: Route,
    swiping: Boolean,
): ContentTransform {
    val slide = if (swiping) swipeMotion() else screenMotion(IntOffset.VisibilityThreshold)
    val fade = if (swiping) swipeMotion() else screenMotion<Float>()
    val grows = listOf(from, to).any { it is Route.NewMessage || it is Route.Search }
    return when {
        grows -> {
            fadeIn(fade) togetherWith fadeOut(fade)
        }

        forward -> {
            slideInHorizontally(slide) { it } togetherWith slideOutHorizontally(slide) { -it / 4 } + fadeOut(fade)
        }

        else -> {
            (slideInHorizontally(slide) { -it / 4 } + fadeIn(fade) togetherWith slideOutHorizontally(slide) { it })
                .apply { targetContentZIndex = -1f }
        }
    }
}

/** Status and navigation bar icons that stay visible on the chosen theme, whatever the system's is. */
@Composable
private fun ComponentActivity.SystemBarsFor(light: Boolean) {
    LaunchedEffect(light) {
        val style =
            if (light) {
                SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
            } else {
                SystemBarStyle.dark(Color.TRANSPARENT)
            }
        enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
    }
}

private const val PREFS = "bubble"
private const val KEY_WAS_DEFAULT = "was_default"

/** Bubble's App info page, where the ⋮ menu has "Allow restricted settings". */
private fun openAppInfo(context: Context) {
    try {
        context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
    } catch (e: ActivityNotFoundException) {
        // No settings app: nothing to open.
    }
}

/** The inbox's ViewModel, shared by the inbox and the Codes and Money screens (their filter button reopens its menu). */
@Composable
private fun rememberInbox(graph: AppGraph): InboxViewModel {
    val activity = LocalActivity.current as ComponentActivity
    return remember(activity) { activity.inboxModel(graph) }
}

/** The same one for as long as the activity lives, made by whoever asks first. */
private fun ComponentActivity.inboxModel(graph: AppGraph): InboxViewModel {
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

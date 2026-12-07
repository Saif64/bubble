package io.github.saif64.bubble

import android.Manifest
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.core.content.edit
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.saif64.bubble.chat.ChatRoute
import io.github.saif64.bubble.data.AppSettings
import io.github.saif64.bubble.design.BubbleColors
import io.github.saif64.bubble.design.BubbleTheme
import io.github.saif64.bubble.design.LocalHeroVisibility
import io.github.saif64.bubble.design.LocalPalette
import io.github.saif64.bubble.design.LocalSharedScope
import io.github.saif64.bubble.inbox.Filters
import io.github.saif64.bubble.inbox.InboxEvent
import io.github.saif64.bubble.inbox.InboxScreen
import io.github.saif64.bubble.inbox.InboxViewModel
import io.github.saif64.bubble.newmessage.NewMessageRoute
import io.github.saif64.bubble.profile.MediaRoute
import io.github.saif64.bubble.profile.ProfileRoute
import io.github.saif64.bubble.schedule.ScheduledRoute
import io.github.saif64.bubble.search.SearchRoute
import io.github.saif64.bubble.settings.SettingsPageId
import io.github.saif64.bubble.settings.SettingsRoute
import io.github.saif64.bubble.smart.SmartCategory
import io.github.saif64.bubble.smartinbox.CodesRoute
import io.github.saif64.bubble.smartinbox.MoneyRoute
import io.github.saif64.bubble.sms.SmsRole
import io.github.saif64.bubble.welcome.NotDefaultScreen
import io.github.saif64.bubble.welcome.WelcomeScreen
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

class MainActivity : ComponentActivity() {
    /** A screen asked for from outside: a chat (notification, shortcut) or a prefilled new message (another app). */
    private var pending by mutableStateOf<Route?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val graph = (application as BubbleApp).graph
        // After a restore the back stack already holds that screen; don't open it again.
        if (savedInstanceState == null) pending = routeOf(intent)
        setContent {
            val settings by graph.settings.settings.collectAsStateWithLifecycle(AppSettings())
            BubbleTheme(settings) {
                SystemBarsFor(LocalPalette.current.light)
                BubbleRoot(graph, pending, onOpened = { pending = null })
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        pending = routeOf(intent)
    }

    companion object {
        private const val EXTRA_THREAD_ID = "thread_id"

        /** The screen [intent] asks for: Bubble's own chat links, or `SENDTO` / `SEND` / `VIEW` from other apps. */
        fun routeOf(intent: Intent?): Route? {
            if (intent == null) return null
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
    val prefs = remember { context.getSharedPreferences("bubble", 0) }
    var isDefault by remember { mutableStateOf(SmsRole.isHeld(context)) }
    LifecycleResumeEffect(Unit) {
        isDefault = SmsRole.isHeld(context)
        if (isDefault) prefs.edit { putBoolean(KEY_WAS_DEFAULT, true) }
        graph.contacts.clear()
        onPauseOrDispose { }
    }
    val askPermissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { graph.contacts.clear() }
    val askRole =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            isDefault = SmsRole.isHeld(context)
            if (isDefault) askPermissions.launch(RuntimePermissions)
        }
    val requestRole = { askRole.launch(SmsRole.requestIntent(context)) }

    when {
        !isDefault && prefs.getBoolean(KEY_WAS_DEFAULT, false) -> {
            NotDefaultScreen(onMakeDefault = requestRole)
        }

        !isDefault -> {
            WelcomeScreen(onSetDefault = requestRole)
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
    val stack = rememberSaveable(saver = BackStack.Saver) { BackStack(listOf(Route.Inbox)) }
    LaunchedEffect(pending) {
        if (pending == null) return@LaunchedEffect
        if (stack.top != pending) stack.push(pending)
        onOpened()
    }
    val saved = rememberSaveableStateHolder()
    val back = {
        saved.removeState(stack.top.key)
        stack.pop()
    }
    BackHandler(enabled = stack.canPop, onBack = back)
    SharedTransitionLayout(Modifier.background(BubbleColors.Background)) {
        AnimatedContent(
            targetState = stack.top,
            transitionSpec = { screenTransition(forward = stack.holds(initialState), initialState, targetState) },
            contentKey = { it.key },
            label = "screen",
        ) { route ->
            CompositionLocalProvider(LocalSharedScope provides this@SharedTransitionLayout, LocalHeroVisibility provides this) {
                saved.SaveableStateProvider(route.key) {
                    when (route) {
                        Route.Inbox -> {
                            val inbox = inboxViewModel(graph)
                            val state by inbox.state.collectAsStateWithLifecycle()
                            InboxScreen(state, onEvent = { event ->
                                when (event) {
                                    is InboxEvent.Open -> {
                                        stack.push(Route.Chat(event.threadId))
                                    }

                                    InboxEvent.NewMessage -> {
                                        stack.push(Route.NewMessage())
                                    }

                                    InboxEvent.Settings -> {
                                        stack.push(Route.Settings())
                                    }

                                    is InboxEvent.PickFilter -> {
                                        when (event.key) {
                                            SmartCategory.Codes.name -> {
                                                stack
                                                    .push(
                                                        Route.Codes,
                                                    ).also { inbox.onEvent(InboxEvent.CloseFilter) }
                                            }

                                            SmartCategory.Money.name -> {
                                                stack
                                                    .push(
                                                        Route.Money,
                                                    ).also { inbox.onEvent(InboxEvent.CloseFilter) }
                                            }

                                            Filters.SCHEDULED -> {
                                                stack.push(Route.Scheduled).also { inbox.onEvent(InboxEvent.CloseFilter) }
                                            }

                                            else -> {
                                                inbox.onEvent(event)
                                            }
                                        }
                                    }

                                    InboxEvent.Search -> {
                                        stack.push(Route.Search())
                                    }

                                    else -> {
                                        inbox.onEvent(event)
                                    }
                                }
                            })
                        }

                        is Route.Chat -> {
                            ChatRoute(
                                graph,
                                route.threadId,
                                onBack = back,
                                onProfile = { stack.push(Route.Profile(route.threadId)) },
                                onForward = { stack.push(Route.NewMessage(body = it)) },
                                onEditReplies = { stack.push(Route.Settings(SettingsPageId.QuickReplies.key)) },
                            )
                        }

                        Route.Codes, Route.Money -> {
                            val inbox = inboxViewModel(graph)
                            // The filter button goes back to the inbox with its menu open.
                            val filter = {
                                back()
                                inbox.onEvent(InboxEvent.Filter)
                            }
                            val open = { id: Long -> stack.push(Route.Chat(id)) }
                            if (route == Route.Codes) CodesRoute(graph, open, back, filter) else MoneyRoute(graph, open, back, filter)
                        }

                        Route.Scheduled -> {
                            ScheduledRoute(graph, onBack = back)
                        }

                        is Route.Search -> {
                            SearchRoute(graph, route.threadId.takeIf { it >= 0 }, onOpen = { stack.push(Route.Chat(it)) }, onCancel = back)
                        }

                        is Route.Settings -> {
                            SettingsRoute(graph, route.page, onOpen = { stack.push(Route.Settings(it)) }, onBack = back)
                        }

                        is Route.Profile -> {
                            ProfileRoute(
                                graph,
                                route.threadId,
                                onBack = back,
                                onSearch = { stack.push(Route.Search(route.threadId)) },
                                onDeleted = { stack.popToRoot() },
                                onMedia = { stack.push(Route.Media(route.threadId)) },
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
                                onEditReplies = { stack.push(Route.Settings(SettingsPageId.QuickReplies.key)) },
                            )
                        }
                    }
                }
            }
        }
    }
}

private const val SLIDE_MS = 380

/**
 * Screens that grow out of what was tapped (New message, Search) cross-fade while their bounds move; the rest slide
 * over each other as on iOS, with the one underneath moving a quarter as far.
 */
private fun screenTransition(
    forward: Boolean,
    from: Route,
    to: Route,
): ContentTransform {
    fun <T> motion() = tween<T>(SLIDE_MS, easing = FastOutSlowInEasing)
    val grows = listOf(from, to).any { it is Route.NewMessage || it is Route.Search }
    return when {
        grows -> {
            fadeIn(motion()) togetherWith fadeOut(motion())
        }

        forward -> {
            slideInHorizontally(motion()) { it } togetherWith slideOutHorizontally(motion()) { -it / 4 } + fadeOut(motion())
        }

        else -> {
            (slideInHorizontally(motion()) { -it / 4 } + fadeIn(motion()) togetherWith slideOutHorizontally(motion()) { it })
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

private const val KEY_WAS_DEFAULT = "was_default"

/** The inbox's ViewModel, shared by the inbox and the Codes and Money screens (their filter button reopens its menu). */
@Composable
private fun inboxViewModel(graph: AppGraph): InboxViewModel {
    val yesterday = stringResource(R.string.time_yesterday)
    val res = LocalResources.current
    val today = { DateTimeFormatter.ofPattern("d MMM", Locale.getDefault()).format(LocalDate.now()) }
    return viewModel {
        InboxViewModel(
            graph.conversations,
            graph.threadPrefs,
            graph.messages,
            graph.settings,
            graph.smart,
            graph.scheduler.waiting().map { it.size },
            yesterday,
            hours = { res.getQuantityString(R.plurals.window_hours, it, it) },
            days = { res.getQuantityString(R.plurals.window_days, it, it) },
            logLine = { kind, n ->
                res.getQuantityString(
                    if (kind ==
                        SmartCategory.Codes
                    ) {
                        R.plurals.log_codes
                    } else {
                        R.plurals.log_promos
                    },
                    n,
                    today(),
                    n,
                )
            },
        )
    }
}

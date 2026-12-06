package io.github.saif64.bubble

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.edit
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.saif64.bubble.chat.ChatRoute
import io.github.saif64.bubble.design.BubbleTheme
import io.github.saif64.bubble.inbox.InboxEvent
import io.github.saif64.bubble.inbox.InboxScreen
import io.github.saif64.bubble.inbox.InboxViewModel
import io.github.saif64.bubble.sms.SmsRole
import io.github.saif64.bubble.welcome.NotDefaultScreen
import io.github.saif64.bubble.welcome.WelcomeScreen

class MainActivity : ComponentActivity() {
    /** A chat to open, from a notification or a conversation shortcut. */
    private var openThread by mutableStateOf<Long?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val graph = (application as BubbleApp).graph
        // After a restore the back stack already holds the chat; don't open it again.
        if (savedInstanceState == null) openThread = threadOf(intent)
        setContent {
            BubbleTheme { BubbleRoot(graph, openThread, onOpened = { openThread = null }) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openThread = threadOf(intent)
    }

    private fun threadOf(intent: Intent?) = intent?.getLongExtra(EXTRA_THREAD_ID, -1L)?.takeIf { it >= 0 }

    companion object {
        private const val EXTRA_THREAD_ID = "thread_id"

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
    openThread: Long?,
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
            AppScreens(graph, openThread, onOpened)
        }
    }
}

/** The app once Bubble is the default SMS app: a back stack of screens, each keeping its scroll and saved state. */
@Composable
private fun AppScreens(
    graph: AppGraph,
    openThread: Long?,
    onOpened: () -> Unit,
) {
    val stack = rememberSaveable(saver = BackStack.Saver) { BackStack(listOf(Route.Inbox)) }
    LaunchedEffect(openThread) {
        if (openThread == null) return@LaunchedEffect
        if (stack.top != Route.Chat(openThread)) stack.push(Route.Chat(openThread))
        onOpened()
    }
    val saved = rememberSaveableStateHolder()
    val back = {
        saved.removeState(stack.top.key)
        stack.pop()
    }
    BackHandler(enabled = stack.canPop, onBack = back)
    val route = stack.top
    saved.SaveableStateProvider(route.key) {
        when (route) {
            Route.Inbox -> {
                val yesterday = stringResource(R.string.time_yesterday)
                val inbox = viewModel { InboxViewModel(graph.conversations, yesterday) }
                val state by inbox.state.collectAsStateWithLifecycle()
                InboxScreen(state, onEvent = { if (it is InboxEvent.Open) stack.push(Route.Chat(it.threadId)) })
            }

            is Route.Chat -> {
                ChatRoute(graph, route.threadId, onBack = back)
            }
        }
    }
}

private const val KEY_WAS_DEFAULT = "was_default"

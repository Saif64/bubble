package io.github.saif64.bubble.hidden

import android.app.Activity
import android.app.KeyguardManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.hardware.biometrics.BiometricManager.Authenticators
import android.hardware.biometrics.BiometricPrompt
import android.os.CancellationSignal
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.saif64.bubble.AppGraph
import io.github.saif64.bubble.R
import io.github.saif64.bubble.Route
import io.github.saif64.bubble.design.BottomSheet
import io.github.saif64.bubble.design.BubbleColors
import io.github.saif64.bubble.design.BubbleIcons
import io.github.saif64.bubble.design.BubbleType
import io.github.saif64.bubble.design.EmptyState
import io.github.saif64.bubble.design.FloatingCircleButton
import io.github.saif64.bubble.design.PrimaryButton
import kotlinx.coroutines.withContext

/** The phone has a PIN, pattern or password, so there is something to lock Hidden with. */
private fun hasScreenLock(context: Context) = context.getSystemService(KeyguardManager::class.java).isDeviceSecure

/** Android's page for choosing a screen lock. */
private fun openLockSettings(context: Context) {
    val enroll =
        Intent(Settings.ACTION_BIOMETRIC_ENROLL)
            .putExtra(Settings.EXTRA_BIOMETRIC_AUTHENTICATORS_ALLOWED, Authenticators.DEVICE_CREDENTIAL)
    for (intent in listOf(enroll, Intent(Settings.ACTION_SECURITY_SETTINGS))) {
        try {
            return context.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            // Not on this phone: try the next page.
        }
    }
}

/** Android's own fingerprint, face or PIN prompt. Cancelled, it just goes away. */
private fun Activity.askToUnlock(onUnlocked: () -> Unit) {
    BiometricPrompt
        .Builder(this)
        .setTitle(getString(R.string.hidden_unlock_title))
        .setAllowedAuthenticators(Authenticators.BIOMETRIC_STRONG or Authenticators.DEVICE_CREDENTIAL)
        .build()
        .authenticate(
            CancellationSignal(),
            mainExecutor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onUnlocked()
            },
        )
}

/** Whether a screen may show: [Loading] until it is known if its chat is hidden, so nothing shows too early. */
enum class Access { Open, Locked, Loading }

/**
 * Whether [route] may show now (ADR-014). What is hidden needs the phone's lock, stays out of the recent-apps picture,
 * and locks again as soon as Bubble leaves the screen.
 */
@Composable
fun rememberAccess(
    graph: AppGraph,
    route: Route,
): Access {
    val threadId =
        when (route) {
            is Route.Chat -> route.threadId
            is Route.Profile -> route.threadId
            is Route.Media -> route.threadId
            is Route.Search -> route.threadId.takeIf { it >= 0 }
            else -> null
        }
    val hidden = if (threadId == null) route == Route.Hidden else rememberChatHidden(graph, threadId)
    // Not tied to the lifecycle: a screen coming back must never show its old frame first.
    val unlocked by graph.hidden.unlocked.collectAsState()
    if (hidden == true) {
        val activity = LocalActivity.current
        DisposableEffect(activity) {
            activity?.setRecentsScreenshotEnabled(false)
            onDispose { activity?.setRecentsScreenshotEnabled(true) }
        }
    }
    return when {
        hidden == null -> Access.Loading
        hidden && !unlocked -> Access.Locked
        else -> Access.Open
    }
}

@Composable
private fun rememberChatHidden(
    graph: AppGraph,
    threadId: Long,
): Boolean? {
    val hidden by produceState(graph.conversations.known(threadId)?.hidden, threadId) {
        graph.hidden.items().collect { marks ->
            value = withContext(graph.io) { graph.conversations.conversation(threadId)?.let(marks::hidesChat) ?: false }
        }
    }
    return hidden
}

/**
 * What shows while a screen may not. Going back from it is [onLeave]: the screens before may be locked as well, and
 * would each ask again.
 */
@Composable
fun LockedRoute(
    graph: AppGraph,
    access: Access,
    onLeave: () -> Unit,
) {
    if (access == Access.Locked) UnlockRoute(graph, onLeave) else Box(Modifier.fillMaxSize().background(BubbleColors.Background))
}

@Composable
private fun UnlockRoute(
    graph: AppGraph,
    onLeave: () -> Unit,
) {
    BackHandler(onBack = onLeave)
    val context = LocalContext.current
    val activity = LocalActivity.current
    var secure by remember { mutableStateOf(hasScreenLock(context)) }
    // Asked once by itself. Some phones show the PIN on a screen of its own, so asking on every resume would never end.
    var asked by rememberSaveable { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        secure = hasScreenLock(context)
        if (secure && !asked) {
            asked = true
            activity?.askToUnlock(graph.hidden::unlock)
        }
        onPauseOrDispose { }
    }
    UnlockScreen(
        secure,
        onUnlock = { if (secure) activity?.askToUnlock(graph.hidden::unlock) else openLockSettings(context) },
        onBack = onLeave,
    )
}

/** What stands in for something hidden until the phone's lock is opened. */
@Composable
fun UnlockScreen(
    secure: Boolean,
    onUnlock: () -> Unit,
    onBack: () -> Unit,
) {
    Column(
        Modifier.fillMaxSize().background(BubbleColors.Background).safeDrawingPadding(),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column {
            Box(Modifier.padding(start = 9.dp, top = 10.dp)) {
                FloatingCircleButton(BubbleIcons.Back, stringResource(R.string.chat_back), onBack, iconSize = 20.dp)
            }
            EmptyState(
                BubbleIcons.Lock,
                stringResource(R.string.hidden_locked_title),
                stringResource(if (secure) R.string.hidden_locked_body else R.string.hidden_needs_lock),
            )
        }
        PrimaryButton(
            stringResource(if (secure) R.string.hidden_unlock else R.string.hidden_set_lock),
            onUnlock,
            Modifier.padding(horizontal = 20.dp, vertical = 24.dp),
        )
    }
}

/** Hides only on a phone that can lock Hidden; on others it asks for a screen lock first. */
class HideGuard(
    private val context: Context,
) {
    var asking by mutableStateOf(false)
        private set

    fun hide(action: () -> Unit) {
        if (!hasScreenLock(context)) {
            asking = true
            return
        }
        action()
        // It just vanishes otherwise, so say where it went.
        Toast.makeText(context, R.string.hidden_done, Toast.LENGTH_LONG).show()
    }

    fun dismiss() {
        asking = false
    }
}

@Composable
fun rememberHideGuard(): HideGuard {
    val context = LocalContext.current
    return remember(context) { HideGuard(context) }
}

/** "Set a screen lock first", over the screen that asked to hide something. */
@Composable
fun BoxScope.HideGuardSheet(guard: HideGuard) {
    if (!guard.asking) return
    val context = LocalContext.current
    BottomSheet(onDismiss = guard::dismiss, title = stringResource(R.string.hidden_set_lock_title)) {
        Text(
            stringResource(R.string.hidden_needs_lock),
            style = BubbleType.Body.copy(textAlign = TextAlign.Center),
            color = BubbleColors.TextSecondary,
            modifier = Modifier.align(Alignment.CenterHorizontally).padding(horizontal = 24.dp, vertical = 8.dp),
        )
        PrimaryButton(
            stringResource(R.string.hidden_set_lock),
            {
                guard.dismiss()
                openLockSettings(context)
            },
            Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
    }
}

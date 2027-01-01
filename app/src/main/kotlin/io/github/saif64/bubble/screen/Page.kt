package io.github.saif64.bubble.screen

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import io.github.saif64.bubble.Route
import io.github.saif64.bubble.rust.Answer
import io.github.saif64.bubble.rust.Record
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

/** The kinds of screen there are. The order is that of `Page::new` in `rust/src/app/mod.rs`. */
internal enum class Kind {
    Blank,
    Inbox,
    Locked,
    Welcome,
    NotDefault,
    Chat,
    NewMessage,
    Search,
    Profile,
    Media,
    Settings,
    Codes,
    Money,
    Scheduled,
    Hidden,
    Fees,
    PaidServices,
    MoneyFile,
}

/**
 * Android's side of one screen on the back stack: it reads what there is to show, sends it to Rust, and does what is
 * tapped. It lives for as long as its screen is on the stack.
 */
internal abstract class Page(
    protected val screens: Screens,
    val route: Route,
    val kind: Kind,
) {
    protected val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    protected val activity get() = screens.activity
    protected val graph get() = screens.graph

    /** Sends each of [states] to the screen, for as long as Bubble can be seen. */
    protected fun <T> show(
        states: Flow<T>,
        pack: (T) -> Record,
    ) = scope.launch {
        activity.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            states.collect { screens.view.tell(Tell.State, route.key, pack(it)) }
        }
    }

    /** [what] was tapped; each screen has its own numbers. */
    abstract fun said(
        what: Int,
        with: Answer,
    )

    /** Starts reading. Called once the screen is there to be told. */
    abstract fun start()

    open fun close() = scope.cancel()

    /** Opens [next], unless this screen is already leaving: a second tap would open it twice. */
    protected fun open(next: Route) {
        if (screens.stack.top == route) screens.stack.push(next)
    }

    protected fun back() {
        if (screens.stack.top == route) screens.stack.pop()
    }
}

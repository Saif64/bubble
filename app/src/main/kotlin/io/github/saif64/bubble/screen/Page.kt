package io.github.saif64.bubble.screen

import android.graphics.Bitmap
import android.os.Bundle
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContract
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.saif64.bubble.Route
import io.github.saif64.bubble.rust.Answer
import io.github.saif64.bubble.rust.Record
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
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

/** What was tapped on the sheets that more than one screen has. The order is that of `Shared` in `rust/src/app/sheets.rs`. */
internal enum class Shared {
    LaterTime,
    LaterPick,
    LaterRepeat,
    LaterSave,
    LaterNow,
    LaterDelete,
    LaterClose,
    Photos,
    Camera,
    Contact,
    EditReplies,
    Coloured,
    Uncoloured,
    ;

    companion object {
        private const val FIRST = 1000

        fun of(what: Int): Shared? = entries.getOrNull(what - FIRST)
    }
}

/**
 * Android's side of one screen on the back stack: it reads what there is to show, sends it to Rust, and does what is
 * tapped. It lives for as long as its screen is on the stack.
 */
internal abstract class Page(
    val screens: Screens,
    val route: Route,
    val kind: Kind,
) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val activity get() = screens.activity
    val graph get() = screens.graph

    /** Whether any of it can be seen: it is on top, or a back swipe is uncovering it. */
    val seen = MutableStateFlow(false)

    /** Whether it is the screen on top. */
    val onTop = MutableStateFlow(false)
    private val models = ViewModelStore()

    /** What [save] gave when Android threw Bubble out of memory. */
    protected val kept: Bundle? = screens.kept(route.key)
    private val launchers = mutableListOf<ActivityResultLauncher<*>>()

    /** Its ViewModel, which goes when it does; one to [keep] is there again the next time the screen is opened. */
    protected inline fun <reified M : ViewModel> model(
        keep: Boolean = false,
        crossinline make: () -> M,
    ): M = ViewModelProvider.create(store(keep), viewModelFactory { initializer { make() } })[route.key, M::class]

    protected fun store(keep: Boolean) = if (keep) activity.viewModelStore else models

    /** Sends each of [states] to the screen while it can be seen: nothing is read for a screen under another. */
    protected fun <T> show(
        states: Flow<T>,
        pack: (T) -> Record,
    ) = scope.launch {
        activity.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            seen.collectLatest { seen -> if (seen) states.collect { tell(pack(it)) } }
        }
    }

    protected fun tell(state: Record) = screens.view.tell(Tell.State, route.key, state)

    /** Runs [work] for as long as the user is on this screen, and cancels it when they leave. */
    protected fun whileOpen(work: suspend CoroutineScope.() -> Unit) =
        scope.launch {
            activity.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                onTop.collectLatest { if (it) coroutineScope(work) }
            }
        }

    /**
     * Another app that is asked for something. Its answer comes back to the [name] of this screen even when Android
     * threw Bubble out of memory in the meantime.
     */
    fun <I, O> launcher(
        name: String,
        contract: ActivityResultContract<I, O>,
        answer: (O) -> Unit,
    ): ActivityResultLauncher<I> = activity.activityResultRegistry.register("${route.key}/$name", contract, answer).also(launchers::add)

    /** [what] was tapped; each screen has its own numbers. */
    abstract fun said(
        what: Int,
        with: Answer,
    )

    /** Starts reading. Called once the screen is there to be told. */
    abstract fun start()

    /** A receipt's picture, made for [screens] to share. */
    open fun drawn(picture: Bitmap) = Unit

    /** What to remember when Android throws Bubble out of memory; then it is in [kept]. */
    open fun save(): Bundle? = null

    fun close() {
        scope.cancel()
        launchers.forEach { it.unregister() }
        models.clear()
    }

    /** Opens [next], unless this screen is already leaving: a second tap would open it twice. */
    protected fun open(next: Route) {
        if (screens.stack.top == route) screens.stack.push(next)
    }

    protected fun back() {
        if (screens.stack.top == route) screens.stack.pop()
    }
}

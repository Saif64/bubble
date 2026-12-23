package io.github.saif64.bubble.inbox

import android.os.Looper
import io.github.saif64.bubble.BubbleApp
import io.github.saif64.bubble.testing.FakeTelephony
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

/** The inbox over a fake message store, through the app's own objects. */
abstract class InboxModelTest {
    protected val store = FakeTelephony.install()
    protected val graph = (RuntimeEnvironment.getApplication() as BubbleApp).graph
    private val scope = CoroutineScope(Dispatchers.Main)

    @After
    fun stop() = scope.cancel()

    /** Room must be read off the main thread, as in the app. */
    protected fun <T> io(block: suspend () -> T): T {
        var result: Result<T>? = null
        val worker = Thread { result = runCatching { runBlocking { block() } } }.apply { start() }
        while (worker.isAlive) {
            shadowOf(Looper.getMainLooper()).idle()
            worker.join(5)
        }
        return result!!.getOrThrow()
    }

    /** A fresh inbox on screen, reading everything from the start. */
    protected fun inbox(): InboxViewModel {
        io { graph.search.sync() }
        val vm =
            InboxViewModel(
                graph.conversations,
                graph.threadPrefs,
                graph.messages,
                graph.settings,
                graph.smart,
                graph.search,
                graph.blocks,
                graph.hidden,
                flowOf(emptyList()),
                flowOf(0),
                { it },
                "Yest.",
                { it },
                { _, _ -> "" },
                graph.reminders,
            )
        scope.launch { vm.state.collect {} }
        return vm
    }

    protected fun idle(ms: Long) {
        val until = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < until) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(5)
        }
    }
}

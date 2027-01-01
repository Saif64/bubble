package io.github.saif64.bubble.testing

import android.app.Activity
import android.content.Intent
import android.content.res.Configuration
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.HardwareRenderer
import android.graphics.PixelFormat
import android.graphics.RenderNode
import android.media.ImageReader
import android.os.SystemClock
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.ViewGroup
import android.widget.EditText
import androidx.activity.ComponentActivity
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.saif64.bubble.MainActivity
import io.github.saif64.bubble.R
import io.github.saif64.bubble.chat.ChatLook
import io.github.saif64.bubble.chat.ChatOver
import io.github.saif64.bubble.chat.ChatUiState
import io.github.saif64.bubble.chat.head
import io.github.saif64.bubble.chat.moneyPart
import io.github.saif64.bubble.chat.packed
import io.github.saif64.bubble.chat.rowsPart
import io.github.saif64.bubble.data.AppSettings
import io.github.saif64.bubble.data.ThemeMode
import io.github.saif64.bubble.inbox.InboxEvent
import io.github.saif64.bubble.inbox.InboxTab
import io.github.saif64.bubble.inbox.InboxUiState
import io.github.saif64.bubble.inbox.inboxEvent
import io.github.saif64.bubble.inbox.packed
import io.github.saif64.bubble.rust.Answer
import io.github.saif64.bubble.rust.Record
import io.github.saif64.bubble.rust.record
import io.github.saif64.bubble.screen.Kind
import io.github.saif64.bubble.screen.Said
import io.github.saif64.bubble.screen.ScreenView
import io.github.saif64.bubble.screen.Tell
import io.github.saif64.bubble.screen.Typed
import org.junit.rules.ExternalResource
import org.robolectric.Robolectric
import org.robolectric.RuntimeEnvironment
import org.robolectric.android.controller.ActivityController
import org.robolectric.shadows.ShadowChoreographer
import org.robolectric.shadows.ShadowLooper
import java.time.Duration
import java.util.concurrent.TimeUnit

/**
 * One of Bubble's screens in a window (ADR-018). A test sends it what its page would, and then looks at it, reads it as
 * a screen reader does, and taps on it. Time only passes while a test lets it ([pass], [settle]).
 */
class Stage : ExternalResource() {
    private var window: ActivityController<out Activity>? = null
    private var screens: ScreenView? = null
    internal val view get() = checkNotNull(screens) { "Nothing is open" }

    val res: Resources get() = RuntimeEnvironment.getApplication().resources

    override fun before() {
        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(FRAME_MS))
    }

    override fun after() {
        val view = screens
        window?.pause()?.stop()?.destroy()
        // All of Bubble closes its own.
        if (window?.get() !is MainActivity) view?.close()
        screens = null
        window = null
    }

    /** Opens the screen of this [kind] with [states]; [heard] gets what is tapped. */
    internal fun open(
        kind: Kind,
        vararg states: Record,
        fontScale: Float = 1f,
        settings: AppSettings = DARK,
        heard: (Int, Answer) -> Unit = { _, _ -> },
    ) {
        RuntimeEnvironment.setFontScale(fontScale)
        build = { kept ->
            val window = Robolectric.buildActivity(Activity::class.java).also { window = it }
            val activity = window.get()
            activity.setTheme(R.style.Theme_Bubble)
            window.create()
            val view = ScreenView(activity, kept) { _, what, with -> heard(what, with) }.also { screens = it }
            val night = activity.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
            view.dress(settings, night)
            view.tell(Tell.Stack, listOf(record(KEY, kind.ordinal)))
            tell(*states)
            activity.setContentView(view)
            window.start().resume().visible()
            settle()
        }
        build(null)
    }

    private var build: (ByteArray?) -> Unit = {}

    /** As when Android throws Bubble out of memory, and the user comes back to it. */
    fun reopen() {
        val kept = view.keep()
        after()
        build(kept)
    }

    /** There is something else to show, from the next frame on. */
    internal fun tell(vararg states: Record) = states.forEach { view.tell(Tell.State, KEY, it) }

    internal fun show(vararg states: Record) = tell(*states).also { settle() }

    /** Opens all of Bubble, as its icon does, or [intent]. */
    fun launch(intent: Intent = Intent(RuntimeEnvironment.getApplication(), MainActivity::class.java)) {
        val window = Robolectric.buildActivity(MainActivity::class.java, intent).also { window = it }
        window.setup()
        screens = window.get().findViewById<ViewGroup>(android.R.id.content).getChildAt(0) as ScreenView
    }

    /** Waits for what is read on other threads, until [words] are on the screen and everything lies still. */
    fun waitFor(words: String) {
        repeat(PATIENCE) {
            if (shows(words)) return settle()
            pass(FRAME_MS)
            Thread.sleep(5)
        }
        said(words)
    }

    /** A press of Back in the whole app. */
    fun back() {
        (window?.get() as ComponentActivity).onBackPressedDispatcher.onBackPressed()
        settle()
    }

    /** What is on the screen, as a screen reader is told it. */
    internal val all: List<Said> get() = view.accessibilityNodeProvider.all

    /** What says just [words], best of all something to press, or else the first thing that has them in what it says. */
    internal fun find(words: String): Said? =
        all.filter { it.words == words }.let { same -> same.find { it.clicks } ?: same.firstOrNull() } ?: all.find { words in it.words }

    internal fun said(words: String): Said =
        checkNotNull(find(words)) { "Nothing on the screen says \"$words\", only:\n" + all.joinToString("\n") { it.words } }

    fun shows(words: String) = find(words) != null

    /** The text field that says [words]. */
    fun field(words: String): EditText =
        (0 until view.childCount).map(view::getChildAt).filterIsInstance<EditText>().first { words in "${it.text}${it.hint}" }

    /** Taps in the middle of what says [words]; what comes of it is there after [settle]. */
    fun press(
        words: String,
        ms: Long = 50,
    ) = said(words).let { press(it, ms) }

    internal fun press(
        on: Said,
        ms: Long = 50,
    ) {
        val (x, y) = on.place.exactCenterX() to on.place.exactCenterY()
        finger(MotionEvent.ACTION_DOWN, x, y)
        pass(ms)
        finger(MotionEvent.ACTION_UP, x, y)
    }

    fun tap(words: String) = press(words).also { settle() }

    internal fun tap(on: Said) = press(on).also { settle() }

    fun hold(words: String) = press(words, LONG_PRESS_MS).also { settle() }

    /** Moves a finger from the middle of what says [words]. */
    fun swipe(
        words: String,
        across: Float = 0f,
        down: Float = 0f,
        ms: Long = 160,
    ) {
        val from = said(words).place
        val (x, y) = from.exactCenterX() to from.exactCenterY()
        val steps = (ms / FRAME_MS).toInt()
        finger(MotionEvent.ACTION_DOWN, x, y)
        repeat(steps) {
            pass(FRAME_MS)
            val share = (it + 1f) / steps
            finger(MotionEvent.ACTION_MOVE, x + across * share, y + down * share)
        }
        finger(MotionEvent.ACTION_UP, x + across, y + down)
        settle()
    }

    private var down = 0L

    private fun finger(
        what: Int,
        x: Float,
        y: Float,
    ) {
        val now = SystemClock.uptimeMillis()
        if (what == MotionEvent.ACTION_DOWN) down = now
        val event = MotionEvent.obtain(down, now, what, x, y, 0)
        view.dispatchTouchEvent(event)
        event.recycle()
    }

    /** Presses a key of a real keyboard; [held] is as long as it takes to repeat. */
    fun key(
        code: Int,
        held: Boolean = false,
    ) {
        val now = SystemClock.uptimeMillis()
        view.dispatchKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, code, 0))
        if (held) view.dispatchKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, code, 1))
        view.dispatchKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, code, 0))
        settle()
    }

    /** Lets [ms] pass, a frame at a time. */
    fun pass(ms: Long) = repeat((ms / FRAME_MS).toInt().coerceAtLeast(1)) { ShadowLooper.idleMainLooper(FRAME_MS, TimeUnit.MILLISECONDS) }

    /** Lets whatever moves come to rest. */
    fun settle() = pass(SETTLED_MS)

    private fun picture(): Bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888).also { view.draw(Canvas(it)) }

    /** Drawn by Android's hardware renderer, as on a phone: a blur is only there then. */
    private fun rendered(): Bitmap {
        val (w, h) = view.width to view.height
        val node = RenderNode("screen").apply { setPosition(0, 0, w, h) }
        view.draw(node.beginRecording())
        node.endRecording()
        ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 1).use { reader ->
            val renderer = HardwareRenderer()
            renderer.setSurface(reader.surface)
            renderer.setContentRoot(node)
            renderer.createRenderRequest().setWaitForPresent(true).syncAndDraw()
            renderer.destroy()
            return reader.acquireNextImage().use { image ->
                val (pixels) = image.planes
                val picture = Bitmap.createBitmap(pixels.rowStride / pixels.pixelStride, h, Bitmap.Config.ARGB_8888)
                picture.copyPixelsFromBuffer(pixels.buffer)
                Bitmap.createBitmap(picture, 0, 0, w, h)
            }
        }
    }

    /** Compares the screen with the approved picture that has the test's name (ADR-004). */
    fun snap(blurred: Boolean = false) = (if (blurred) rendered() else picture()).captureRoboImage()

    /** The same, of a screen that is opened for it. */
    internal fun snap(
        kind: Kind,
        vararg states: Record,
        fontScale: Float = 1f,
        settings: AppSettings = DARK,
        blurred: Boolean = false,
    ) {
        open(kind, *states, fontScale = fontScale, settings = settings)
        snap(blurred)
    }

    /** Opens the inbox; [events] gets what is tapped. */
    internal fun inbox(
        state: InboxUiState,
        tab: InboxTab = InboxTab.ForYou,
        fontScale: Float = 1f,
        settings: AppSettings = DARK,
        events: (InboxEvent) -> Unit = {},
    ) {
        open(Kind.Inbox, state.packed(res), fontScale = fontScale, settings = settings) { what, with ->
            inboxEvent(what, with, state)?.let(events)
        }
        if (tab != InboxTab.ForYou) {
            view.tell(Tell.Tab, tab.ordinal)
            settle()
        }
    }

    internal fun inbox(state: InboxUiState) = show(state.packed(res))

    /** What [io.github.saif64.bubble.chat.ChatPage] sends for a chat. */
    internal fun chat(
        state: ChatUiState,
        draft: String = "",
        replies: List<String> = emptyList(),
        over: ChatOver = ChatOver(state.menu, state.deleting != null),
    ): Array<Record> =
        arrayOf(
            state.head(1, Typed.Words(draft, 1), ChatLook(replies)),
            rowsPart(state.rows),
            moneyPart(state.receipts, state.money),
            over.packed(res),
        )

    private companion object {
        const val KEY = "page"
        const val FRAME_MS = 16L
        const val LONG_PRESS_MS = 700L

        /** How many times, 5 ms apart, to look for what is read on other threads. */
        const val PATIENCE = 3_000

        /** Longer than anything on the screens moves. */
        const val SETTLED_MS = 1_600L
    }
}

/** Pictures are of the dark theme unless a test asks for another; the app itself follows the phone (v2.4). */
val DARK = AppSettings(theme = ThemeMode.Dark)
val LIGHT = AppSettings(theme = ThemeMode.Light)

const val PHONE_SMALL = "w360dp-h800dp-night-xxhdpi"
const val PHONE = "w412dp-h915dp-night-xxhdpi"

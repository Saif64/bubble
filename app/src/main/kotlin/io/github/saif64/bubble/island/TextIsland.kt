package io.github.saif64.bubble.island

import android.app.KeyguardManager
import android.content.Context
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Display
import android.view.Gravity
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowManager
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import io.github.saif64.bubble.R
import io.github.saif64.bubble.notify.copyText

/** What the island's buttons do, done the same way the notification's buttons do them. */
interface IslandActions {
    /** Sends [text] to [address] from the chat's SIM, then marks the chat read. */
    fun reply(
        threadId: Long,
        address: String,
        text: String,
    )

    fun markRead(threadIds: List<Long>)

    /** Opens the chat in Bubble. */
    fun open(threadId: Long)

    /** The SIM a reply goes from, by name; null with one SIM. Worked out off the main thread. */
    fun sim(
        threadId: Long,
        result: (String?) -> Unit,
    )
}

/** Where the front camera is, in pixels of the display. No cutout: a zero-sized spot in the status bar's middle. */
internal data class CameraSpot(
    /** From the display's horizontal centre. */
    val offsetX: Int,
    val centerY: Int,
    val width: Int,
    val height: Int,
)

/**
 * The text island (design of 16 Dec 2026): a new text wraps the front camera in a black pill, which opens into a
 * card with the text, Reply, Mark read and Open. It is a window over other apps ("Display over other apps"), shown
 * only when the user turned it on, never over the lock screen and never for a hidden chat; the notification is
 * still posted as the record and the lock-screen copy.
 *
 * [show] and [clear] may be called from any thread; everything else runs on the main thread.
 */
class TextIsland(
    private val context: Context,
    private val actions: IslandActions,
) {
    private val main = Handler(Looper.getMainLooper())

    /** A context for windows over other apps on the phone's own screen, made when first needed. */
    private val windowContext: Context by lazy {
        val display = context.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
        context.createWindowContext(display, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null)
    }
    private val windows: WindowManager get() = windowContext.getSystemService(WindowManager::class.java)

    internal var pending by mutableStateOf(emptyList<IslandText>())
        private set
    internal var phase by mutableStateOf(IslandPhase.Collapsed)
        private set

    /** The chat a reply is being typed to; kept while it is, even if the text is read meanwhile. */
    internal var replying by mutableStateOf<IslandText?>(null)
        private set
    internal var sim by mutableStateOf<String?>(null)
        private set
    internal var quickReplies by mutableStateOf(emptyList<String>())
        private set
    internal var copyButton by mutableStateOf(true)
        private set

    /** True while the card is open because "Show the whole text" opened it, not a tap. */
    internal var openedByItself by mutableStateOf(false)
        private set

    /** Counts arrivals, so the pill's 5 seconds start again with each new text. */
    internal var arrivals by mutableIntStateOf(0)
        private set
    internal var camera by mutableStateOf(CameraSpot(0, 0, 0, 0))
        private set
    internal val density: Float get() = context.resources.displayMetrics.density
    internal val draft = TextFieldState()

    private var frame: OverlayFrame? = null
    private var owner: OverlayOwner? = null

    /** Whether the island may show at all right now: the permission is granted and the phone is unlocked. */
    fun canShow(): Boolean =
        Settings.canDrawOverlays(context) && context.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked != true

    /** A new text for [text]'s chat. [wholeText] opens the card at once. */
    fun show(
        text: IslandText,
        wholeText: Boolean,
        replies: List<String>,
        copy: Boolean,
    ) {
        main.post {
            if (!canShow()) return@post
            val showing = frame != null
            pending = pending.with(text)
            quickReplies = replies
            copyButton = copy
            val next = phaseOnArrival(phase, showing, wholeText)
            openedByItself = next == IslandPhase.Expanded
            arrivals++
            setPhase(next)
        }
    }

    /** [threadId]'s texts were read, deleted or hidden: it leaves the island. */
    fun clear(threadId: Long) {
        main.post {
            if (pending.none { it.threadId == threadId }) return@post
            pending = pending.without(threadId)
            refresh()
        }
    }

    /** Swiped away: the texts stay unread and their notifications stay; the island goes until the next text. */
    internal fun dismiss() {
        pending = emptyList()
        replying = null
        setPhase(IslandPhase.Collapsed)
    }

    internal fun expand() {
        openedByItself = false
        setPhase(IslandPhase.Expanded)
    }

    /** The pill's 5 seconds, or an unasked-for card's time, are up. */
    internal fun toDot() {
        openedByItself = false
        setPhase(IslandPhase.Dot)
    }

    internal fun startReply(text: IslandText) {
        replying = text
        openedByItself = false
        sim = null
        actions.sim(text.threadId) { label -> main.post { if (replying?.threadId == text.threadId) sim = label } }
        setPhase(IslandPhase.Replying)
    }

    /** Back, or a tap outside, while replying: the card again, with the words kept for next time. */
    internal fun stopReply() {
        replying = null
        setPhase(if (pending.isEmpty()) IslandPhase.Collapsed else IslandPhase.Expanded)
    }

    internal fun send() {
        val to = replying ?: return
        val words = draft.text.toString().trim()
        if (words.isEmpty()) return
        draft.setTextAndPlaceCursorAtEnd("")
        actions.reply(to.threadId, to.address, words)
        setPhase(IslandPhase.Sent)
    }

    /** After the tick: the chat that was answered leaves, and the island folds away or shrinks to the dot. */
    internal fun afterSent() {
        replying?.let { pending = pending.without(it.threadId) }
        replying = null
        setPhase(IslandPhase.Dot)
    }

    internal fun markRead(threadIds: List<Long>) {
        pending = pending.filterNot { it.threadId in threadIds }
        actions.markRead(threadIds)
        refresh()
    }

    internal fun open(threadId: Long) {
        pending = pending.without(threadId)
        actions.open(threadId)
        refresh()
    }

    /** Copies a code, hidden from the clipboard preview as the notification's Copy does; then the code's island goes. */
    internal fun copy(text: IslandText) {
        val code = text.code ?: return
        copyText(context, context.getString(R.string.notify_code_label), code, sensitive = true)
        pending = pending.without(text.threadId)
        refresh()
    }

    /** A tap outside an open card: back to the dot. */
    private fun outside() {
        when (phase) {
            IslandPhase.Expanded -> toDot()
            IslandPhase.Replying -> stopReply()
            else -> Unit
        }
    }

    /** After [pending] changed: the window goes when nothing is left, and the phase follows what is. */
    private fun refresh() {
        if (keepsWindow(pending, phase)) place() else setPhase(IslandPhase.Collapsed)
    }

    private fun setPhase(next: IslandPhase) {
        phase = next
        if (!keepsWindow(pending, next)) {
            detach()
            return
        }
        if (!Settings.canDrawOverlays(context)) {
            // The permission was taken back: the island just doesn't show.
            pending = emptyList()
            replying = null
            detach()
            return
        }
        if (frame == null) attach() else place()
    }

    private fun attach() {
        camera = runCatching { locateCamera() }.getOrDefault(CameraSpot(0, 0, 0, 0))
        val owner = OverlayOwner()
        val root = OverlayFrame(windowContext)
        root.onBack = {
            if (phase == IslandPhase.Replying) {
                stopReply()
                true
            } else {
                false
            }
        }
        root.onOutside = ::outside
        val compose = ComposeView(windowContext)
        compose.setContent { IslandContent(this) }
        root.addView(compose, ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        root.setViewTreeLifecycleOwner(owner)
        root.setViewTreeSavedStateRegistryOwner(owner)
        owner.resume()
        val added =
            runCatching {
                windows.addView(root, params())
                true
            }.getOrDefault(false)
        if (added) {
            frame = root
            this.owner = owner
        } else {
            // No window for us (the permission went, or the system said no): the notification is enough.
            owner.destroy()
            pending = emptyList()
            replying = null
        }
    }

    /** Moves and resizes the window for the phase: a small one round the camera, or the full width for the card. */
    private fun place() {
        val root = frame ?: return
        runCatching { windows.updateViewLayout(root, params()) }
    }

    private fun detach() {
        val root = frame ?: return
        frame = null
        runCatching { windows.removeView(root) }
        owner?.destroy()
        owner = null
        openedByItself = false
    }

    private fun params(): WindowManager.LayoutParams {
        val open = phase == IslandPhase.Expanded || phase == IslandPhase.Replying || phase == IslandPhase.Sent
        val typing = phase == IslandPhase.Replying
        var flags =
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
        // Focusable only while a reply is typed, so the keyboard can show; otherwise the app underneath keeps it.
        if (!typing) flags = flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        return WindowManager
            .LayoutParams(
                if (open) WindowManager.LayoutParams.MATCH_PARENT else WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                flags,
                PixelFormat.TRANSLUCENT,
            ).apply {
                gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                fitInsetsTypes = 0
                x = if (open) 0 else camera.offsetX
                y = if (open) 0 else pillTop()
                softInputMode =
                    if (typing) {
                        WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE or WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING
                    } else {
                        WindowManager.LayoutParams.SOFT_INPUT_STATE_UNCHANGED
                    }
                title = context.getString(R.string.island_window)
            }
    }

    /** The top of the pill, in pixels, so that the camera sits in its middle. */
    internal fun pillTop(): Int = (camera.centerY - pillHeight(camera.height / density) * density / 2).toInt().coerceAtLeast(0)

    private fun locateCamera(): CameraSpot {
        val metrics = windows.currentWindowMetrics
        val bounds = metrics.bounds
        val insets = metrics.windowInsets
        val cutout = insets.displayCutout?.boundingRectTop?.takeUnless { it.isEmpty }
        if (cutout != null) return CameraSpot(cutout.centerX() - bounds.width() / 2, cutout.centerY(), cutout.width(), cutout.height())
        val bar = insets.getInsets(WindowInsets.Type.statusBars()).top
        return CameraSpot(0, bar / 2, 0, 0)
    }
}

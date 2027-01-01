package io.github.saif64.bubble.screen

import android.graphics.Rect
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction
import android.view.accessibility.AccessibilityNodeProvider
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.CHECKED_STATE_FALSE
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.CHECKED_STATE_TRUE
import io.github.saif64.bubble.rust.Answer
import io.github.saif64.bubble.rust.RustScreens

/** One thing on the screens that says or does something (`Said` in `rust/src/ui/sem.rs`). */
internal class Said(
    from: Answer,
) {
    val id = from.int() ?: 0
    val parent = from.int()
    val place =
        List(4) { from.int() ?: 0 }.let { (x, y, w, h) -> Rect(x, y, x + w, y + h) }
    val text = from.text().orEmpty()
    val label = from.text()
    val role = Role.entries[from.int() ?: 0]
    val heading = from.flag()
    val clicks = from.flag()
    val holds = from.flag()
    val selected = from.long()?.let { it == 1L }
    val checked = from.long()?.let { it == 1L }
    val disabled = from.flag()
    val live = from.flag()
    val click = from.text()
    val hold = from.text()
    val actions = from.list { text().orEmpty() }

    /** A slider's place and its ends. */
    val range = from.list { (long() ?: 0) / 1000f }

    /** Scrolls sideways (4), and can go back (2) and on (1). */
    val scrolls = from.int()
    val field = from.int()

    /** Higher for what is drawn over the others. */
    val over = from.int() ?: 0

    /** What a screen reader says. */
    val words get() = label ?: text

    enum class Role { None, Button, Tab, Switch, Radio, Checkbox, Image, Slider }
}

/** Shows screen readers, and the tests, what is on the screens: each [Said] is a part of the view to them. */
internal class Reader(
    private val view: View,
    private val screens: () -> Long,
    /** The text fields are views of their own, and speak for themselves. */
    private val field: (Int) -> View?,
) : AccessibilityNodeProvider() {
    private val manager: AccessibilityManager? = view.context.getSystemService(AccessibilityManager::class.java)
    private var fresh = false
    private var focused = NONE
    private var hovered = NONE

    /** Everything on screen, in reading order. Only worked out when somebody asks. */
    var all: List<Said> = emptyList()
        get() {
            if (!fresh) {
                field = RustScreens.said(screens())?.let { Answer(it).list { Said(this) } }.orEmpty()
                fresh = true
            }
            return field
        }
        private set

    private val tell =
        Runnable {
            send(View.NO_ID, AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) {
                contentChangeTypes = AccessibilityEvent.CONTENT_CHANGE_TYPE_SUBTREE
            }
        }

    /** The screens changed: whoever listens looks again, at most ten times a second. */
    fun changed() {
        fresh = false
        if (manager?.isEnabled != true) return
        view.removeCallbacks(tell)
        view.postDelayed(tell, SOON)
    }

    override fun createAccessibilityNodeInfo(id: Int): AccessibilityNodeInfo? {
        if (id == View.NO_ID) {
            val info = AccessibilityNodeInfo(view)
            view.onInitializeAccessibilityNodeInfo(info)
            children(info, null)
            return info
        }
        val said = all.find { it.id == id } ?: return null
        return AccessibilityNodeInfo(view, id).apply { describe(this, said) }
    }

    private fun children(
        info: AccessibilityNodeInfo,
        parent: Int?,
    ) = all.filter { it.parent == parent }.forEach { said ->
        val real = said.field?.let(field)
        if (real != null) info.addChild(real) else info.addChild(view, said.id)
    }

    private fun describe(
        info: AccessibilityNodeInfo,
        said: Said,
    ) {
        info.packageName = view.context.packageName
        info.className = CLASSES[said.role] ?: if (said.scrolls != null) SCROLLER else VIEW
        info.setParent(view, said.parent ?: View.NO_ID)
        children(info, said.id)
        val (left, top) = IntArray(2).also(view::getLocationOnScreen)
        info.setBoundsInScreen(Rect(said.place).apply { offset(left, top) })
        if (said.label != null) info.contentDescription = said.label
        if (said.text.isNotEmpty()) info.text = said.text
        info.isVisibleToUser = true
        info.isEnabled = !said.disabled
        info.isHeading = said.heading
        info.isSelected = said.selected == true
        if (said.checked != null) {
            info.isCheckable = true
            AccessibilityNodeInfoCompat.wrap(info).setChecked(if (said.checked) CHECKED_STATE_TRUE else CHECKED_STATE_FALSE)
        }
        info.liveRegion = if (said.live) View.ACCESSIBILITY_LIVE_REGION_POLITE else View.ACCESSIBILITY_LIVE_REGION_NONE
        info.isFocusable = said.clicks
        info.isScreenReaderFocusable = said.scrolls == null
        info.isAccessibilityFocused = focused == said.id
        info.addAction(
            if (focused == said.id) {
                AccessibilityAction.ACTION_CLEAR_ACCESSIBILITY_FOCUS
            } else {
                AccessibilityAction.ACTION_ACCESSIBILITY_FOCUS
            },
        )
        if (said.clicks) {
            info.isClickable = true
            info.addAction(AccessibilityAction(AccessibilityNodeInfo.ACTION_CLICK, said.click))
        }
        if (said.holds) {
            info.isLongClickable = true
            info.addAction(AccessibilityAction(AccessibilityNodeInfo.ACTION_LONG_CLICK, said.hold))
        }
        said.actions.forEachIndexed { i, name -> info.addAction(AccessibilityAction(OWN + i, name)) }
        said.scrolls?.let { scrolls ->
            info.isScrollable = scrolls and 3 != 0
            if (scrolls and 1 != 0) info.addAction(AccessibilityAction.ACTION_SCROLL_FORWARD)
            if (scrolls and 2 != 0) info.addAction(AccessibilityAction.ACTION_SCROLL_BACKWARD)
        }
        if (said.range.size == 3) {
            val (at, from, to) = said.range
            info.rangeInfo = AccessibilityNodeInfo.RangeInfo(AccessibilityNodeInfo.RangeInfo.RANGE_TYPE_FLOAT, from, to, at)
            info.addAction(AccessibilityAction.ACTION_SET_PROGRESS)
        }
    }

    override fun performAction(
        id: Int,
        action: Int,
        arguments: Bundle?,
    ): Boolean {
        if (id == View.NO_ID) return view.performAccessibilityAction(action, arguments)
        return when (action) {
            AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS -> {
                focus(id)
                true
            }

            AccessibilityNodeInfo.ACTION_CLEAR_ACCESSIBILITY_FOCUS -> {
                if (focused == id) focus(NONE)
                true
            }

            AccessibilityNodeInfo.ACTION_CLICK -> {
                wish(id, CLICK).also { if (it) send(id, AccessibilityEvent.TYPE_VIEW_CLICKED) }
            }

            AccessibilityNodeInfo.ACTION_LONG_CLICK -> {
                wish(id, HOLD)
            }

            AccessibilityNodeInfo.ACTION_SCROLL_FORWARD -> {
                wish(id, ON).also { if (it) send(id, AccessibilityEvent.TYPE_VIEW_SCROLLED) }
            }

            AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD -> {
                wish(id, BACK).also { if (it) send(id, AccessibilityEvent.TYPE_VIEW_SCROLLED) }
            }

            AccessibilityAction.ACTION_SET_PROGRESS.id -> {
                wish(id, SLIDE, arguments?.getFloat(AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE) ?: return false)
            }

            in OWN..OWN + 99 -> {
                wish(id, ACTIONS + action - OWN)
            }

            else -> {
                false
            }
        }
    }

    /** Does [what] with a thing, as a finger would. */
    fun wish(
        id: Int,
        what: Int,
        value: Float = 0f,
    ): Boolean = RustScreens.wish(screens(), id, what, value).also { (view as ScreenView).request() }

    private fun focus(id: Int) {
        val before = focused
        focused = id
        if (before != NONE) send(before, AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUS_CLEARED)
        if (id != NONE) send(id, AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUSED)
    }

    /** A finger exploring the screen with TalkBack on. */
    fun hover(event: MotionEvent): Boolean {
        if (manager?.isTouchExplorationEnabled != true) return false
        val at =
            if (event.actionMasked == MotionEvent.ACTION_HOVER_EXIT) {
                NONE
            } else {
                // What only scrolls is no answer.
                all.filter { it.scrolls == null && it.place.contains(event.x.toInt(), event.y.toInt()) }.maxByOrNull { it.over }?.id ?: NONE
            }
        if (at != hovered) {
            val before = hovered
            hovered = at
            if (at != NONE) send(at, AccessibilityEvent.TYPE_VIEW_HOVER_ENTER)
            if (before != NONE) send(before, AccessibilityEvent.TYPE_VIEW_HOVER_EXIT)
        }
        // A text field hears of its fingers itself.
        return at != NONE && all.find { it.id == at }?.field == null
    }

    private fun send(
        id: Int,
        type: Int,
        more: AccessibilityEvent.() -> Unit = {},
    ) {
        if (manager?.isEnabled != true) return
        val event = AccessibilityEvent(type)
        event.packageName = view.context.packageName
        event.setSource(view, id)
        event.more()
        view.parent?.requestSendAccessibilityEvent(view, event)
    }

    companion object {
        /** What can be done with a thing, as in `Ui::wish`. Its own actions come after [ACTIONS]. */
        const val CLICK = 0
        const val HOLD = 1
        const val ON = 2
        const val BACK = 3
        private const val SLIDE = 4
        private const val ACTIONS = 10

        /** No part of the screens has this number: theirs are never negative. */
        private const val NONE = Int.MIN_VALUE

        /** The first of the numbers for a thing's own actions. */
        private const val OWN = 0x0100_0000
        private const val SOON = 100L
        private const val VIEW = "android.view.View"
        private const val SCROLLER = "android.widget.ScrollView"
        private val CLASSES =
            mapOf(
                Said.Role.Button to "android.widget.Button",
                Said.Role.Tab to VIEW,
                Said.Role.Switch to "android.widget.Switch",
                Said.Role.Radio to "android.widget.RadioButton",
                Said.Role.Checkbox to "android.widget.CheckBox",
                Said.Role.Image to "android.widget.ImageView",
                Said.Role.Slider to "android.widget.SeekBar",
            )
    }
}

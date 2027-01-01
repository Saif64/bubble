package io.github.saif64.bubble.screen

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.view.KeyEvent
import android.view.View
import android.widget.EditText
import kotlin.math.abs

/**
 * Bubble from a keyboard, a folio's or a desk's: Tab and the arrows go from one thing to the next with a ring round it, Enter
 * and Space press it, and holding Enter holds it. A list scrolls when its last row has been reached.
 */
internal class Keys(
    private val view: View,
    private val reader: Reader,
    private val field: (Int) -> EditText?,
) {
    private var at: Int? = null

    /** The list that was just scrolled: the next thing is one of its rows. */
    private var scrolled: Int? = null
    private var pressed = false
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

    private val stops get() = reader.all.filter { it.clicks || it.holds || it.field != null }

    /** Whether [event], which no text field wanted, did something. */
    fun press(event: KeyEvent): Boolean {
        val down = event.action == KeyEvent.ACTION_DOWN
        val way = WAYS[event.keyCode]
        return when {
            way != null && event.isAltPressed.not() && event.isCtrlPressed.not() -> {
                if (down) go(if (way == Way.On && event.isShiftPressed) Way.Back else way)
                true
            }

            event.keyCode in PRESSES && field(at ?: 0) == null -> {
                val here = stops.find { it.id == at } ?: return false
                hold(here, down, event.repeatCount)
                true
            }

            else -> {
                false
            }
        }
    }

    private fun hold(
        here: Said,
        down: Boolean,
        again: Int,
    ) {
        if (down && again == 0) {
            pressed = true
        } else if (down && pressed && here.holds) {
            pressed = false
            reader.wish(here.id, Reader.HOLD)
        } else if (!down && pressed) {
            pressed = false
            reader.wish(here.id, Reader.CLICK)
        }
    }

    private fun go(way: Way) {
        val all = stops
        // A text field that has the cursor is where it starts from.
        val here = all.find { it.field?.let(field)?.hasFocus() == true } ?: all.find { it.id == at }
        val inside = scrolled?.let { list -> all.filter { within(it, list) } }.orEmpty()
        scrolled = null
        val on = way == Way.On || way == Way.Down || way == Way.Right
        val next =
            when {
                inside.isNotEmpty() -> {
                    if (on) inside.first() else inside.last()
                }

                here == null -> {
                    if (on) all.firstOrNull() else all.lastOrNull()
                }

                way == Way.On || way == Way.Back -> {
                    all.getOrNull(all.indexOf(here) + if (on) 1 else -1)
                }

                else -> {
                    all
                        .filter { it !== here }
                        .mapNotNull { stop ->
                            far(here.place, stop.place, way)?.let { it to stop }
                        }.minByOrNull { it.first }
                        ?.second
                }
            }
        val list = here?.let { lists(it, if (on) 1 else 2) }
        if (list != null && (next == null || !within(next, list))) {
            scrolled = list
            reader.wish(list, if (on) Reader.ON else Reader.BACK)
        } else {
            // Round again from the other end, with Tab.
            stop(
                next ?: if (way == Way.On) {
                    all.firstOrNull()
                } else if (way == Way.Back) {
                    all.lastOrNull()
                } else {
                    null
                },
            )
        }
    }

    private fun stop(next: Said?) {
        if (next == null) return
        at = next.id
        val edit = next.field?.let(field)
        if (edit != null) edit.requestFocus() else view.requestFocus()
        view.invalidate()
    }

    /** The list [said] is in that can still go that way. */
    private fun lists(
        said: Said,
        way: Int,
    ): Int? = parents(said).firstOrNull { it.scrolls != null && it.scrolls and 4 == 0 && it.scrolls and way != 0 }?.id

    private fun within(
        said: Said,
        list: Int,
    ) = parents(said).any { it.id == list }

    private fun parents(said: Said) = generateSequence(said) { child -> reader.all.find { it.id == child.parent } }.drop(1)

    /** How far [there] is from [here] going [way], or null when it isn't that way at all. */
    private fun far(
        here: Rect,
        there: Rect,
        way: Way,
    ): Int? {
        val (ahead, aside) =
            when (way) {
                Way.Down -> there.centerY() - here.bottom to gap(here.left, here.right, there.left, there.right)
                Way.Up -> here.top - there.centerY() to gap(here.left, here.right, there.left, there.right)
                Way.Right -> there.centerX() - here.right to gap(here.top, here.bottom, there.top, there.bottom)
                else -> here.left - there.centerX() to gap(here.top, here.bottom, there.top, there.bottom)
            }
        return if (ahead < 0) null else ahead + ASIDE * aside
    }

    private fun gap(
        from: Int,
        to: Int,
        start: Int,
        end: Int,
    ) = maxOf(start - to, from - end, 0) + abs(from + to - start - end) / 100

    /** The ring, while it is a keyboard that is used and not a finger. */
    fun draw(
        canvas: Canvas,
        color: Int,
    ) {
        if (at == null || view.isInTouchMode || !view.isFocused) return
        val here = reader.all.find { it.id == at } ?: return
        val dp = view.resources.displayMetrics.density
        ring.color = color
        ring.strokeWidth = 2 * dp
        val (l, t, r, b) = here.place.run { listOf(left, top, right, bottom) }.map(Int::toFloat)
        canvas.drawRoundRect(l + dp, t + dp, r - dp, b - dp, ROUND * dp, ROUND * dp, ring)
    }

    private enum class Way { On, Back, Up, Down, Left, Right }

    private companion object {
        const val ROUND = 12

        /** A thing straight ahead is nearer than one that is to the side as well. */
        const val ASIDE = 3
        val WAYS =
            mapOf(
                KeyEvent.KEYCODE_TAB to Way.On,
                KeyEvent.KEYCODE_DPAD_UP to Way.Up,
                KeyEvent.KEYCODE_DPAD_DOWN to Way.Down,
                KeyEvent.KEYCODE_DPAD_LEFT to Way.Left,
                KeyEvent.KEYCODE_DPAD_RIGHT to Way.Right,
            )
        val PRESSES = setOf(KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_SPACE)
    }
}

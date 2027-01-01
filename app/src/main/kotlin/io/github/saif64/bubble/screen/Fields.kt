package io.github.saif64.bubble.screen

import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.util.SparseArray
import android.util.TypedValue
import android.view.Gravity
import android.view.View.MeasureSpec
import android.view.WindowInsets
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import androidx.core.graphics.ColorUtils
import androidx.core.util.forEach
import androidx.core.util.size
import androidx.core.widget.doAfterTextChanged
import kotlin.math.roundToInt

/**
 * The text fields. Each is Android's own [EditText], so every keyboard (Bangla ones too), the selection handles, paste
 * and TalkBack work as in any app. Rust says where they are; they are drawn inside the screens, under a sheet say.
 */
internal class Fields(
    private val screen: ScreenView,
    private val faces: Typefaces,
) {
    private class Field(
        val edit: EditText,
    ) {
        var version = -1
        var seen = false
        var setting = false
    }

    private val all = SparseArray<Field>()

    operator fun get(id: Int): EditText? = all[id]?.edit

    /** See `ScreenHost.field`. */
    fun ask(
        id: Int,
        text: String,
        hint: String,
        n: IntArray,
    ): Float {
        val known = all[id]
        val field = known ?: make(id)
        val edit = field.edit
        field.setting = true
        edit.setTextSize(TypedValue.COMPLEX_UNIT_PX, Float.fromBits(n[0]))
        edit.typeface = faces.of(n[4], n[3])
        edit.setTextColor(n[5])
        edit.hint = hint
        edit.setHintTextColor(n[6])
        if (known == null) set(edit, kind = n[8], lines = n[9], action = n[11], fixed = n[12] != 0)
        tint(edit, n[7])
        edit.gravity = Gravity.TOP or if (n[14] == 1) Gravity.CENTER_HORIZONTAL else Gravity.START
        val line = Float.fromBits(n[1])
        if (line > 0) edit.lineHeight = line.roundToInt()
        // What was typed is there already; only what the app changed is put in.
        if (field.version != n[13]) {
            field.version = n[13]
            if (edit.text.toString() != text) {
                edit.setText(text)
                edit.setSelection(edit.length())
            }
        }
        field.setting = false
        if (known == null && n[10] != 0) edit.post { focus(edit) }
        edit.measure(
            MeasureSpec.makeMeasureSpec(Float.fromBits(n[2]).toInt(), MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED),
        )
        return edit.measuredHeight.toFloat()
    }

    private fun make(id: Int): Field {
        val edit = EditText(screen.context)
        val field = Field(edit)
        edit.run {
            background = null
            includeFontPadding = false
            setPadding(0, 0, 0, 0)
            doAfterTextChanged { if (!field.setting) screen.tell(Tell.Typed, id, it.toString()) }
            setOnFocusChangeListener { _, on -> screen.tell(Tell.Focused, id, on) }
            setOnEditorActionListener { _, _, _ ->
                screen.tell(Tell.Entered, id)
                true
            }
        }
        all.put(id, field)
        screen.addView(edit)
        return field
    }

    private fun set(
        edit: EditText,
        kind: Int,
        lines: Int,
        action: Int,
        fixed: Boolean,
    ) {
        val many = if (lines == 1) 0 else InputType.TYPE_TEXT_FLAG_MULTI_LINE
        edit.inputType = KINDS[kind] or if (KINDS[kind] and InputType.TYPE_MASK_CLASS == InputType.TYPE_CLASS_TEXT) many else 0
        // Setting the kind of a password changes its typeface.
        if (lines == 1) edit.isSingleLine = true else edit.maxLines = lines.takeIf { it > 0 } ?: Int.MAX_VALUE
        edit.imeOptions = ACTIONS[action] or EditorInfo.IME_FLAG_NO_FULLSCREEN or EditorInfo.IME_FLAG_NO_EXTRACT_UI
        if (fixed) {
            // To select and copy from: no keyboard, and nothing changes.
            edit.keyListener = null
            edit.setTextIsSelectable(true)
        }
    }

    private fun tint(
        edit: EditText,
        color: Int,
    ) {
        val wide = (2 * edit.resources.displayMetrics.density).roundToInt()
        edit.textCursorDrawable =
            GradientDrawable().apply {
                setColor(color)
                setSize(wide, 0)
            }
        edit.highlightColor = ColorUtils.setAlphaComponent(color, SELECTED)
        val tint = ColorStateList.valueOf(color)
        listOf(edit.textSelectHandle, edit.textSelectHandleLeft, edit.textSelectHandleRight).forEach { it?.mutate()?.setTintList(tint) }
    }

    /** Puts each field where the frame has it, from place [at] on, and takes away those that are gone. */
    fun place(
        frame: IntArray,
        from: Int,
    ): Int {
        var at = from
        all.forEach { _, field -> field.seen = false }
        repeat(frame[at++]) {
            val field = all[frame[at]]
            val (x, y, w, h) = List(4) { Float.fromBits(frame[at + 1 + it]).roundToInt() }
            at += 5
            if (field != null) {
                field.seen = true
                field.edit.put(x, y, w, h)
            }
        }
        for (i in all.size - 1 downTo 0) {
            val field = all.valueAt(i)
            if (!field.seen) {
                all.removeAt(i)
                if (field.edit.hasFocus()) hideKeyboard()
                screen.removeView(field.edit)
            }
        }
        return at
    }

    private fun EditText.put(
        x: Int,
        y: Int,
        w: Int,
        h: Int,
    ) {
        if (width != w || height != h || isLayoutRequested) {
            measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY))
            layout(x, y, x + w, y + h)
        } else {
            offsetLeftAndRight(x - left)
            offsetTopAndBottom(y - top)
        }
    }

    /** Draws field [id] at the canvas's corner, scrolled as it is. */
    fun draw(
        canvas: Canvas,
        id: Int,
    ) {
        val edit = all[id]?.edit ?: return
        canvas.clipRect(-CURSOR, 0, edit.width + CURSOR, edit.height)
        canvas.translate(-edit.scrollX.toFloat(), -edit.scrollY.toFloat())
        edit.draw(canvas)
    }

    fun focus(id: Int) {
        all[id]?.edit?.let(::focus)
    }

    private fun focus(edit: EditText) {
        edit.requestFocus()
        edit.windowInsetsController?.show(WindowInsets.Type.ime())
    }

    /** Types [words] into the message being written, at its cursor or over what is selected. */
    fun insert(words: String) {
        var into: EditText? = null
        all.forEach { _, field -> if (field.edit.keyListener != null && (into == null || field.edit.hasFocus())) into = field.edit }
        val edit = into ?: return
        val from = minOf(edit.selectionStart, edit.selectionEnd).coerceAtLeast(0)
        val to = maxOf(edit.selectionStart, edit.selectionEnd).coerceAtLeast(from)
        val apart = from > 0 && !edit.text[from - 1].isWhitespace()
        edit.text.replace(from, to, if (apart) " $words" else words)
    }

    fun hideKeyboard() {
        screen.windowInsetsController?.hide(WindowInsets.Type.ime())
        screen.requestFocus()
    }

    private companion object {
        const val SELECTED = 77

        /** Room for the cursor at the very start or end of a line. */
        const val CURSOR = 4

        /** As `FieldKind` and `Action` in `rust/src/ui/build.rs`. */
        val KINDS =
            listOf(
                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or InputType.TYPE_TEXT_FLAG_AUTO_CORRECT,
                InputType.TYPE_CLASS_TEXT,
                InputType.TYPE_CLASS_PHONE,
                InputType.TYPE_CLASS_NUMBER,
                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD,
            )
        val ACTIONS =
            listOf(
                EditorInfo.IME_ACTION_UNSPECIFIED,
                EditorInfo.IME_ACTION_SEARCH,
                EditorInfo.IME_ACTION_DONE,
                EditorInfo.IME_ACTION_NEXT,
            )
    }
}

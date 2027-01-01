package io.github.saif64.bubble.screen

import android.graphics.Rect
import android.view.KeyEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.EditorInfo
import io.github.saif64.bubble.R
import io.github.saif64.bubble.chat.ChatRow
import io.github.saif64.bubble.chat.ChatUiState
import io.github.saif64.bubble.data.MessageStatus
import io.github.saif64.bubble.testing.PHONE
import io.github.saif64.bubble.testing.Stage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The Rust screens (ADR-018) for TalkBack, for the keyboards that write Bangla, and for a keyboard with keys. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = PHONE)
class WithoutFingersTest {
    @get:Rule
    val stage = Stage()

    private val heard = mutableListOf<Pair<Int, Any?>>()

    private fun chat(texts: Int) =
        ChatUiState(
            title = "Rafi",
            callNumber = "01711000000",
            rows =
                (1L..texts).map {
                    ChatRow.Bubble(
                        it,
                        "Text $it.",
                        it % 2 == 0L,
                        tail = true,
                        gap = false,
                        status = MessageStatus.Received,
                    )
                },
        )

    private fun open(texts: Int = 3) =
        stage.open(Kind.Chat, *stage.chat(chat(texts))) { what, with -> heard += what to if (what == TYPED) with.text() else with.long() }

    private val reader get() = stage.view.accessibilityNodeProvider

    private fun node(words: String): AccessibilityNodeInfo =
        checkNotNull(reader.createAccessibilityNodeInfo(stage.said(words).id)) { "TalkBack can't find \"$words\"" }

    @Test
    fun talkBackReadsTheHeaderAndThenTheTexts_eachWithWhatItDoes() {
        open()
        val order = stage.all.map { it.words }.filter { it.isNotEmpty() }
        assertEquals(listOf("Back", "Rafi, SMS", "Call", "Text 1.", "Text 2.", "Text 3."), order.take(6))

        val back = node("Back")
        assertEquals("android.widget.Button", back.className)
        assertEquals("Back", back.contentDescription)
        assertTrue(back.isClickable && back.isEnabled && back.isScreenReaderFocusable)
        assertTrue(Rect().also(back::getBoundsInScreen).run { width() > 0 && height() > 0 })

        val text = node("Text 1.")
        assertEquals("Text 1.", text.text)
        assertTrue(text.isLongClickable)
        assertNotNull(text.actionList.find { it.label == stage.res.getString(R.string.chat_info) })
    }

    @Test
    fun talkBackPressesAndHolds() {
        open()
        assertTrue(reader.performAction(stage.said("Back").id, AccessibilityNodeInfo.ACTION_CLICK, null))
        stage.settle()
        assertEquals(BACK, heard.last().first)
        assertTrue(reader.performAction(stage.said("Text 2.").id, AccessibilityNodeInfo.ACTION_LONG_CLICK, null))
        stage.settle()
        assertEquals(HELD to 2L, heard.last())
    }

    @Test
    fun talkBackScrollsToOlderTexts() {
        open(texts = 60)
        val list = stage.all.first { it.scrolls != null }
        assertTrue(reader.performAction(list.id, AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD, null))
        stage.settle()
        assertTrue(stage.all.none { it.words == "Text 60." })
    }

    /** A Bangla keyboard writes a word again with each letter until it is done; the screens must leave it alone meanwhile. */
    @Test
    fun aBanglaWordIsComposedLetterByLetter() {
        open()
        val field = stage.field("Text Message · SMS").apply { requestFocus() }
        val keyboard = checkNotNull(field.onCreateInputConnection(EditorInfo()))
        for (word in listOf("ক", "কে", "কেম", "কেমন")) {
            keyboard.setComposingText(word, 1)
            stage.settle()
            assertEquals(word, field.text.toString())
            assertEquals(0, BaseInputConnection.getComposingSpanStart(field.text))
            assertEquals(word.length, BaseInputConnection.getComposingSpanEnd(field.text))
        }
        keyboard.commitText("কেমন", 1)
        keyboard.commitText(" আছো?", 1)
        // The chat changes while it is being written in, and still has the draft from before.
        stage.show(*stage.chat(chat(4)))
        assertSame(field, stage.field("কেমন আছো?"))
        assertEquals(TYPED to "কেমন আছো?", heard.last())
        assertEquals("কেমন আছো?".length, field.selectionEnd)
    }

    /** The layer a field is in is thrown away with each blink of its cursor, and only the screens' own drawing makes it again. */
    @Test
    fun theScreenIsDrawnAgainWhenTheCursorBlinks() {
        open()
        val field = stage.field("Text Message · SMS").apply { requestFocus() }
        stage.settle()
        val drawn = shadowOf(stage.view).apply { clearWasInvalidated() }
        // What a phone with a graphics card says when a blink changes the field.
        stage.view.onDescendantInvalidated(field, field)
        assertTrue(drawn.wasInvalidated())
    }

    @Test
    fun aKeyboardGoesFromOneThingToTheNext_andPressesIt() {
        open()
        stage.key(KeyEvent.KEYCODE_TAB)
        stage.key(KeyEvent.KEYCODE_ENTER)
        assertEquals(BACK, heard.last().first)
        stage.key(KeyEvent.KEYCODE_DPAD_RIGHT)
        stage.key(KeyEvent.KEYCODE_DPAD_RIGHT)
        stage.key(KeyEvent.KEYCODE_ENTER)
        assertEquals(CALL, heard.last().first)
        stage.key(KeyEvent.KEYCODE_TAB)
        stage.key(KeyEvent.KEYCODE_DPAD_CENTER, held = true)
        assertEquals(HELD to 1L, heard.last())
    }

    @Test
    fun aListScrollsWhenAKeyboardReachesItsEnd() {
        open(texts = 60)
        repeat(4) { stage.key(KeyEvent.KEYCODE_TAB) }
        stage.key(KeyEvent.KEYCODE_ENTER, held = true)
        val (_, first) = heard.last()
        repeat(2) { stage.key(KeyEvent.KEYCODE_DPAD_UP) }
        stage.key(KeyEvent.KEYCODE_ENTER, held = true)
        assertTrue((heard.last().second as Long) < first as Long || stage.all.none { it.words == "Text 60." })
    }

    private companion object {
        /** As in `Said` in `rust/src/app/chat/mod.rs`. */
        const val BACK = 0
        const val CALL = 2
        const val TYPED = 7
        const val HELD = 13
    }
}

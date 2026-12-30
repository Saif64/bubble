package io.github.saif64.bubble.chat

import android.app.AlertDialog
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.DialogInterface
import androidx.activity.ComponentActivity
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performTouchInput
import io.github.saif64.bubble.R
import io.github.saif64.bubble.data.Attachment
import io.github.saif64.bubble.design.BubbleTheme
import io.github.saif64.bubble.schedule.pickDateTime
import io.github.saif64.bubble.testing.PHONE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowToast

/** What v2.10 put right in a chat. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = PHONE)
class ChatFixesTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun string(id: Int) = compose.activity.getString(id)

    private fun longPressSend(attachment: Attachment?): List<ChatEvent> {
        val events = mutableListOf<ChatEvent>()
        val state = ChatUiState(title = "Rafi", canSend = true, attachment = attachment)
        compose.setContent { BubbleTheme { ChatScreen(state, TextFieldState("Eid Mubarak"), events::add) } }
        compose.onNodeWithContentDescription(string(R.string.chat_send)).performTouchInput { longClick() }
        compose.waitForIdle()
        return events
    }

    @Test
    fun aLongPressOnSendOffersSendLater() = assertEquals(listOf(ChatEvent.SendLater), longPressSend(null))

    /** It used to schedule the words and leave the photo behind. */
    @Test
    fun withAPhotoWaiting_sendLaterIsNotOffered() =
        assertEquals(0, longPressSend(Attachment("content://photo", "image/jpeg")).count { it == ChatEvent.SendLater })

    /** It used to do nothing, without a word. */
    @Test
    fun aTimeThatHasPassedIsRefusedWithTheReason() {
        var picked: Long? = null
        compose.runOnUiThread { pickDateTime(compose.activity, System.currentTimeMillis()) { picked = it } }
        press(ShadowDialog.getLatestDialog() as DatePickerDialog)
        val time = ShadowDialog.getLatestDialog() as TimePickerDialog
        compose.runOnUiThread { time.updateTime(0, 0) }
        press(time)
        assertNull(picked)
        assertEquals("That time has already passed. Pick a later one.", ShadowToast.getTextOfLatestToast())
    }

    private fun press(dialog: AlertDialog) {
        compose.runOnUiThread { dialog.getButton(DialogInterface.BUTTON_POSITIVE).performClick() }
        ShadowLooper.idleMainLooper()
    }
}

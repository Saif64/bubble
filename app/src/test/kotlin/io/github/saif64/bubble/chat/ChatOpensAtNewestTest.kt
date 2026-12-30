package io.github.saif64.bubble.chat

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import io.github.saif64.bubble.data.MessageStatus
import io.github.saif64.bubble.design.BubbleTheme
import io.github.saif64.bubble.testing.PHONE
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = PHONE)
class ChatOpensAtNewestTest {
    @get:Rule
    val compose = createComposeRule()

    private fun rows(count: Int) =
        List(count) {
            ChatRow.Bubble(it.toLong(), "message $it", outgoing = false, tail = true, gap = true, status = MessageStatus.Received)
        }

    @Test
    fun theFirstFrameIsTheNewestMessages_neverTheOldest() {
        var state by mutableStateOf(ChatUiState())
        compose.setContent { BubbleTheme { ChatScreen(state, TextFieldState(), {}) } }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        state = ChatUiState(rows = rows(200))
        repeat(3) {
            compose.mainClock.advanceTimeByFrame()
            compose.onNodeWithText("message 0").assertDoesNotExist()
        }
        compose.onNodeWithText("message 199").assertIsDisplayed()
    }

    @Test
    fun aThreadThatLoadsLateOpensOnItsNewestMessage_andFollowsNewOnes() {
        var state by mutableStateOf(ChatUiState())
        compose.setContent { BubbleTheme { ChatScreen(state, TextFieldState(), {}) } }
        compose.waitForIdle()
        state = ChatUiState(rows = rows(200))
        compose.onNodeWithText("message 199").assertIsDisplayed()
        state = ChatUiState(rows = rows(201))
        compose.onNodeWithText("message 200").assertIsDisplayed()
    }
}

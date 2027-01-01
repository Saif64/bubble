package io.github.saif64.bubble.chat

import io.github.saif64.bubble.data.MessageStatus
import io.github.saif64.bubble.screen.Kind
import io.github.saif64.bubble.testing.PHONE
import io.github.saif64.bubble.testing.Stage
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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
    val stage = Stage()

    private fun rows(count: Int) =
        List(count) {
            ChatRow.Bubble(it.toLong(), "message $it", outgoing = false, tail = true, gap = true, status = MessageStatus.Received)
        }

    @Test
    fun theFirstFrameIsTheNewestMessages_neverTheOldest() {
        stage.open(Kind.Chat, *stage.chat(ChatUiState()))
        stage.tell(*stage.chat(ChatUiState(rows = rows(200))))
        repeat(3) {
            stage.pass(1)
            assertFalse(stage.shows("message 0"))
        }
        assertTrue(stage.shows("message 199"))
    }

    @Test
    fun aThreadThatLoadsLateOpensOnItsNewestMessage_andFollowsNewOnes() {
        stage.open(Kind.Chat, *stage.chat(ChatUiState()))
        stage.show(*stage.chat(ChatUiState(rows = rows(200))))
        assertTrue(stage.shows("message 199"))
        stage.show(*stage.chat(ChatUiState(rows = rows(201))))
        assertTrue(stage.shows("message 200"))
    }
}

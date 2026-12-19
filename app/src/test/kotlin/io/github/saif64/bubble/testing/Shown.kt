package io.github.saif64.bubble.testing

import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.SemanticsNodeInteractionsProvider
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot

/**
 * The node with [text] that's on screen. Since v2.5.1 the tabs either side of the one in view are laid out too, off
 * to the side, so a chat in For you and in People has two nodes; this picks the one you can see.
 */
fun SemanticsNodeInteractionsProvider.onShownNodeWithText(text: String): SemanticsNodeInteraction {
    val all = onAllNodesWithText(text)
    val width = onRoot().fetchSemanticsNode().size.width
    val index = all.fetchSemanticsNodes().indexOfFirst { it.boundsInRoot.left >= 0f && it.boundsInRoot.left < width }
    check(index >= 0) { "No node on screen has the text \"$text\"" }
    return all[index]
}

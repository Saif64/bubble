package io.github.saif64.bubble.search

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.saif64.bubble.AppGraph
import io.github.saif64.bubble.R
import io.github.saif64.bubble.design.heroContainer

@Composable
fun SearchRoute(
    graph: AppGraph,
    threadId: Long?,
    onOpen: (Long) -> Unit,
    onCancel: () -> Unit,
) {
    val yesterday = stringResource(R.string.time_yesterday)
    val vm =
        viewModel(
            key = "search/$threadId",
        ) { SearchViewModel(graph.search, graph.messages, graph.conversations, graph.hidden, threadId, yesterday, graph.io) }
    val state by vm.state.collectAsStateWithLifecycle()
    val focus = remember { FocusRequester() }
    // The keyboard comes up as the screen opens, as in the mockup.
    LaunchedEffect(Unit) { focus.requestFocus() }
    SearchScreen(state, vm.query, onOpen, onCancel, focus = focus, fieldModifier = Modifier.heroContainer("search"))
}

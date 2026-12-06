package io.github.saif64.bubble.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.saif64.bubble.AppGraph
import io.github.saif64.bubble.data.AppSettings
import kotlinx.coroutines.launch

/** Shows one Settings page. Changes are written on the app's scope, so leaving the page never drops one. */
@Composable
fun SettingsRoute(
    graph: AppGraph,
    page: String,
    onOpen: (String) -> Unit,
    onBack: () -> Unit,
) {
    val settings by graph.settings.settings.collectAsStateWithLifecycle(AppSettings())
    val store = graph.settings

    fun save(change: suspend () -> Unit) {
        graph.scope.launch { change() }
    }
    when (SettingsPageId.entries.find { it.key == page } ?: SettingsPageId.Main) {
        SettingsPageId.Swipe -> {
            SwipeSettingsScreen(settings, { right, action -> save { store.setSwipe(right, action) } }, onBack)
        }

        SettingsPageId.SmartInbox -> {
            SmartInboxSettingsScreen(settings, { change -> save { store.update(change) } }, onBack)
        }

        SettingsPageId.Reactions -> {
            ReactionsSettingsScreen(settings.reactionsAsText, { on -> save { store.setReactionsAsText(on) } }, onBack)
        }

        else -> {
            SettingsScreen(
                settings,
                onOpen = { if (it in Built) onOpen(it.key) },
                onDeliveryReports = { on -> save { store.setDeliveryReports(on) } },
                onBack = onBack,
            )
        }
    }
}

// shortcut: Appearance, Notifications, Send from, Privacy and Backup open once their slices land.
private val Built = setOf(SettingsPageId.Swipe, SettingsPageId.Reactions, SettingsPageId.SmartInbox)

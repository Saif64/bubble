package io.github.saif64.bubble.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.saif64.bubble.AppGraph
import io.github.saif64.bubble.data.AppSettings
import io.github.saif64.bubble.data.WALLPAPER_PHOTO
import io.github.saif64.bubble.design.ChatWallpaper
import io.github.saif64.bubble.design.loadWallpaperPhoto
import io.github.saif64.bubble.design.wallpaperFile
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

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
    val change: ChangeSettings = { transform -> save { store.update(transform) } }
    when (SettingsPageId.entries.find { it.key == page } ?: SettingsPageId.Main) {
        SettingsPageId.Appearance -> {
            AppearanceScreen(
                settings,
                change,
                onWallpaper = { onOpen(SettingsPageId.Wallpaper.key) },
                onIcon = { onOpen(SettingsPageId.Icon.key) },
                onBack = onBack,
            )
        }

        SettingsPageId.Wallpaper -> {
            WallpaperRoute(graph, settings, change, onBack)
        }

        SettingsPageId.Icon -> {
            val context = LocalContext.current
            AppIconScreen(settings.appIcon, { icon ->
                setAppIcon(context, icon)
                change { it.copy(appIcon = icon.ordinal) }
            }, onBack)
        }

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

// shortcut: Notifications and Send from open once their pages land.
private val Built = setOf(SettingsPageId.Appearance, SettingsPageId.Swipe, SettingsPageId.Reactions, SettingsPageId.SmartInbox)

/** Screen 25, with the system photo picker; the chosen photo is copied into the app. */
@Composable
private fun WallpaperRoute(
    graph: AppGraph,
    settings: AppSettings,
    change: ChangeSettings,
    onBack: () -> Unit,
) {
    val context = LocalContext.current.applicationContext
    val wallpaper = rememberWallpaper(graph, settings)
    val picker =
        rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            graph.scope.launch {
                try {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        wallpaperFile(context).outputStream().use { input.copyTo(it) }
                    }
                    graph.wallpaperVersion.update { it + 1 }
                    graph.settings.update { it.copy(wallpaper = WALLPAPER_PHOTO) }
                } catch (e: IOException) {
                    // The photo couldn't be copied: the current wallpaper stays.
                }
            }
        }
    WallpaperScreen(
        wallpaper,
        onPick = { choice -> change { it.copy(wallpaper = choice) } },
        onPhoto = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        onDim = { dim -> change { it.copy(wallpaperDim = dim) } },
        onBack = onBack,
    )
}

/** The chosen wallpaper, with the photo read off the main thread when it is the choice. */
@Composable
fun rememberWallpaper(
    graph: AppGraph,
    settings: AppSettings,
): ChatWallpaper {
    val context = LocalContext.current.applicationContext
    val version by graph.wallpaperVersion.collectAsStateWithLifecycle()
    val photo by produceState<ImageBitmap?>(null, settings.wallpaper, version) {
        value = if (settings.wallpaper == WALLPAPER_PHOTO) withContext(graph.io) { loadWallpaperPhoto(context) } else null
    }
    return ChatWallpaper(settings.wallpaper, settings.wallpaperDim, photo)
}

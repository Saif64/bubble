package io.github.saif64.bubble.settings

import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.pm.ShortcutManagerCompat
import io.github.saif64.bubble.Route
import io.github.saif64.bubble.data.AppSettings
import io.github.saif64.bubble.data.WALLPAPER_PHOTO
import io.github.saif64.bubble.rust.Answer
import io.github.saif64.bubble.screen.Kind
import io.github.saif64.bubble.screen.Page
import io.github.saif64.bubble.screen.Screens
import io.github.saif64.bubble.screen.Shared
import io.github.saif64.bubble.sms.Sim
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

/** One page of Settings; what they look like is `rust/src/app/settings`. */
internal class SettingsPage(
    screens: Screens,
    settings: Route.Settings,
) : Page(screens, settings, Kind.Settings) {
    private val page = SettingsPageId.entries.find { it.key == settings.page } ?: SettingsPageId.Main

    /** What a page shows besides the settings: the SIMs, and the people with a sound of their own. */
    private val sims = MutableStateFlow(emptyList<Sim>())
    private val people = MutableStateFlow(emptyList<OwnSound>())
    private val photo = launcher("photo", ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let(::keepPhoto) }

    override fun start() {
        show(combine(graph.settings.latest.filterNotNull(), graph.paper(activity), sims, people, ::Shown)) { it.packed(page) }
        when (page) {
            SettingsPageId.SendFrom -> {
                scope.launch { sims.value = withContext(graph.io) { graph.sims.active() } }
            }

            // Read again on return from Android's settings, where a conversation gets its own channel.
            SettingsPageId.Notifications -> {
                whileOpen { people.value = ownSounds(activity) }
            }

            else -> {}
        }
    }

    private class Shown(
        val settings: AppSettings,
        val paper: Paper,
        val sims: List<Sim>,
        val people: List<OwnSound>,
    ) {
        fun packed(page: SettingsPageId) = settings.packed(page, paper.photo, sims, people)
    }

    /** Written on the app's scope, so leaving the page never drops a change. */
    private fun change(how: (AppSettings) -> AppSettings) {
        graph.scope.launch { graph.settings.update(how) }
    }

    /** As `Said` in `rust/src/app/settings/mod.rs`. */
    override fun said(
        what: Int,
        with: Answer,
    ) {
        when (Shared.of(what)) {
            Shared.Coloured -> with.long().let { with.int() }?.let { argb -> change { it.copy(accent = argb) } }
            else -> on(what, with)
        }
    }

    private fun on(
        what: Int,
        with: Answer,
    ) {
        when (what) {
            0 -> back()
            1 -> with.int()?.let { open(Route.Settings(SettingsPageId.entries[it].key)) }
            2 -> with.int()?.let { set(Setting.entries[it], with.int()) }
            3 -> photo.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            4 -> openSystem(activity, with.text())
            5 -> write(with.int() ?: 0, with.text().orEmpty())
            6 -> with.int()?.let { at -> change { it.copy(quickReplies = it.quickReplies.filterIndexed { i, _ -> i != at }) } }
            7 -> move(with.int() ?: 0, with.int() ?: 0)
        }
    }

    private fun set(
        which: Setting,
        value: Int?,
    ) {
        if (which == Setting.Icon) setAppIcon(activity, AppIcon.entries[value ?: 0])
        change { which.put(it, value) }
    }

    private fun write(
        at: Int,
        reply: String,
    ) = change {
        val all = it.quickReplies
        it.copy(quickReplies = if (at in all.indices) all.mapIndexed { i, old -> if (i == at) reply else old } else all + reply)
    }

    private fun move(
        from: Int,
        to: Int,
    ) = change {
        val all = it.quickReplies.toMutableList()
        if (from in all.indices && to in all.indices) all.add(to, all.removeAt(from))
        it.copy(quickReplies = all)
    }

    /** The picked photo is copied into the app, and then it is the wallpaper. */
    private fun keepPhoto(uri: Uri) {
        val context = activity.applicationContext
        graph.scope.launch(graph.io) {
            try {
                context.contentResolver.openInputStream(uri)?.use { input -> paperFile(context).outputStream().use { input.copyTo(it) } }
                graph.wallpaperVersion.update { it + 1 }
                graph.settings.update { it.copy(wallpaper = WALLPAPER_PHOTO) }
            } catch (e: IOException) {
                // The photo couldn't be copied: the current wallpaper stays.
            }
        }
    }
}

private fun ownSounds(context: Context): List<OwnSound> {
    // A conversation channel is named like its parent; the person's name is on their conversation shortcut.
    val names =
        ShortcutManagerCompat
            .getShortcuts(context, ShortcutManagerCompat.FLAG_MATCH_CACHED or ShortcutManagerCompat.FLAG_MATCH_DYNAMIC)
            .associate { it.id to it.shortLabel.toString() }
    return context
        .getSystemService(NotificationManager::class.java)
        .notificationChannels
        .mapNotNull { channel -> channel.conversationId?.let { OwnSound(it, names[it] ?: channel.name.toString()) } }
}

/** The app's notification page, or one conversation's. */
private fun openSystem(
    context: Context,
    conversationId: String?,
) {
    val intent =
        if (conversationId == null) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        } else {
            Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_CHANNEL_ID, "messages")
                .putExtra(Settings.EXTRA_CONVERSATION_ID, conversationId)
        }
    try {
        context.startActivity(intent.putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
    } catch (e: ActivityNotFoundException) {
        // No settings page for it on this phone.
    }
}

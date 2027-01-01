package io.github.saif64.bubble.settings

import io.github.saif64.bubble.R
import io.github.saif64.bubble.data.AppSettings
import io.github.saif64.bubble.inbox.ConversationItem
import io.github.saif64.bubble.inbox.Home
import io.github.saif64.bubble.inbox.InboxUiState
import io.github.saif64.bubble.inbox.UnreadCard
import io.github.saif64.bubble.screen.Kind
import io.github.saif64.bubble.testing.DARK
import io.github.saif64.bubble.testing.LIGHT
import io.github.saif64.bubble.testing.PHONE
import io.github.saif64.bubble.testing.PHONE_SMALL
import io.github.saif64.bubble.testing.Stage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AppearanceScreenshotTest {
    @get:Rule
    val stage = Stage()

    private fun snap(
        page: SettingsPageId,
        saved: AppSettings = AppSettings(),
        fontScale: Float = 1f,
        settings: AppSettings = DARK,
    ) = stage.snap(Kind.Settings, saved.packed(page), fontScale = fontScale, settings = settings)

    @Test
    @Config(qualifiers = PHONE)
    fun appearance_412x915() = snap(SettingsPageId.Appearance)

    @Test
    @Config(qualifiers = PHONE_SMALL)
    fun appearance_360x800_font130() = snap(SettingsPageId.Appearance, fontScale = 1.3f)

    @Test
    @Config(qualifiers = PHONE)
    fun wallpaper_412x915() = snap(SettingsPageId.Wallpaper, AppSettings(wallpaper = 1, wallpaperDim = 0.3f))

    @Test
    @Config(qualifiers = PHONE)
    fun appIcon_412x915() = snap(SettingsPageId.Icon)

    @Test
    @Config(qualifiers = PHONE)
    fun colourSheet_412x915() {
        stage.open(Kind.Settings, AppSettings().packed(SettingsPageId.Appearance))
        stage.tap(stage.res.getString(R.string.colour_custom))
        stage.snap()
    }

    private val inbox =
        InboxUiState(
            home =
                Home(
                    date = "Sunday 13 December",
                    stack = listOf(UnreadCard(ConversationItem(1, "Ammu", "Reached home?", "8:02", unread = true), 1, "People")),
                ),
            conversations =
                listOf(
                    ConversationItem(10, "bKash", "Cash In Tk 2,500.00 successful.", "9:12", unread = false),
                    ConversationItem(2, "Rafi", "Are we still on for tonight? 🍕", "8:47", unread = true),
                ),
            loading = false,
        )

    @Test
    @Config(qualifiers = PHONE)
    fun light_inbox() {
        stage.inbox(inbox, settings = LIGHT)
        stage.snap()
    }

    @Test
    @Config(qualifiers = PHONE)
    fun light_appearance() = snap(SettingsPageId.Appearance, LIGHT, settings = LIGHT)

    @Test
    @Config(qualifiers = PHONE)
    fun light_settings() = snap(SettingsPageId.Main, LIGHT, settings = LIGHT)

    @Test
    @Config(qualifiers = PHONE)
    fun dark_blue_contrast_appearance() {
        val settings = DARK.copy(accent = 0xFF0A84FF.toInt(), theirBubble = 2, highContrast = true)
        snap(SettingsPageId.Appearance, settings, settings = settings)
    }
}

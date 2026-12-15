package io.github.saif64.bubble.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.saif64.bubble.data.AppSettings
import io.github.saif64.bubble.data.ThemeMode
import io.github.saif64.bubble.design.BubbleColors
import io.github.saif64.bubble.design.BubbleTheme
import io.github.saif64.bubble.design.ChatWallpaper
import io.github.saif64.bubble.design.ColorSheet
import io.github.saif64.bubble.design.readableUnderWhite
import io.github.saif64.bubble.inbox.ConversationItem
import io.github.saif64.bubble.inbox.Home
import io.github.saif64.bubble.inbox.InboxScreen
import io.github.saif64.bubble.inbox.InboxUiState
import io.github.saif64.bubble.inbox.UnreadCard
import io.github.saif64.bubble.testing.PHONE
import io.github.saif64.bubble.testing.PHONE_SMALL
import io.github.saif64.bubble.testing.snap
import org.junit.Assert.assertTrue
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
    val compose = createComposeRule()

    @Test
    @Config(qualifiers = PHONE)
    fun appearance_412x915() = compose.snap { AppearanceScreen(AppSettings(), {}, {}, {}, {}) }

    @Test
    @Config(qualifiers = PHONE_SMALL)
    fun appearance_360x800_font130() = compose.snap(fontScale = 1.3f) { AppearanceScreen(AppSettings(), {}, {}, {}, {}) }

    @Test
    @Config(qualifiers = PHONE)
    fun wallpaper_412x915() = compose.snap { WallpaperScreen(ChatWallpaper(1, 0.3f), {}, {}, {}, {}) }

    @Test
    @Config(qualifiers = PHONE)
    fun appIcon_412x915() = compose.snap { AppIconScreen(0, {}, {}) }

    @Test
    @Config(qualifiers = PHONE)
    fun colourSheet_412x915() =
        compose.snap {
            Box(Modifier.fillMaxSize()) { ColorSheet("My bubble colour", BubbleColors.Green, {}, {}) }
        }

    private fun themed(
        settings: AppSettings,
        content: @androidx.compose.runtime.Composable () -> Unit,
    ) {
        compose.setContent { BubbleTheme(settings, content) }
        compose.onRoot().captureRoboImage()
    }

    private val light = AppSettings(theme = ThemeMode.Light)

    private val inbox =
        InboxUiState(
            home =
                Home(
                    date = "Sunday 13 December",
                    stack = listOf(UnreadCard(ConversationItem(1, "Ammu", "Reached home?", "8:02", unread = true), 1, "People")),
                    peopleCount = 1,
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
    fun light_inbox() = themed(light) { InboxScreen(inbox, {}) }

    @Test
    @Config(qualifiers = PHONE)
    fun light_appearance() = themed(light) { AppearanceScreen(light, {}, {}, {}, {}) }

    @Test
    @Config(qualifiers = PHONE)
    fun light_settings() = themed(light) { SettingsScreen(light, {}, {}, {}) }

    @Test
    @Config(qualifiers = PHONE)
    fun dark_blue_contrast_appearance() {
        val settings = AppSettings(theme = ThemeMode.Dark, accent = 0xFF0A84FF.toInt(), theirBubble = 2, highContrast = true)
        themed(settings) { AppearanceScreen(settings, {}, {}, {}, {}) }
    }

    @Test
    fun highContrast_reachesFourAndAHalfToOneUnderWhite() {
        for (colour in listOf(BubbleColors.Green, Color.Yellow, Color.White)) {
            assertTrue(1.05f / (colour.readableUnderWhite().luminance() + 0.05f) >= 4.5f)
        }
    }
}

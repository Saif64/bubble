package io.github.saif64.bubble.settings

import io.github.saif64.bubble.data.AppSettings
import io.github.saif64.bubble.data.SettingsRepository
import io.github.saif64.bubble.data.SwipeAction
import io.github.saif64.bubble.screen.Kind
import io.github.saif64.bubble.testing.PHONE
import io.github.saif64.bubble.testing.PHONE_SMALL
import io.github.saif64.bubble.testing.Stage
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SettingsScreenshotTest {
    @get:Rule
    val stage = Stage()

    private fun snap(
        page: SettingsPageId,
        fontScale: Float = 1f,
    ) = stage.snap(Kind.Settings, AppSettings().packed(page), fontScale = fontScale)

    @Test
    @Config(qualifiers = PHONE)
    fun settings_412x915() = snap(SettingsPageId.Main)

    @Test
    @Config(qualifiers = PHONE_SMALL)
    fun settings_360x800_font130() = snap(SettingsPageId.Main, fontScale = 1.3f)

    @Test
    @Config(qualifiers = PHONE)
    fun swipe_412x915() = snap(SettingsPageId.Swipe)

    @Test
    @Config(qualifiers = PHONE)
    fun reactions_412x915() = snap(SettingsPageId.Reactions)

    @Test fun settings_startAtTheMockupsDefaults_andRememberChanges() =
        runBlocking {
            val repo = SettingsRepository(RuntimeEnvironment.getApplication())
            assertEquals(AppSettings(), repo.settings.first())
            repo.setSwipe(right = false, action = SwipeAction.Mute)
            repo.setReactionsAsText(false)
            repo.setDeliveryReports(false)
            assertEquals(AppSettings(swipeLeft = SwipeAction.Mute, reactionsAsText = false, deliveryReports = false), repo.settings.first())
        }
}

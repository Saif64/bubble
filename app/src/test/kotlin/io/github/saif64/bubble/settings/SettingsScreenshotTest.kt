package io.github.saif64.bubble.settings

import androidx.compose.ui.test.junit4.v2.createComposeRule
import io.github.saif64.bubble.data.AppSettings
import io.github.saif64.bubble.data.SettingsRepository
import io.github.saif64.bubble.data.SwipeAction
import io.github.saif64.bubble.testing.PHONE
import io.github.saif64.bubble.testing.PHONE_SMALL
import io.github.saif64.bubble.testing.snap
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
    val compose = createComposeRule()

    @Test
    @Config(qualifiers = PHONE)
    fun settings_412x915() = compose.snap { SettingsScreen(AppSettings(), {}, {}, {}) }

    @Test
    @Config(qualifiers = PHONE_SMALL)
    fun settings_360x800_font130() = compose.snap(fontScale = 1.3f) { SettingsScreen(AppSettings(), {}, {}, {}) }

    @Test
    @Config(qualifiers = PHONE)
    fun swipe_412x915() = compose.snap { SwipeSettingsScreen(AppSettings(), { _, _ -> }, {}) }

    @Test
    @Config(qualifiers = PHONE)
    fun reactions_412x915() = compose.snap { ReactionsSettingsScreen(true, {}, {}) }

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

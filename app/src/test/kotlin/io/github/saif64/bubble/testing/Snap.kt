package io.github.saif64.bubble.testing

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.saif64.bubble.data.AppSettings
import io.github.saif64.bubble.design.BubbleTheme
import org.robolectric.RuntimeEnvironment

/** Renders [content] in Bubble's theme and compares it with the approved golden (ADR-004). */
fun ComposeContentTestRule.snap(
    fontScale: Float = 1f,
    settings: AppSettings = AppSettings(),
    content: @Composable () -> Unit,
) {
    RuntimeEnvironment.setFontScale(fontScale)
    setContent { BubbleTheme(settings) { content() } }
    onRoot().captureRoboImage()
}

const val PHONE_SMALL = "w360dp-h800dp-night-xxhdpi"
const val PHONE = "w412dp-h915dp-night-xxhdpi"

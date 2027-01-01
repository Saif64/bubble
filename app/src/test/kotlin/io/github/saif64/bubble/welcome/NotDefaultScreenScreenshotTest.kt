package io.github.saif64.bubble.welcome

import io.github.saif64.bubble.screen.Kind
import io.github.saif64.bubble.testing.PHONE
import io.github.saif64.bubble.testing.PHONE_SMALL
import io.github.saif64.bubble.testing.Stage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Locks screen 29 ("No longer default"). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NotDefaultScreenScreenshotTest {
    @get:Rule
    val stage = Stage()

    @Test
    @Config(qualifiers = PHONE)
    fun notDefault_412x915() = stage.snap(Kind.NotDefault)

    @Test
    @Config(qualifiers = PHONE_SMALL)
    fun notDefault_360x800_font130() = stage.snap(Kind.NotDefault, fontScale = 1.3f)
}

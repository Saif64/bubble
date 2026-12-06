package io.github.saif64.bubble.newmessage

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.ui.test.junit4.v2.createComposeRule
import io.github.saif64.bubble.sms.Sim
import io.github.saif64.bubble.testing.PHONE
import io.github.saif64.bubble.testing.PHONE_SMALL
import io.github.saif64.bubble.testing.snap
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The "New message" mockup: one chip, "Ra" typed, three matches, dual SIM, a draft. */
object NewMessageFixtures {
    val mockup =
        NewMessageUiState(
            recipients = listOf(Recipient("Nusrat", "01911000002")),
            contacts =
                listOf(
                    ContactItem("Rafi", "01711000000", "Mobile · GP"),
                    ContactItem("Rahat Bhai", "01811000001", "Mobile · Robi"),
                    ContactItem("Tanvir Rahman", "01911000003", "Work · Banglalink"),
                ),
            query = "Ra",
            sim = Sim(subId = 1, slot = 1, label = "SIM 1 · GP"),
            canSend = true,
        )
    const val QUERY = "Ra"
    const val DRAFT = "Running 10 min late 🙏"
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NewMessageScreenScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    @androidx.compose.runtime.Composable
    private fun MockupScreen() =
        NewMessageScreen(NewMessageFixtures.mockup, TextFieldState(NewMessageFixtures.QUERY), TextFieldState(NewMessageFixtures.DRAFT), {})

    @Test
    @Config(qualifiers = PHONE)
    fun newMessage_412x915() = compose.snap { MockupScreen() }

    @Test
    @Config(qualifiers = PHONE_SMALL)
    fun newMessage_360x800_font130() = compose.snap(fontScale = 1.3f) { MockupScreen() }

    @Test
    @Config(qualifiers = PHONE)
    fun newMessage_412x915_bangla() =
        compose.snap {
            NewMessageScreen(
                NewMessageUiState(
                    contacts =
                        listOf(
                            ContactItem("আম্মু", "01711000004", "Mobile · GP"),
                            ContactItem("রাফি ভাই", "01811000005", "Mobile · Robi"),
                        ),
                ),
                TextFieldState(),
                TextFieldState(),
                {},
            )
        }

    @Test fun phoneNumbers_areRecognised() {
        assertTrue(isPhoneNumber("+880 1711-000000"))
        assertTrue(isPhoneNumber("16216"))
        assertFalse(isPhoneNumber("Rafi"))
        assertFalse(isPhoneNumber("017 Rafi"))
        assertFalse(isPhoneNumber(""))
    }
}

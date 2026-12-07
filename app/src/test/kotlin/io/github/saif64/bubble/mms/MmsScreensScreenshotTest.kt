package io.github.saif64.bubble.mms

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import io.github.saif64.bubble.chat.AttachSheet
import io.github.saif64.bubble.chat.ChatRow
import io.github.saif64.bubble.chat.ChatScreen
import io.github.saif64.bubble.chat.ChatUiState
import io.github.saif64.bubble.data.AppSettings
import io.github.saif64.bubble.data.Attachment
import io.github.saif64.bubble.data.DEFAULT_REPLIES
import io.github.saif64.bubble.data.MessageStatus
import io.github.saif64.bubble.profile.Media
import io.github.saif64.bubble.profile.MediaScreen
import io.github.saif64.bubble.profile.linksIn
import io.github.saif64.bubble.settings.NotificationsScreen
import io.github.saif64.bubble.settings.OwnSound
import io.github.saif64.bubble.settings.QuickRepliesScreen
import io.github.saif64.bubble.settings.SendFromScreen
import io.github.saif64.bubble.smartinbox.CodesScreen
import io.github.saif64.bubble.testing.PHONE
import io.github.saif64.bubble.testing.PHONE_SMALL
import io.github.saif64.bubble.testing.snap
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MmsScreensScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private val photo = Attachment("content://mms/part/1", "image/jpeg")

    private val thread =
        ChatUiState(
            title = "Rafi",
            rows =
                listOf(
                    ChatRow.Bubble(
                        -1,
                        "Cox's Bazar!",
                        outgoing = false,
                        tail = true,
                        gap = false,
                        status = MessageStatus.Received,
                        attachments = listOf(photo),
                    ),
                    ChatRow.Bubble(-2, "", outgoing = false, tail = true, gap = true, status = MessageStatus.Received, downloadable = true),
                    ChatRow.Bubble(
                        -3,
                        "",
                        outgoing = true,
                        tail = true,
                        gap = true,
                        status = MessageStatus.Sent,
                        attachments = listOf(Attachment("content://mms/part/2", "text/x-vcard")),
                    ),
                ),
            attachment = photo,
            canSend = true,
        )

    @Test
    @Config(qualifiers = PHONE)
    fun chat_412x915_mms() = compose.snap { ChatScreen(thread, TextFieldState(), {}) }

    @Test
    @Config(qualifiers = PHONE_SMALL)
    fun attachSheet_360x800_font130() =
        compose.snap(fontScale = 1.3f) { Box(Modifier.fillMaxSize()) { AttachSheet({}, {}, {}, {}, {}, {}) } }

    @Test
    @Config(qualifiers = PHONE)
    fun media_412x915() =
        compose.snap {
            val photos = List(5) { "content://mms/part/$it" }
            MediaScreen(Media("Rafi", photos, listOf("shohoz.com/bus/booking/8XK2", "maps.app.goo.gl/coxs-bazar")), {}, {}, {})
        }

    @Test
    @Config(qualifiers = PHONE)
    fun quickReplies_412x915() = compose.snap { QuickRepliesScreen(DEFAULT_REPLIES, {}, {}) }

    @Test
    @Config(qualifiers = PHONE_SMALL)
    fun notifications_360x800_font130() =
        compose.snap(fontScale = 1.3f) { NotificationsScreen(AppSettings(), listOf(OwnSound("thread-1", "Ammu")), {}, {}, {}) }

    @Test
    @Config(qualifiers = PHONE)
    fun sendFrom_412x915() = compose.snap { SendFromScreen(-1, emptyList(), {}, {}) }

    @Test
    @Config(qualifiers = PHONE)
    fun codes_412x915_empty() = compose.snap { CodesScreen(emptyList(), "", {}, {}, {}, {}) }

    @Test
    fun links_areFoundNewestFirstAndEmailAddressesAreNot() {
        assertEquals(
            listOf("https://b.com/x", "a.com"),
            linksIn(listOf("see a.com today", "mail me@example.org or open https://b.com/x")),
        )
    }
}

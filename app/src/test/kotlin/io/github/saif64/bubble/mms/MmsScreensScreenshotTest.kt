package io.github.saif64.bubble.mms

import io.github.saif64.bubble.R
import io.github.saif64.bubble.chat.ChatRow
import io.github.saif64.bubble.chat.ChatUiState
import io.github.saif64.bubble.data.AppSettings
import io.github.saif64.bubble.data.Attachment
import io.github.saif64.bubble.data.MessageStatus
import io.github.saif64.bubble.profile.Media
import io.github.saif64.bubble.profile.linksIn
import io.github.saif64.bubble.profile.packed
import io.github.saif64.bubble.screen.Kind
import io.github.saif64.bubble.settings.OwnSound
import io.github.saif64.bubble.settings.SettingsPageId
import io.github.saif64.bubble.settings.packed
import io.github.saif64.bubble.smartinbox.codesRecord
import io.github.saif64.bubble.testing.PHONE
import io.github.saif64.bubble.testing.PHONE_SMALL
import io.github.saif64.bubble.testing.Stage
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
    val stage = Stage()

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
    fun chat_412x915_mms() = stage.snap(Kind.Chat, *stage.chat(thread))

    @Test
    @Config(qualifiers = PHONE_SMALL)
    fun attachSheet_360x800_font130() {
        stage.open(Kind.Chat, *stage.chat(ChatUiState(title = "Rafi", canSend = true)), fontScale = 1.3f)
        stage.tap(stage.res.getString(R.string.chat_attach))
        stage.snap()
    }

    @Test
    @Config(qualifiers = PHONE)
    fun media_412x915() {
        val photos = List(5) { "content://mms/part/$it" }
        stage.snap(Kind.Media, Media("Rafi", photos, listOf("shohoz.com/bus/booking/8XK2", "maps.app.goo.gl/coxs-bazar")).packed())
    }

    private fun settings(
        page: SettingsPageId,
        fontScale: Float = 1f,
        people: List<OwnSound> = emptyList(),
    ) = stage.snap(Kind.Settings, AppSettings().packed(page, people = people), fontScale = fontScale)

    @Test
    @Config(qualifiers = PHONE)
    fun quickReplies_412x915() = settings(SettingsPageId.QuickReplies)

    @Test
    @Config(qualifiers = PHONE_SMALL)
    fun notifications_360x800_font130() =
        settings(SettingsPageId.Notifications, fontScale = 1.3f, people = listOf(OwnSound("thread-1", "Ammu")))

    @Test
    @Config(qualifiers = PHONE)
    fun sendFrom_412x915() = settings(SettingsPageId.SendFrom)

    @Test
    @Config(qualifiers = PHONE)
    fun codes_412x915_empty() = stage.snap(Kind.Codes, codesRecord(emptyList(), hours = 0))

    @Test
    fun links_areFoundNewestFirstAndEmailAddressesAreNot() {
        assertEquals(
            listOf("https://b.com/x", "a.com"),
            linksIn(listOf("see a.com today", "mail me@example.org or open https://b.com/x")),
        )
    }
}

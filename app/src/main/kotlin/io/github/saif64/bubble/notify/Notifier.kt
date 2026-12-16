package io.github.saif64.bubble.notify

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.media.RingtoneManager
import android.net.Uri
import android.provider.Settings
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.StyleSpan
import androidx.compose.ui.graphics.toArgb
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.IconCompat
import androidx.core.graphics.scale
import androidx.core.net.toUri
import io.github.saif64.bubble.MainActivity
import io.github.saif64.bubble.R
import io.github.saif64.bubble.data.AppSettings
import io.github.saif64.bubble.data.ContactLookup
import io.github.saif64.bubble.data.Message
import io.github.saif64.bubble.data.MessageRepository
import io.github.saif64.bubble.design.BubbleIcons
import io.github.saif64.bubble.design.avatarColor
import io.github.saif64.bubble.design.initialOf
import io.github.saif64.bubble.design.paletteOf
import io.github.saif64.bubble.design.taka
import io.github.saif64.bubble.island.IslandText
import io.github.saif64.bubble.island.TextIsland
import io.github.saif64.bubble.smart.MoneyDirection
import io.github.saif64.bubble.smart.SmartCategory
import io.github.saif64.bubble.smart.SmartResult
import io.github.saif64.bubble.smart.mobileIn
import io.github.saif64.bubble.sms.IncomingSms
import io.github.saif64.bubble.sms.mms.MmsService

/**
 * Posts Bubble's notifications (spec §8, ADR-015): one conversation notification per thread on the channel its
 * smart category picks, drawn by [NotificationArtist], with Copy code, Reply and Mark read. Never logs or stores
 * message content.
 */
class Notifier(
    private val context: Context,
    private val contacts: ContactLookup,
    private val messages: MessageRepository,
    /** A hidden message, or one in a hidden chat (ADR-014): its notifications say nothing about it. */
    private val isHidden: suspend (Message) -> Boolean = { false },
    /** The text island at the camera, for those who turned it on; it goes wherever the notification goes. */
    private val island: TextIsland? = null,
) {
    private val manager = NotificationManagerCompat.from(context)
    private val artist = NotificationArtist(context)

    /** The threads of the chat on screen right now: new texts there are read in the chat, not announced. */
    @Volatile var visibleThreads: Set<Long> = emptySet()

    fun createChannels() {
        manager.createNotificationChannelsCompat(
            listOf(
                channel(MESSAGES, R.string.channel_messages, NotificationManagerCompat.IMPORTANCE_HIGH),
                channel(CODES, R.string.channel_codes, NotificationManagerCompat.IMPORTANCE_HIGH),
                channel(MONEY, R.string.channel_money, NotificationManagerCompat.IMPORTANCE_DEFAULT),
                channel(DELIVERIES, R.string.channel_deliveries, NotificationManagerCompat.IMPORTANCE_DEFAULT),
                channel(UPDATES, R.string.channel_updates, NotificationManagerCompat.IMPORTANCE_DEFAULT),
                channel(PROMOS, R.string.channel_promos, NotificationManagerCompat.IMPORTANCE_LOW),
                channel(UNKNOWN, R.string.channel_unknown, NotificationManagerCompat.IMPORTANCE_DEFAULT),
                channel(OTHER, R.string.channel_other, NotificationManagerCompat.IMPORTANCE_DEFAULT),
            ),
        )
    }

    /** Announces a received SMS. When it couldn't be saved, the notification itself carries the full text. */
    fun onReceived(
        sms: IncomingSms,
        threadId: Long,
        saved: Boolean,
        smart: SmartResult,
        /** The Notifications page's switches and the quick replies. */
        options: AppSettings = AppSettings(),
    ) {
        if (saved && threadId in visibleThreads) return
        val contact = contacts.find(sms.address)
        val name = contact.name ?: sms.address
        // "Silent promos" off lets them ring like messages.
        val channel = if (smart.category == SmartCategory.Promos && !options.silentPromos) MESSAGES else channelFor(smart.category)
        val code = smart.code?.takeIf { options.codeCopyButton }
        if (!saved) {
            val text = context.getString(R.string.notify_not_saved_text, name, sms.body)
            val builder =
                base(channel, threadId, options)
                    .setContentTitle(context.getString(R.string.notify_not_saved_title))
                    .setContentText(text)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            code?.let { builder.addAction(copyAction(threadId, it)) }
            post(TAG_UNSAVED, sms.receivedAt.toInt(), builder.build())
            return
        }
        val avatar = avatar(name, contact.photoUri)
        val icon = IconCompat.createWithBitmap(avatar)
        val person =
            Person
                .Builder()
                .setName(name)
                .setKey(sms.address)
                .setIcon(icon)
                .build()
        val unread = messages.unreadIncoming(threadId).ifEmpty { listOf(sms.asMessage(threadId)) }.takeLast(MAX_MESSAGES)
        val style = NotificationCompat.MessagingStyle(Person.Builder().setName(context.getString(R.string.notify_you)).build())
        val texts = unread.map { it.body.ifEmpty { MmsService.PHOTO } }
        val newest = highlight(texts.last(), smart)
        unread.forEachIndexed { i, m -> style.addMessage(if (i == unread.lastIndex) newest else texts[i], m.date, person) }
        val shortcut = pushShortcut(threadId, name, person, icon)
        val tint = if (smart.category == SmartCategory.People) NotifyPalette.bubbleTint(name) else null
        // Android's own chat bubble (the Bubbles API) needs the conversation style, as a priority person does.
        val conversation = isPriority(channel, shortcut) || bubbles(channel, shortcut)
        val builder =
            base(channel, threadId, options)
                .setContentTitle(name)
                .setContentText(newest)
                .setStyle(style)
                .setShortcutId(shortcut)
                // Its own group, or Android folds four chats into one plain list (up to Android 15; later ones always may).
                .setGroup(shortcut)
                .setWhen(sms.receivedAt)
                .setPublicVersion(publicVersion(channel, unread.size, options))
                .setBubbleMetadata(bubble(threadId, name, avatar))
                .drawn(conversation) { artist.draw(name, avatar, texts, smart, tint) }
        val silent = smart.category == SmartCategory.Unknown && options.silentUnknown
        if (silent) builder.setSilent(true)
        // A person or an unknown number can be called back, from the dialer: Bubble needs no call permission.
        val callable = smart.category in setOf(SmartCategory.People, SmartCategory.Unknown) && sms.address.none(Char::isLetter)
        when (smart.category) {
            SmartCategory.Codes -> {
                code?.let { builder.addAction(copyAction(threadId, it)) }
            }

            SmartCategory.Deliveries -> {
                mobileIn(sms.body)?.let { builder.addAction(callAction(threadId, it)) }
                // A rider texting from their own number can be answered; "REDX" can't.
                if (sms.address.none(Char::isLetter)) builder.addAction(replyAction(threadId, sms.address, name, options.quickReplies))
            }

            SmartCategory.People, SmartCategory.Unknown -> {
                builder.addAction(replyAction(threadId, sms.address, name, options.quickReplies))
            }

            else -> {}
        }
        builder.addAction(markReadAction(threadId))
        if (callable) builder.addAction(callAction(threadId, sms.address))
        // Android offers to copy the code as well, once per unread text.
        if (code != null) builder.setAllowSystemGeneratedContextualActions(false)
        post(TAG_THREAD, threadId.toInt(), builder.build())
        if (options.island && !silent && alertsNow(channel, shortcut)) {
            val text =
                IslandText(
                    threadId = threadId,
                    address = sms.address,
                    name = name,
                    photoUri = contact.photoUri,
                    body = texts.last(),
                    at = sms.receivedAt,
                    unread = unread.size,
                    code = smart.code.takeIf { smart.category == SmartCategory.Codes },
                )
            island?.show(text, options.islandWholeText, options.quickReplies, options.codeCopyButton)
        }
    }

    /** A text in a hidden chat: that something came, but not from whom or what. A tap asks for the fingerprint. */
    fun onHidden(
        threadId: Long,
        options: AppSettings = AppSettings(),
    ) {
        if (threadId in visibleThreads) return
        // A hidden chat never shows at the camera: only "New message", in the notification.
        island?.clear(threadId)
        post(TAG_THREAD, threadId.toInt(), discreet(threadId, R.string.notify_hidden, options))
    }

    /** A sent message failed: says so on the Other channel, and a tap opens the chat to try again. */
    suspend fun onSendFailed(message: Message) {
        val name = contacts.find(message.address).name ?: message.address
        post(
            TAG_FAILED,
            message.id.toInt(),
            if (isHidden(message)) {
                discreet(message.threadId, R.string.notify_hidden_failed)
            } else {
                base(OTHER, message.threadId)
                    .setContentTitle(context.getString(R.string.notify_not_sent_title, name))
                    .setContentText(message.body)
                    .build()
            },
        )
    }

    /** "Remind me": the message again, on the Messages channel so it is heard. A tap opens its chat. */
    suspend fun onReminder(message: Message) {
        if (isHidden(message)) {
            post(TAG_REMINDER, message.id.toInt(), discreet(message.threadId, R.string.notify_hidden_reminder))
            return
        }
        val contact = contacts.find(message.address)
        val name = contact.name ?: message.address
        val title = context.getString(R.string.notify_reminder, name)
        val body = message.body.ifEmpty { MmsService.PHOTO }
        post(
            TAG_REMINDER,
            message.id.toInt(),
            base(MESSAGES, message.threadId)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPublicVersion(publicVersion(MESSAGES, 1))
                .drawn { artist.bubbles(title, avatar(name, contact.photoUri), listOf(body)) }
                .build(),
        )
    }

    /** A reply typed in a notification couldn't be stored: shows it in full, so it can be typed or copied again. */
    fun onReplyNotSaved(
        threadId: Long,
        address: String,
        reply: String,
    ) {
        val name = contacts.find(address).name ?: address
        post(
            TAG_FAILED,
            -threadId.toInt(),
            base(OTHER, threadId)
                .setContentTitle(context.getString(R.string.notify_reply_not_saved_title, name))
                .setContentText(reply)
                .setStyle(NotificationCompat.BigTextStyle().bigText(reply))
                .build(),
        )
    }

    /** The chat's texts were read or deleted: its notification goes, and so does its island. */
    fun cancel(threadId: Long) {
        manager.cancel(TAG_THREAD, threadId.toInt())
        island?.clear(threadId)
    }

    /** A chat was hidden: takes its notification away, and its name out of the launcher and the share sheet. */
    fun forget(threadId: Long) {
        cancel(threadId)
        ShortcutManagerCompat.removeLongLivedShortcuts(context, listOf(shortcutId(threadId)))
    }

    /**
     * Android's own settings for one conversation: its sound, and priority to ring through Do Not Disturb
     * ("always ring"). Pushes the conversation shortcut first, so the page exists even before a first notification.
     */
    fun conversationSettings(
        threadId: Long,
        name: String,
        address: String,
    ): Intent {
        val contact = contacts.find(address)
        val icon = IconCompat.createWithBitmap(avatar(name, contact.photoUri))
        val person =
            Person
                .Builder()
                .setName(name)
                .setKey(address)
                .setIcon(icon)
                .build()
        return Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            .putExtra(Settings.EXTRA_CHANNEL_ID, MESSAGES)
            .putExtra(Settings.EXTRA_CONVERSATION_ID, pushShortcut(threadId, name, person, icon))
    }

    /** The sound picked for this conversation in Android's settings; null while it uses the default. */
    fun soundName(threadId: Long): String? {
        val channel =
            context.getSystemService(NotificationManager::class.java).getNotificationChannel(MESSAGES, shortcutId(threadId)) ?: return null
        val sound = channel.sound ?: return context.getString(R.string.profile_sound_none)
        return RingtoneManager.getRingtone(context, sound)?.getTitle(context)
    }

    private fun base(
        channel: String,
        threadId: Long,
        options: AppSettings = AppSettings(),
    ) = NotificationCompat
        .Builder(context, channel)
        .setSmallIcon(BubbleIcons.Chat)
        .setColor(accent(options))
        .setCategory(NotificationCompat.CATEGORY_MESSAGE)
        .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
        .setAutoCancel(true)
        .setContentIntent(openChat(threadId))

    /** The app's accent, which Android gives the icon and the buttons. */
    private fun accent(options: AppSettings): Int {
        val night = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        return paletteOf(options, night).accent.toArgb()
    }

    /**
     * Adds Bubble's own content (ADR-015). Android keeps the buttons only on its decorated style, which takes the place
     * of the conversation style. A [priority] person rings through Do Not Disturb only as a conversation, so they keep
     * that style, and Bubble draws just the collapsed line. If nothing can be drawn, Android's plain layout goes out:
     * no text is lost to its looks.
     */
    private fun NotificationCompat.Builder.drawn(
        priority: Boolean = false,
        draw: () -> NotificationViews,
    ): NotificationCompat.Builder {
        val views = runCatching(draw).getOrNull() ?: return this
        setCustomContentView(views.small)
        if (priority) return this
        return setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setCustomHeadsUpContentView(views.small)
            .setCustomBigContentView(views.big)
    }

    /**
     * True when the user lets this conversation bubble in Android's settings: all of Bubble's, or this one. Its
     * notification then keeps the conversation style, which bubbles need.
     */
    private fun bubbles(
        channel: String,
        shortcut: String,
    ): Boolean =
        runCatching {
            val notifications = context.getSystemService(NotificationManager::class.java)
            val preference = notifications.bubblePreference
            val chosen = notifications.getNotificationChannel(channel, shortcut)?.canBubble() == true
            preference == NotificationManager.BUBBLE_PREFERENCE_ALL ||
                (preference == NotificationManager.BUBBLE_PREFERENCE_SELECTED && chosen)
        }.getOrDefault(false)

    /**
     * The chat as Android's floating bubble, for whoever turns bubbles on for it: [ChatBubbleActivity] shows it.
     * Android shows it only where the user allowed bubbles; otherwise it does nothing.
     */
    private fun bubble(
        threadId: Long,
        name: String,
        avatar: Bitmap,
    ): NotificationCompat.BubbleMetadata? =
        runCatching {
            // Mutable: Android adds to the intent when it opens the bubble. It is explicit, so only Bubble gets it.
            val intent =
                PendingIntent.getActivity(
                    context,
                    threadId.toInt(),
                    ChatBubbleActivity.intent(context, threadId),
                    PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
            NotificationCompat.BubbleMetadata
                .Builder(intent, IconCompat.createWithAdaptiveBitmap(adaptive(name, avatar)))
                .setDesiredHeight(BUBBLE_HEIGHT_DP)
                .build()
        }.getOrNull()

    /**
     * Whether a text on [channel] makes itself seen right now, as the island would: notifications on, a channel that
     * pops up, and no Do Not Disturb unless this is a priority conversation.
     */
    private fun alertsNow(
        channel: String,
        shortcut: String,
    ): Boolean =
        runCatching {
            val notifications = context.getSystemService(NotificationManager::class.java)
            if (!notifications.areNotificationsEnabled()) return@runCatching false
            val settings = notifications.getNotificationChannel(channel, shortcut) ?: notifications.getNotificationChannel(channel)
            if (settings != null && settings.importance < NotificationManager.IMPORTANCE_DEFAULT) return@runCatching false
            val filter = notifications.currentInterruptionFilter
            filter == NotificationManager.INTERRUPTION_FILTER_ALL ||
                filter == NotificationManager.INTERRUPTION_FILTER_UNKNOWN ||
                settings?.isImportantConversation == true
        }.getOrDefault(false)

    /** True when the user made this person a priority conversation in Android's settings. */
    private fun isPriority(
        channel: String,
        shortcut: String,
    ) = context.getSystemService(NotificationManager::class.java).getNotificationChannel(channel, shortcut)?.isImportantConversation == true

    private fun discreet(
        threadId: Long,
        text: Int,
        options: AppSettings = AppSettings(),
    ) = base(MESSAGES, threadId, options).setContentTitle(context.getString(text)).build()

    private fun post(
        tag: String,
        id: Int,
        notification: Notification,
    ) {
        // Asked for on the welcome screen; without it Android drops notifications anyway.
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        manager.notify(tag, id, notification)
    }

    /** What a locked phone shows when previews are hidden: "2 new messages". */
    private fun publicVersion(
        channel: String,
        count: Int,
        options: AppSettings = AppSettings(),
    ) = NotificationCompat
        .Builder(context, channel)
        .setSmallIcon(BubbleIcons.Chat)
        .setColor(accent(options))
        .setContentText(context.resources.getQuantityString(R.plurals.notify_new_messages, count, count))
        .build()

    /** The code in bold for a Codes alert; "Received ৳2,500" in front of a money alert (screen 13). */
    private fun highlight(
        body: String,
        smart: SmartResult,
    ): CharSequence {
        val text = SpannableStringBuilder(body)
        val code = smart.code
        if (code != null) {
            val at = body.indexOf(code)
            if (at >= 0) text.setSpan(StyleSpan(Typeface.BOLD), at, at + code.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        val amount = smart.amountMinor
        if (smart.category == SmartCategory.Money && amount != null) {
            val verb = if (smart.direction == MoneyDirection.Out) R.string.notify_money_out else R.string.notify_money_in
            val summary = context.getString(verb, taka(amount))
            text.insert(0, "$summary · ")
            text.setSpan(StyleSpan(Typeface.BOLD), 0, summary.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        return text
    }

    private fun copyAction(
        threadId: Long,
        code: String,
    ) = NotificationCompat.Action
        .Builder(
            IconCompat.createWithResource(context, BubbleIcons.Copy),
            context.getString(R.string.notify_copy, code),
            action(NotificationActionReceiver.ACTION_COPY, threadId, 0, PendingIntent.FLAG_IMMUTABLE) {
                putExtra(NotificationActionReceiver.EXTRA_CODE, code)
            },
        ).build()

    /** Opens the dialer with the number filled in, so Bubble needs no call permission. */
    private fun callAction(
        threadId: Long,
        number: String,
    ) = NotificationCompat.Action
        .Builder(
            IconCompat.createWithResource(context, BubbleIcons.Call),
            context.getString(R.string.notify_call),
            PendingIntent.getActivity(
                context,
                (threadId * 4 + 3).toInt(),
                Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            ),
        ).setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_CALL)
        .build()

    private fun markReadAction(threadId: Long) =
        NotificationCompat.Action
            .Builder(
                IconCompat.createWithResource(context, BubbleIcons.Check),
                context.getString(R.string.notify_mark_read),
                action(NotificationActionReceiver.ACTION_MARK_READ, threadId, 1, PendingIntent.FLAG_IMMUTABLE),
            ).setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_MARK_AS_READ)
            .setShowsUserInterface(false)
            .build()

    private fun replyAction(
        threadId: Long,
        address: String,
        name: String,
        choices: List<String>,
    ): NotificationCompat.Action {
        val input =
            RemoteInput
                .Builder(NotificationActionReceiver.KEY_REPLY)
                .setLabel(context.getString(R.string.notify_reply_hint, name))
                .setChoices(choices.toTypedArray<CharSequence>())
                .build()
        // Mutable so Android can add the typed reply; the intent is explicit, so nothing else can receive it.
        val intent =
            action(NotificationActionReceiver.ACTION_REPLY, threadId, 2, PendingIntent.FLAG_MUTABLE) {
                putExtra(NotificationActionReceiver.EXTRA_ADDRESS, address)
            }
        return NotificationCompat.Action
            .Builder(IconCompat.createWithResource(context, BubbleIcons.Reply), context.getString(R.string.notify_reply), intent)
            .addRemoteInput(input)
            .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_REPLY)
            .setShowsUserInterface(false)
            .build()
    }

    private fun action(
        name: String,
        threadId: Long,
        slot: Int,
        mutability: Int,
        extras: Intent.() -> Unit = {},
    ): PendingIntent {
        val intent =
            Intent(context, NotificationActionReceiver::class.java)
                .setAction(name)
                .putExtra(NotificationActionReceiver.EXTRA_THREAD_ID, threadId)
                .apply(extras)
        return PendingIntent.getBroadcast(context, (threadId * 4 + slot).toInt(), intent, mutability or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun openChat(threadId: Long): PendingIntent =
        PendingIntent.getActivity(
            context,
            threadId.toInt(),
            MainActivity.openThread(context, threadId),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    /** A long-lived conversation shortcut, so Android offers per-person sound and priority for this chat. */
    private fun pushShortcut(
        threadId: Long,
        name: String,
        person: Person,
        icon: IconCompat,
    ): String {
        val id = shortcutId(threadId)
        val shortcut =
            ShortcutInfoCompat
                .Builder(context, id)
                .setShortLabel(name)
                .setLongLived(true)
                .setPerson(person)
                .setIcon(icon)
                .setIntent(MainActivity.openThread(context, threadId))
                .build()
        ShortcutManagerCompat.pushDynamicShortcut(context, shortcut)
        return id
    }

    /** The contact photo, or the same coloured initial the app's avatars use. */
    private fun avatar(
        name: String,
        photoUri: String?,
    ): Bitmap {
        val size = AVATAR_PX
        val bitmap = createBitmap(size, size)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val photo =
            photoUri?.let { uri ->
                runCatching { context.contentResolver.openInputStream(uri.toUri())?.use(BitmapFactory::decodeStream) }.getOrNull()
            }
        // A speech bubble: round, with the tail's small corner at the bottom left.
        val round = size / 2f
        val tail = size * TAIL
        val shape =
            Path().apply {
                addRoundRect(
                    RectF(0f, 0f, size.toFloat(), size.toFloat()),
                    floatArrayOf(round, round, round, round, round, round, tail, tail),
                    Path.Direction.CW,
                )
            }
        if (photo != null) {
            paint.shader = BitmapShader(photo.scale(size, size), Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            canvas.drawPath(shape, paint)
        } else {
            paint.color = avatarColor(name).toArgb()
            canvas.drawPath(shape, paint)
            paint.color = NotifyPalette.inkOn(paint.color)
            paint.textSize = size * 0.45f
            paint.typeface = context.resources.getFont(R.font.inter_bold)
            paint.textAlign = Paint.Align.CENTER
            val baseline = size / 2f - (paint.descent() + paint.ascent()) / 2
            canvas.drawText(initialOf(name), size / 2f, baseline, paint)
        }
        return bitmap
    }

    /** [avatar] in the middle of a square of its colour, inside the part of an adaptive icon that always shows. */
    private fun adaptive(
        name: String,
        avatar: Bitmap,
    ): Bitmap {
        val size = AVATAR_PX * 3 / 2
        val bitmap = createBitmap(size, size)
        val canvas = Canvas(bitmap)
        canvas.drawColor(avatarColor(name).toArgb())
        val inset = (size - AVATAR_PX) / 2f
        canvas.drawBitmap(avatar, inset, inset, Paint(Paint.ANTI_ALIAS_FLAG))
        return bitmap
    }

    private fun channel(
        id: String,
        name: Int,
        importance: Int,
    ) = NotificationChannelCompat.Builder(id, importance).setName(context.getString(name)).build()

    companion object {
        const val MESSAGES = "messages"
        const val CODES = "codes"
        const val MONEY = "money"
        const val DELIVERIES = "deliveries"
        const val UPDATES = "updates"
        const val PROMOS = "promos"
        const val UNKNOWN = "unknown"
        const val OTHER = "other"
        const val TAG_THREAD = "thread"
        private const val TAG_UNSAVED = "unsaved"
        private const val TAG_FAILED = "failed"
        private const val TAG_REMINDER = "reminder"
        private const val MAX_MESSAGES = 8
        private const val AVATAR_PX = 128

        /** The speech-bubble avatar's small corner, as a share of its size. */
        private const val TAIL = 0.15f

        /** How tall Android's floating bubble opens, in dp. */
        private const val BUBBLE_HEIGHT_DP = 600

        private fun shortcutId(threadId: Long) = "thread/$threadId"

        fun channelFor(category: SmartCategory) =
            when (category) {
                SmartCategory.Codes -> CODES
                SmartCategory.Money -> MONEY
                SmartCategory.Deliveries -> DELIVERIES
                SmartCategory.Bills, SmartCategory.Updates -> UPDATES
                SmartCategory.Promos -> PROMOS
                SmartCategory.Unknown -> UNKNOWN
                SmartCategory.People -> MESSAGES
            }
    }
}

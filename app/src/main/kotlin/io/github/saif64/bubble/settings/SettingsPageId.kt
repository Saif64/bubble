package io.github.saif64.bubble.settings

/** The pages under Settings; each is a back-stack route key ("settings/swipe"). */
enum class SettingsPageId(
    val key: String,
) {
    Main(""),
    Appearance("appearance"),
    Notifications("notifications"),
    Swipe("swipe"),
    Reactions("reactions"),
    SendFrom("sendfrom"),
    SmartInbox("smart"),
    Wallpaper("wallpaper"),
    Icon("icon"),
    QuickReplies("replies"),
}

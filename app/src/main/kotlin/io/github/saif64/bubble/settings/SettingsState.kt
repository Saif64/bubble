package io.github.saif64.bubble.settings

import io.github.saif64.bubble.data.AppSettings
import io.github.saif64.bubble.data.SwipeAction
import io.github.saif64.bubble.data.ThemeMode
import io.github.saif64.bubble.rust.Record
import io.github.saif64.bubble.rust.record
import io.github.saif64.bubble.sms.Sim

/** A conversation with its own notification settings. */
data class OwnSound(
    val channelId: String,
    val name: String,
)

/** What can be set on the settings pages. The order is that of `Set` in `rust/src/app/settings/mod.rs`. */
internal enum class Setting(
    /** The settings with this one at a new value; only an accent can be none. */
    val put: AppSettings.(Int?) -> AppSettings,
) {
    Theme({ copy(theme = ThemeMode.entries[it ?: 0]) }),
    Accent({ copy(accent = it) }),
    Theirs({ copy(theirBubble = it ?: 0) }),
    TextSize({ copy(textScale = (it ?: THOUSAND) / THOUSAND.toFloat()) }),
    HighContrast({ copy(highContrast = it == 1) }),
    Wallpaper({ copy(wallpaper = it ?: 0) }),
    Dim({ copy(wallpaperDim = (it ?: 0) / THOUSAND.toFloat()) }),
    Icon({ copy(appIcon = it ?: 0) }),
    SwipeRight({ copy(swipeRight = SwipeAction.entries[it ?: 0]) }),
    SwipeLeft({ copy(swipeLeft = SwipeAction.entries[it ?: 0]) }),
    ReactionsAsText({ copy(reactionsAsText = it == 1) }),
    SendFrom({ copy(sendFrom = it ?: -1) }),
    DeliveryReports({ copy(deliveryReports = it == 1) }),
    SmartCodes({ copy(smartCodes = it == 1) }),
    SmartMoney({ copy(smartMoney = it == 1) }),
    SmartPromos({ copy(smartPromos = it == 1) }),
    SmartUnknown({ copy(smartUnknown = it == 1) }),
    CodeHours({ copy(codeHours = it ?: 0) }),
    PromosOut({ copy(promosOutOfInbox = it == 1) }),
    PromoDays({ copy(promoDays = it ?: 0) }),
    CodeCopy({ copy(codeCopyButton = it == 1) }),
    SilentPromos({ copy(silentPromos = it == 1) }),
    SilentUnknown({ copy(silentUnknown = it == 1) }),
}

private const val THOUSAND = 1000

/** As `Settings::read` in `rust/src/app/settings/mod.rs` reads it: every page gets all of it. */
internal fun AppSettings.packed(
    page: SettingsPageId,
    /** The address of the picked photo, while it is the wallpaper. */
    photo: String? = null,
    sims: List<Sim> = emptyList(),
    people: List<OwnSound> = emptyList(),
): Record =
    record(
        page.ordinal,
        theme.ordinal,
        accent,
        theirBubble,
        (textScale * THOUSAND).toInt(),
        highContrast,
        wallpaper,
        (wallpaperDim * THOUSAND).toInt(),
        photo,
        appIcon,
        swipeRight.ordinal,
        swipeLeft.ordinal,
        reactionsAsText,
        sendFrom,
        deliveryReports,
        smartCodes,
        smartMoney,
        smartPromos,
        smartUnknown,
        codeHours,
        promosOutOfInbox,
        promoDays,
        deletionLog,
        codeCopyButton,
        silentPromos,
        silentUnknown,
        quickReplies,
        sims.map { record(it.subId, it.label) },
        people.map { record(it.channelId, it.name) },
    )

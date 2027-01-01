package io.github.saif64.bubble.settings

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

/**
 * The launcher icons. Each is an `activity-alias` in the manifest; exactly one is enabled. The order is that of `ICONS`
 * in `rust/src/app/settings/looks.rs`.
 */
enum class AppIcon(
    val alias: String,
) {
    Green("IconGreen"),
    Midnight("IconMidnight"),
    Blue("IconBlue"),
    Purple("IconPurple"),
    Ocean("IconOcean"),
    Light("IconLight"),
}

/** Shows [icon] on the home screen. The new one is enabled before the others go, so the app never vanishes. */
fun setAppIcon(
    context: Context,
    icon: AppIcon,
) {
    fun set(
        which: AppIcon,
        state: Int,
    ) = context.packageManager.setComponentEnabledSetting(
        ComponentName(context.packageName, "${context.packageName}.${which.alias}"),
        state,
        PackageManager.DONT_KILL_APP,
    )
    set(icon, PackageManager.COMPONENT_ENABLED_STATE_ENABLED)
    AppIcon.entries.filter { it != icon }.forEach { set(it, PackageManager.COMPONENT_ENABLED_STATE_DISABLED) }
}

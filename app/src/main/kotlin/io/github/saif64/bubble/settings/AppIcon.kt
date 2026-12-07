package io.github.saif64.bubble.settings

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import io.github.saif64.bubble.R
import io.github.saif64.bubble.design.BubbleColors

/** Screen 26's launcher icons. Each is an `activity-alias` in the manifest; exactly one is enabled. */
enum class AppIcon(
    val alias: String,
    val label: Int,
    private val colors: List<Color>,
    val glyph: Color,
) {
    Green("IconGreen", R.string.colour_green, listOf(BubbleColors.Green), Color.White),
    Midnight("IconMidnight", R.string.icon_midnight, listOf(Color.Black), BubbleColors.Green),
    Blue("IconBlue", R.string.colour_blue, listOf(BubbleColors.Blue), Color.White),
    Purple("IconPurple", R.string.colour_purple, listOf(BubbleColors.Purple), Color.White),
    Ocean("IconOcean", R.string.icon_ocean, listOf(BubbleColors.Green, BubbleColors.Blue), Color.White),
    Light("IconLight", R.string.theme_light, listOf(Color.White), BubbleColors.Green),
    ;

    val fill: Brush get() = Brush.linearGradient(if (colors.size == 1) colors + colors else colors)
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

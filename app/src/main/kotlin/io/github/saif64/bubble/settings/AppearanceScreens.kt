package io.github.saif64.bubble.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.saif64.bubble.R
import io.github.saif64.bubble.data.AppSettings
import io.github.saif64.bubble.data.ThemeMode
import io.github.saif64.bubble.data.WALLPAPER_PHOTO
import io.github.saif64.bubble.design.BubbleColors
import io.github.saif64.bubble.design.BubbleIcons
import io.github.saif64.bubble.design.BubbleShapes
import io.github.saif64.bubble.design.BubbleSlider
import io.github.saif64.bubble.design.BubbleType
import io.github.saif64.bubble.design.ChatWallpaper
import io.github.saif64.bubble.design.ColorSheet
import io.github.saif64.bubble.design.ControlLabel
import io.github.saif64.bubble.design.Group
import io.github.saif64.bubble.design.GroupRow
import io.github.saif64.bubble.design.LocalPalette
import io.github.saif64.bubble.design.MessageBubble
import io.github.saif64.bubble.design.Note
import io.github.saif64.bubble.design.Segmented
import io.github.saif64.bubble.design.SettingsPage
import io.github.saif64.bubble.design.Swatches
import io.github.saif64.bubble.design.Toggle
import io.github.saif64.bubble.design.Wallpaper
import io.github.saif64.bubble.design.theirBubbles
import io.github.saif64.bubble.design.themeAccent
import io.github.saif64.bubble.design.wallpaperBrush

/** A change to any settings, from their current values. */
typealias ChangeSettings = ((AppSettings) -> AppSettings) -> Unit

/** The presets after "Default", which is the theme's own accent. */
private val Accents =
    listOf(
        BubbleColors.Green to R.string.colour_green,
        BubbleColors.Purple to R.string.colour_purple,
        BubbleColors.Orange to R.string.colour_orange,
        BubbleColors.Pink to R.string.colour_pink,
        BubbleColors.Teal to R.string.colour_teal,
    )

/** Index of the saved accent among "Default" and the presets; -1 for a custom colour. */
private fun accentIndex(settings: AppSettings): Int {
    val accent = settings.accent?.let(::Color) ?: return 0
    return Accents.indexOfFirst { it.first == accent }.let { if (it < 0) -1 else it + 1 }
}

/** The Settings row's value: "Black · Green". */
@Composable
fun appearanceSummary(settings: AppSettings): String =
    stringResource(themeName(settings.theme)) + " · " +
        stringResource(
            when (val i = accentIndex(settings)) {
                0 -> R.string.colour_theme_default
                -1 -> R.string.colour_custom
                else -> Accents[i - 1].second
            },
        )

private fun themeName(theme: ThemeMode) =
    when (theme) {
        ThemeMode.Light -> R.string.theme_light
        ThemeMode.Dark -> R.string.theme_dark
        ThemeMode.Black -> R.string.theme_black
        ThemeMode.Auto -> R.string.theme_auto
    }

/** The approved "Appearance" screen, with screen 24's colour sheet over it. */
@Composable
fun AppearanceScreen(
    settings: AppSettings,
    onChange: ChangeSettings,
    onWallpaper: () -> Unit,
    onIcon: () -> Unit,
    onBack: () -> Unit,
) {
    var picking by remember { mutableStateOf(false) }
    Box {
        SettingsPage(stringResource(R.string.settings_appearance), onBack) {
            Column(
                Modifier
                    .padding(start = 12.dp, end = 12.dp, top = 14.dp, bottom = 12.dp)
                    .fillMaxWidth()
                    .border(0.5.dp, BubbleColors.Separator, BubbleShapes.Card)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                MessageBubble(stringResource(R.string.preview_in), outgoing = false)
                MessageBubble(stringResource(R.string.preview_out), outgoing = true, modifier = Modifier.align(Alignment.End))
            }
            Group {
                Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 2.dp)) {
                    ControlLabel(stringResource(R.string.appearance_theme))
                    Segmented(
                        ThemeMode.entries.map { stringResource(themeName(it)) },
                        settings.theme.ordinal,
                        { i -> onChange { it.copy(theme = ThemeMode.entries[i]) } },
                        margin = PaddingValues(vertical = 8.dp),
                    )
                    ControlLabel(stringResource(R.string.appearance_accent))
                    Swatches(
                        listOf(themeAccent(LocalPalette.current.light)) + Accents.map { it.first },
                        listOf(stringResource(R.string.colour_theme_default)) + Accents.map { stringResource(it.second) },
                        accentIndex(settings),
                        { i -> onChange { it.copy(accent = if (i == 0) null else Accents[i - 1].first.toArgb()) } },
                        customName = stringResource(R.string.colour_custom),
                        onCustom = { picking = true },
                    )
                    ControlLabel(stringResource(R.string.appearance_theirs))
                    val theirs = stringResource(R.string.appearance_theirs)
                    val choices = theirBubbles(LocalPalette.current.light)
                    Swatches(
                        choices,
                        List(choices.size) { "$theirs ${it + 1}" },
                        settings.theirBubble,
                        { i -> onChange { it.copy(theirBubble = i) } },
                    )
                    val sizeLabel = stringResource(R.string.appearance_text_size)
                    ControlLabel(sizeLabel)
                    // Saved on release, so the whole app doesn't re-layout while the knob is dragged.
                    var size by remember(settings.textScale) { mutableFloatStateOf(settings.textScale) }
                    BubbleSlider(size, { size = it }, sizeLabel, range = 0.85f..1.3f, onChangeFinished = {
                        onChange { it.copy(textScale = size) }
                    })
                }
            }
            Group {
                val contrast = stringResource(R.string.appearance_high_contrast)
                GroupRow(contrast, trailing = {
                    Toggle(settings.highContrast, { on -> onChange { it.copy(highContrast = on) } }, contrast)
                })
                GroupRow(
                    stringResource(R.string.appearance_wallpaper),
                    onClick = onWallpaper,
                    value = wallpaperName(settings.wallpaper),
                    chevron = true,
                )
                GroupRow(
                    stringResource(R.string.appearance_icon),
                    onClick = onIcon,
                    value = stringResource(AppIcon.entries.getOrElse(settings.appIcon) { AppIcon.Green }.label),
                    chevron = true,
                    last = true,
                )
            }
        }
        if (picking) {
            ColorSheet(
                stringResource(R.string.colour_title_mine),
                BubbleColors.Accent,
                onDone = { argb ->
                    onChange { it.copy(accent = argb) }
                    picking = false
                },
                onDismiss = { picking = false },
            )
        }
    }
}

@Composable
private fun wallpaperName(choice: Int) =
    when (choice) {
        0 -> stringResource(R.string.wallpaper_none)
        WALLPAPER_PHOTO -> stringResource(R.string.wallpaper_photo)
        else -> stringResource(R.string.wallpaper_gradient, choice)
    }

/** Screen 25: preview, none, four gradients or a photo, and how much to dim it. */
@Composable
fun WallpaperScreen(
    wallpaper: ChatWallpaper,
    onPick: (Int) -> Unit,
    onPhoto: () -> Unit,
    onDim: (Float) -> Unit,
    onBack: () -> Unit,
) {
    SettingsPage(stringResource(R.string.appearance_wallpaper), onBack) {
        Box(Modifier.padding(start = 12.dp, end = 12.dp, top = 14.dp, bottom = 12.dp).clip(BubbleShapes.Card)) {
            Wallpaper(wallpaper, Modifier.matchParentSize())
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                MessageBubble(stringResource(R.string.preview_in), outgoing = false)
                MessageBubble(stringResource(R.string.preview_out_short), outgoing = true, modifier = Modifier.align(Alignment.End))
            }
        }
        (0..WALLPAPER_PHOTO).chunked(3).forEach { row ->
            Row(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { choice ->
                    val name = wallpaperName(choice)
                    val shape = RoundedCornerShape(12.dp)
                    val on = wallpaper.choice == choice
                    Column(
                        Modifier
                            .weight(1f)
                            .aspectRatio(0.7f)
                            .then(if (on) Modifier.border(2.dp, BubbleColors.Accent, shape).padding(4.dp) else Modifier)
                            .clip(shape)
                            .background(
                                wallpaperBrush(choice) ?: Brush.linearGradient(
                                    List(2) {
                                        if (choice == 0) BubbleColors.Background else BubbleColors.Surface
                                    },
                                ),
                            ).then(if (choice == 0) Modifier.border(1.dp, BubbleColors.Surface3, shape) else Modifier)
                            .selectable(on, role = Role.RadioButton) { if (choice == WALLPAPER_PHOTO) onPhoto() else onPick(choice) }
                            .semantics { contentDescription = name },
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        val small = BubbleType.Default.copy(fontSize = 11.sp)
                        if (choice == 0) Text(name, style = small, color = BubbleColors.TextSecondary)
                        if (choice == WALLPAPER_PHOTO) {
                            Icon(painterResource(BubbleIcons.Image), null, tint = BubbleColors.Accent, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.height(4.dp))
                            Text(name, style = small, color = BubbleColors.Accent)
                        }
                    }
                }
            }
        }
        Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 4.dp)) {
            val dimLabel = stringResource(R.string.wallpaper_dim)
            ControlLabel(dimLabel)
            var dim by remember(wallpaper.dim) { mutableFloatStateOf(wallpaper.dim) }
            BubbleSlider(dim, { dim = it }, dimLabel, range = 0f..0.8f, onChangeFinished = { onDim(dim) })
        }
    }
}

/** Screen 26. */
@Composable
fun AppIconScreen(
    selected: Int,
    onPick: (AppIcon) -> Unit,
    onBack: () -> Unit,
) {
    SettingsPage(stringResource(R.string.appearance_icon), onBack) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 26.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            AppIcon.entries.chunked(3).forEach { row ->
                Row {
                    row.forEach { icon ->
                        val on = icon.ordinal == selected
                        val shape = RoundedCornerShape(18.dp)
                        Column(
                            Modifier.weight(1f).selectable(on, role = Role.RadioButton) { onPick(icon) },
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(
                                Modifier
                                    .size(72.dp)
                                    .then(if (on) Modifier.border(2.dp, BubbleColors.Accent, RoundedCornerShape(22.dp)) else Modifier)
                                    .padding(4.dp)
                                    .background(icon.fill, shape)
                                    .then(
                                        if (icon == AppIcon.Midnight) Modifier.border(1.dp, BubbleColors.Surface3, shape) else Modifier,
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(painterResource(BubbleIcons.Chat), null, tint = icon.glyph, modifier = Modifier.size(32.dp))
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(
                                stringResource(icon.label),
                                style = BubbleType.Default.copy(fontSize = 12.sp),
                                color = BubbleColors.TextSoft,
                            )
                        }
                    }
                }
            }
        }
        Note(stringResource(R.string.icon_note))
    }
}

package io.github.saif64.bubble.settings

import android.content.Context
import io.github.saif64.bubble.AppGraph
import io.github.saif64.bubble.data.WALLPAPER_PHOTO
import io.github.saif64.bubble.rust.Record
import io.github.saif64.bubble.rust.record
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import java.io.File

/** The app's own copy of the picked photo, so it stays after the picker's access ends. */
internal fun paperFile(context: Context) = File(context.filesDir, "wallpaper")

/** What's behind a chat: 0 nothing, 1–4 a gradient preset, [WALLPAPER_PHOTO] [photo]; [dim] darkens it. */
internal data class Paper(
    val choice: Int = 0,
    val dim: Float = 0f,
    val photo: String? = null,
) {
    /** As `Paper` in `rust/src/app/chat/data.rs` reads it. */
    fun packed(): Record = record(choice, (dim * 1000).toInt(), photo)
}

/** The chosen wallpaper. A new photo has a new address, so it is read again. */
internal fun AppGraph.paper(context: Context): Flow<Paper> =
    combine(settings.latest.filterNotNull(), wallpaperVersion) { s, version ->
        val photo = if (s.wallpaper == WALLPAPER_PHOTO) "file://${paperFile(context).path}?$version" else null
        Paper(s.wallpaper, s.wallpaperDim, photo)
    }.distinctUntilChanged()

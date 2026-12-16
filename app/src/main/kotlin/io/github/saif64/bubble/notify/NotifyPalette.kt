package io.github.saif64.bubble.notify

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import io.github.saif64.bubble.design.avatarColor

/** The fixed colours of the palette of 16 Dec 2026 that the notifications and the text island share. */
object NotifyPalette {
    /** Text on a pastel, and on lime. */
    val INK = 0xFF16141A.toInt()

    /** Codes. */
    val LIME = 0xFFD4F54A.toInt()

    /** Above this luminance a colour takes ink, below it white. */
    private const val LIGHT = 0.4f

    /** How far a person's colour is lightened for their bubble in a notification. */
    private const val TINT = 0.35f

    /** A person's bubble in a notification: their colour, lightened (pink #FFC2DC becomes about #FFD6E7). */
    fun bubbleTint(name: String): Int = lerp(avatarColor(name), Color.White, TINT).toArgb()

    /** Words on [colour]: ink on a light one, white on a deep one. */
    fun inkOn(colour: Int): Int = if (Color(colour).luminance() > LIGHT) INK else Color.White.toArgb()
}

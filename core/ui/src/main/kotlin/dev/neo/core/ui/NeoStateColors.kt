package dev.neo.core.ui

import androidx.compose.ui.graphics.Color

data class StatePalette(val background: Color, val content: Color, val contentSecondary: Color)

data class TrackColors(val on: Color, val off: Color)

/**
 * Colours of the "power is on / off / unknown" states. They are fixed, not taken from the theme, so the
 * widget and the screen always look the same. This is the only place where they are written as hex.
 */
object NeoStateColors {
    /** Power is on. */
    val Bright = StatePalette(Color(0xFFFFDF80), Color(0xFF241A00), Color(0xFF4A3B00))

    /** Power is off. */
    val Dark = StatePalette(Color(0xFF1E1F26), Color(0xFFF3F3F7), Color(0xFFC2C3CF))

    /** Nothing to count from. */
    val Neutral = StatePalette(Color(0xFFECECEF), Color(0xFF1B1B1D), Color(0xFF46464A))

    /** Day strip on a [Bright] background. */
    val TrackOnBright = TrackColors(on = Color(0xFFC99400), off = Color(0xFF241A00))

    /** Day strip on a [Dark] background. */
    val TrackOnDark = TrackColors(on = Color(0xFFF2B600), off = Color(0xFF55576A))

    /** Day strip on a screen card. */
    val TrackOnSurface = TrackColors(on = Color(0xFFE0A800), off = Color(0xFF2B2C36))

    val NowMarker = Color(0xFFE5342B)
}

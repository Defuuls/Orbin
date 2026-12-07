package com.orbin.ui.design

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

/**
 * The redesign's palette, taken from the app icon: midnight navy ground, electric indigo-to-cyan
 * accent. One set per theme mode; screens read roles, never raw colours.
 */
@Immutable
data class OrbinColors(
    val ground: Color,
    val surface: Color,
    val surfaceRaised: Color,
    val ink: Color,
    val inkMuted: Color,
    val divider: Color,
    val accent: Color,
    val onAccent: Color,
    val scrim: Color,
) {
    /** The icon's chevron gradient, for the few places that carry the brand (progress, marks). */
    val accentGradient: Brush get() = Brush.horizontalGradient(listOf(Indigo, ElectricBlue, Cyan))

    companion object {
        val Indigo = Color(0xFF5B5BFF)
        val ElectricBlue = Color(0xFF229BFF)
        val Cyan = Color(0xFF00D4FF)

        val Dark =
            OrbinColors(
                ground = Color(0xFF0A1029),
                surface = Color(0xFF121A3A),
                surfaceRaised = Color(0xFF1A2350),
                ink = Color(0xFFEEF2FF),
                inkMuted = Color(0xFFA5B0D6),
                divider = Color(0xFF26305C),
                accent = Color(0xFF4DA3FF),
                onAccent = Color(0xFF06122B),
                scrim = Color(0xCC000000),
            )

        val Light =
            OrbinColors(
                ground = Color(0xFFF5F7FF),
                surface = Color(0xFFFFFFFF),
                surfaceRaised = Color(0xFFEAEFFF),
                ink = Color(0xFF0B1029),
                inkMuted = Color(0xFF4B5578),
                divider = Color(0xFFD9DFF2),
                accent = Color(0xFF1F5FD6),
                onAccent = Color(0xFFFFFFFF),
                scrim = Color(0x99000000),
            )

        val Amoled =
            Dark.copy(
                ground = Color(0xFF000000),
                surface = Color(0xFF0B0F1E),
                surfaceRaised = Color(0xFF141A30),
                divider = Color(0xFF1C2340),
            )
    }
}

package com.orbin.core.designsystem.theme

import androidx.compose.ui.graphics.Color
import kotlin.math.pow

/**
 * Violet roles mirrored from `:ui` `Accents.Violet` and `color.accent*` in the design spec.
 * `ui-next` and `ui-sync` cannot depend on `:ui`, so they read these constants instead.
 */
object VioletRoles {
    /** `Accents.Violet.fill` / `color.accentFill`. */
    const val FILL_ARGB = 0xFF7C3AED

    /** `Accents.Violet.textOnLight` / `color.accentText` on light. */
    const val TEXT_ON_LIGHT_ARGB = 0xFF6B28D0

    /** `Accents.Violet.textOnDark` / `color.accentText` on dark and AMOLED. */
    const val TEXT_ON_DARK_ARGB = 0xFFA78BFA

    /** `Accents.Violet.mark` / `color.accentMark`. */
    const val MARK_ARGB = 0xFF8B5CF6

    /** `color.accentMark` at alpha `0x1F`, the default unread highlight. */
    const val UNREAD_HIGHLIGHT_ARGB = 0x1F8B5CF6

    val fill = Color(FILL_ARGB)
    val textOnLight = Color(TEXT_ON_LIGHT_ARGB)
    val textOnDark = Color(TEXT_ON_DARK_ARGB)
    val mark = Color(MARK_ARGB)
    val onFill = Color.White
    val unreadHighlight = Color(UNREAD_HIGHLIGHT_ARGB)
}

/**
 * Dark page ground from `:ui` `darkSurfaces.ground`.
 * Ink on a fill when white does not reach 4.5:1.
 */
object MirroredGround {
    const val DARK_ARGB = 0xFF0E0B24
    val dark = Color(DARK_ARGB)
}

private const val FILL_INK_CONTRAST = 4.5f
private const val SRGB_LINEAR_CUTOFF = 0.03928f
private const val SRGB_LINEAR_DIVISOR = 12.92f
private const val SRGB_OFFSET = 0.055f
private const val SRGB_DIVISOR = 1.055f
private const val SRGB_GAMMA = 2.4f
private const val LUMA_RED = 0.2126f
private const val LUMA_GREEN = 0.7152f
private const val LUMA_BLUE = 0.0722f
private const val CONTRAST_LIFT = 0.05f

/** White when it clears 4.5:1 on [fill], otherwise the dark ground. Violet fill keeps white. */
fun inkOnFill(fill: Color): Color =
    if (contrastRatio(VioletRoles.onFill, fill) >= FILL_INK_CONTRAST) {
        VioletRoles.onFill
    } else {
        MirroredGround.dark
    }

/** WCAG relative-luminance contrast of [foreground] on [background]. */
fun contrastRatio(
    foreground: Color,
    background: Color,
): Float {
    fun channel(value: Float): Float =
        if (value <= SRGB_LINEAR_CUTOFF) {
            value / SRGB_LINEAR_DIVISOR
        } else {
            ((value + SRGB_OFFSET) / SRGB_DIVISOR).pow(SRGB_GAMMA)
        }

    fun luminance(color: Color): Float =
        LUMA_RED * channel(color.red) + LUMA_GREEN * channel(color.green) + LUMA_BLUE * channel(color.blue)

    val lighter = maxOf(luminance(foreground), luminance(background))
    val darker = minOf(luminance(foreground), luminance(background))
    return (lighter + CONTRAST_LIFT) / (darker + CONTRAST_LIFT)
}

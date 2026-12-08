package com.orbin.core.designsystem.theme

import androidx.compose.ui.graphics.Color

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

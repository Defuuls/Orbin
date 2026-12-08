package com.orbin.ios

import com.orbin.ui.tokens.Accents

private const val ARGB_MASK = 0xFFFFFFFFL

/** Packed ARGB of the violet accent token. Wallpaper and a saved colour do not replace it. */
fun violetAccentArgb(): Int =
    Accents.Violet.fill.value
        .toLong()
        .and(ARGB_MASK)
        .toInt()

/**
 * Accent the redesigned iOS host paints. While [redesign] is on, [accentName] and [customColorArgb]
 * are ignored and the result is [violetAccentArgb]. The flag-off host paints system colours in Swift
 * and does not call this; a stored custom colour is returned only so this function never yields 0.
 */
fun iosAccentArgb(
    redesign: Boolean,
    @Suppress("UNUSED_PARAMETER") accentName: String,
    customColorArgb: Int,
): Int {
    if (redesign) return violetAccentArgb()
    if (customColorArgb != 0) return customColorArgb
    return violetAccentArgb()
}

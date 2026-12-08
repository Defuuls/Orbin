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
 * Accent the iOS host paints. While [redesign] is on, [accentName] and [customColorArgb] are ignored
 * and the result is [violetAccentArgb]. A non-zero [customColorArgb] is the stored custom colour.
 */
fun iosAccentArgb(
    redesign: Boolean,
    accentName: String,
    customColorArgb: Int,
): Int {
    if (redesign) return violetAccentArgb()
    return if (accentName == "ORBIN" && customColorArgb == 0) violetAccentArgb() else customColorArgb
}

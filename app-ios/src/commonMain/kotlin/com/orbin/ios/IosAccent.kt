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
 * and the result is [violetAccentArgb]. Otherwise a stored custom colour wins, then the legacy accent.
 */
fun iosAccentArgb(
    redesign: Boolean,
    accentName: String,
    customColorArgb: Int,
): Int {
    if (redesign) return violetAccentArgb()
    if (customColorArgb != 0) return customColorArgb
    return legacyAccentArgb(accentName)
}

@Suppress("MagicNumber")
private fun legacyAccentArgb(name: String): Int =
    when (name) {
        "CYAN" -> 0xFF6DD4EC.toInt()
        "BLUE" -> 0xFF60A5FA.toInt()
        "INDIGO" -> 0xFF818CF8.toInt()
        "VIOLET" -> 0xFFA78BFA.toInt()
        "PURPLE" -> 0xFFC084FC.toInt()
        "FUCHSIA" -> 0xFFE879F9.toInt()
        "PINK" -> 0xFFF472B6.toInt()
        "ROSE" -> 0xFFFB7185.toInt()
        "RED" -> 0xFFF87171.toInt()
        "AMBER" -> 0xFFFBBF24.toInt()
        "LIME" -> 0xFFA3E635.toInt()
        "GREEN" -> 0xFF4ADE80.toInt()
        "EMERALD" -> 0xFF34D399.toInt()
        "TEAL" -> 0xFF2DD4BF.toInt()
        else -> violetAccentArgb()
    }

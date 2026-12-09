package com.orbin.app

/**
 * Accent the Android host paints. [violetArgb] is set only while the settings redesign is on:
 * wallpaper, the saved accent, and a custom colour stay stored and are not painted.
 * When it is null, [customArgb] and [accentName] are the stored values the old theme uses.
 */
internal data class SettingsHostAccent(
    val accentName: String,
    val customArgb: Long?,
    val dynamicColor: Boolean,
    val violetArgb: Long?,
)

internal fun settingsHostAccent(
    redesign: Boolean,
    syncDynamicColor: Boolean,
    accentName: String,
    customColorArgb: Long?,
    violetArgb: Long,
): SettingsHostAccent {
    if (redesign) {
        return SettingsHostAccent(
            accentName = "ORBIN",
            customArgb = null,
            dynamicColor = false,
            violetArgb = violetArgb,
        )
    }
    val picked = customColorArgb != null || accentName != "ORBIN"
    return SettingsHostAccent(
        accentName = accentName,
        customArgb = customColorArgb,
        dynamicColor = syncDynamicColor && !picked,
        violetArgb = null,
    )
}

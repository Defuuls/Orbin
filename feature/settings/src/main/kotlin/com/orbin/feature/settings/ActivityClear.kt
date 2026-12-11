package com.orbin.feature.settings

import androidx.annotation.StringRes

/**
 * One store [SettingsViewModel.clearLocalActivity] tries to empty.
 * A failure names the store. The exception text is never shown.
 */
internal enum class ActivityClearPart(
    @StringRes val label: Int,
) {
    HISTORY(R.string.settings_clear_part_history),
    READING(R.string.settings_clear_part_reading),
    SEARCHES(R.string.settings_clear_part_searches),
    DOWNLOADS(R.string.settings_clear_part_downloads),
    WEB_SEARCH(R.string.settings_clear_part_web),
    IMAGES(R.string.settings_clear_part_images),
    VIDEOS(R.string.settings_clear_part_videos),
}

/** "Couldn't clear browsing history, cached images." Names stay in enum order. */
internal fun clearActivityFailureMessage(
    strings: SettingsStrings,
    failed: Set<ActivityClearPart>,
): String {
    val names =
        ActivityClearPart.entries
            .filter { it in failed }
            .joinToString { strings.get(it.label) }
    return strings.get(R.string.settings_clear_activity_failed, names)
}

package com.orbin.ios

/**
 * Opens the redesigned Settings before `ScreenFlags.SETTINGS` flips. Debug and test builds honour
 * [ARGUMENT]. Release builds ignore it. The screen, the accent and the settings model all read
 * [settingsRedesignChosen], so they cannot disagree.
 */
internal object SettingsRedesignLaunch {
    /**
     * Passed as `-OrbinSettingsRedesign YES`. The value keeps UIKit's argument pairs intact; the
     * name is what counts, as with [RootChoice.EXISTING_ROOT_ARGUMENT].
     */
    const val ARGUMENT = "-OrbinSettingsRedesign"
}

/**
 * The one value for this launch. [flag] is `ScreenFlags.SETTINGS`. [testBuild] is a debug or test
 * binary. A release build stays on [flag] even when [arguments] contain
 * [SettingsRedesignLaunch.ARGUMENT].
 */
internal fun settingsRedesignChosen(
    flag: Boolean,
    testBuild: Boolean,
    arguments: List<String>,
): Boolean = flag || (testBuild && SettingsRedesignLaunch.ARGUMENT in arguments)

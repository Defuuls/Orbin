package com.orbin.presentation.settings

/**
 * Addresses the old screens already open. Help is the project wiki
 * (`LibraryNavigation`'s help row). GitHub is the project repository
 * (`CONTACT_URL`, and the old settings project row).
 */
object SettingsLinks {
    const val HELP = "https://github.com/Defuuls/Orbin/wiki"
    const val PROJECT = "https://github.com/Defuuls/Orbin"
}

/**
 * History stays Android-only until Library flips: the old Library has no History, so Settings is
 * the way in. Help and GitHub are on both platforms, in About.
 * Help on iOS opens in the app. Every other external link uses the system browser.
 */
internal fun linkRows(): List<LinkSpec> =
    listOf(
        LinkSpec(
            id = "history",
            section = SettingsSection.HISTORY,
            label = SettingsCopy.HISTORY,
            platform = SettingPlatform.ANDROID,
            destination = LinkDestination.IN_APP,
        ),
        LinkSpec(
            id = "help",
            section = SettingsSection.ABOUT,
            label = SettingsCopy.HELP,
            destination = LinkDestination.EXTERNAL,
            url = SettingsLinks.HELP,
            inAppBrowser = SettingPlatform.IOS,
        ),
        LinkSpec(
            id = "github",
            section = SettingsSection.ABOUT,
            label = SettingsCopy.GITHUB,
            destination = LinkDestination.EXTERNAL,
            url = SettingsLinks.PROJECT,
        ),
    )

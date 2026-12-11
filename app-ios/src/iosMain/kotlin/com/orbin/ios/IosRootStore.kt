package com.orbin.ios

import platform.Foundation.NSUserDefaults

/**
 * The launch record, written into the user defaults as text so a missing or corrupt value is
 * simply "no launch in progress". The write happens in [ComposeRootLaunchGuard.rootWillBuild],
 * before the root is built.
 */
internal object UserDefaultsLaunchStore : ComposeRootLaunchStore {
    private const val STARTED_AT = "orbin.composeRoot.launch.startedAtMillis"
    private val defaults get() = NSUserDefaults.standardUserDefaults

    override var startedAtMillis: Long?
        get() = defaults.stringForKey(STARTED_AT)?.toLongOrNull()
        set(value) {
            if (value == null) {
                defaults.removeObjectForKey(STARTED_AT)
            } else {
                defaults.setObject(value.toString(), forKey = STARTED_AT)
            }
        }
}

/** The selected root tab's [com.orbin.presentation.nav.RootTab.name]. */
internal object UserDefaultsSelectedTabStore : SelectedRootTabStore {
    private const val TAB = "orbin.composeRoot.tab"
    private val defaults get() = NSUserDefaults.standardUserDefaults

    override var tabName: String?
        get() = defaults.stringForKey(TAB)
        set(value) {
            if (value == null) {
                defaults.removeObjectForKey(TAB)
            } else {
                defaults.setObject(value, forKey = TAB)
            }
        }
}

/**
 * Deletes [RootChoice.RETIRED_TRIAL_KEYS] once. The marker is written after the deletions, so a
 * launch that stops halfway tries again. Later launches leave the defaults alone.
 */
internal fun removeRetiredTrialKeysOnce() {
    val defaults = NSUserDefaults.standardUserDefaults
    val alreadyRemoved = defaults.boolForKey(RootChoice.RETIRED_TRIAL_KEYS_REMOVED)
    retiredTrialKeysToRemove(alreadyRemoved).forEach(defaults::removeObjectForKey)
    if (!alreadyRemoved) defaults.setBool(true, forKey = RootChoice.RETIRED_TRIAL_KEYS_REMOVED)
}

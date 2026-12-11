package com.orbin.ios

import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSBundle
import platform.Foundation.NSUserDefaults

/**
 * The launch record, written into the user defaults as text so a missing or corrupt value is
 * simply "no launch in progress". The write happens in [ComposeRootLaunchGuard.rootWillBuild],
 * before the root is built. The miss count and the build it belongs to are kept the same way,
 * so a crash still leaves them for the next launch.
 */
internal object UserDefaultsLaunchStore : ComposeRootLaunchStore {
    private const val STARTED_AT = "orbin.composeRoot.launch.startedAtMillis"
    private const val MISSES = "orbin.composeRoot.launch.consecutiveMisses"
    private const val BUILD = "orbin.composeRoot.launch.countedBuild"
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

    override var consecutiveMisses: Int
        get() = defaults.stringForKey(MISSES)?.toIntOrNull() ?: 0
        set(value) {
            if (value == 0) {
                defaults.removeObjectForKey(MISSES)
            } else {
                defaults.setObject(value.toString(), forKey = MISSES)
            }
        }

    override var countedBuild: String?
        get() = defaults.stringForKey(BUILD)
        set(value) {
            if (value == null) {
                defaults.removeObjectForKey(BUILD)
            } else {
                defaults.setObject(value, forKey = BUILD)
            }
        }
}

/** [CFBundleVersion], the build the miss count belongs to. Empty when the bundle has none. */
@OptIn(ExperimentalForeignApi::class)
internal fun currentAppBuild(): String =
    NSBundle.mainBundle.objectForInfoDictionaryKey("CFBundleVersion") as? String ?: ""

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

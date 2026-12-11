package com.orbin.ios

import com.orbin.presentation.nav.RootTab
import com.orbin.presentation.nav.TabFlags
import com.orbin.presentation.nav.TabScreen
import com.orbin.presentation.nav.screen

/**
 * Every tab of the iOS root reads these, all off. A Phase 2 screen moves its tab onto its real
 * [com.orbin.presentation.flags.ScreenFlags] entry in the PR that draws it here. Until then the
 * existing reader keeps embedding a redesigned screen itself when its flag is on, as it does today.
 */
internal val IOS_ROOT_FLAGS = TabFlags(feed = false, boards = false, library = false, settings = false)

/** The selected root tab, kept across process death. iOS keeps [RootTab.name] in the user defaults. */
internal interface SelectedRootTabStore {
    var tabName: String?
}

/**
 * The tab a new root opens on, and the place a selection is written.
 *
 * [restore] uses a stored name only when [restoredRootTab] says this root can still draw it
 * under [flags]. Anything else is ignored and the root opens on Home. The stored name is left
 * as it was: ignoring it does not erase it.
 */
internal class RootTabPersistence(
    private val store: SelectedRootTabStore,
) {
    fun restore(flags: TabFlags): RootTab = restoredRootTab(store.tabName, flags)

    fun remember(tab: RootTab) {
        store.tabName = tab.name
    }
}

/**
 * The tab to select when the root is created.
 *
 * [stored] is [RootTab.name] from the last selection. It is restored only when it still names a
 * tab this root can draw under [flags]. The iOS root draws a tab's existing screen. A tab whose
 * flag is on would be asked for a redesigned screen the root does not have yet (see `IosRoot`),
 * so that stored tab is not valid for these flags and the root opens on Home. An unknown name,
 * including one from an older build, is ignored the same way.
 */
internal fun restoredRootTab(
    stored: String?,
    flags: TabFlags,
): RootTab {
    val tab = stored?.let { name -> RootTab.entries.firstOrNull { it.name == name } } ?: return RootTab.Home
    return if (tab.screen(flags) == TabScreen.Existing) tab else RootTab.Home
}

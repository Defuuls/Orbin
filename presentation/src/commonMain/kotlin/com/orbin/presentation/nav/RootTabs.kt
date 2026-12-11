package com.orbin.presentation.nav

import androidx.lifecycle.SavedStateHandle
import com.orbin.presentation.flags.ScreenFlags
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The four tabs of the root. Search is a top-bar action, not a tab. */
enum class RootTab { Home, Boards, Library, Settings }

/** What a tab shows: the redesigned screen once its flag is on, the existing screen until then. */
enum class TabScreen { Redesigned, Existing }

/** The [ScreenFlags] that decide each tab's screen. A value of its own so tests can try both. */
data class TabFlags(
    val feed: Boolean,
    val boards: Boolean,
    val library: Boolean,
    val settings: Boolean,
) {
    companion object {
        val current = TabFlags(ScreenFlags.FEED, ScreenFlags.BOARDS, ScreenFlags.LIBRARY, ScreenFlags.SETTINGS)
    }
}

fun RootTab.screen(flags: TabFlags = TabFlags.current): TabScreen {
    val redesigned =
        when (this) {
            RootTab.Home -> flags.feed
            RootTab.Boards -> flags.boards
            RootTab.Library -> flags.library
            RootTab.Settings -> flags.settings
        }
    return if (redesigned) TabScreen.Redesigned else TabScreen.Existing
}

/**
 * [selected] is the tab on screen. [visited] holds the tabs whose screens stay loaded, so going
 * back to one keeps its place; it always contains [selected]. [resets] counts reselections per
 * tab: a host that sees a tab's count change takes that tab back to its top.
 *
 * Every tab still on its existing screen shares one host. [existingTab] is the tab that host
 * shows: the selected tab when it is an existing screen, otherwise the last one that was, so
 * hiding the host does not change what it holds. Null while no existing screen is loaded.
 */
data class RootTabsState(
    val selected: RootTab,
    val visited: Set<RootTab>,
    val resets: Map<RootTab, Int> = emptyMap(),
    val existingTab: RootTab? = null,
) {
    fun resetCount(tab: RootTab): Int = resets[tab] ?: 0
}

/**
 * The root's tab selection. Tabs are loaded the first time they are opened, never before, and stay
 * loaded (at most the four tabs) until the system warns that memory is low.
 *
 * Home's back stack is [home]: switching tabs leaves it as it is, and reselecting Home pops it to
 * the feed. The other tabs' stacks belong to their screens, which reset when [RootTabsState.resets]
 * changes. The selected tab survives process death through [savedState]; the loaded set does not,
 * so a restored root loads only the tab it shows.
 */
class RootTabs(
    private val savedState: SavedStateHandle,
    private val home: Navigator? = null,
    private val flags: TabFlags = TabFlags.current,
) {
    private val stateFlow: MutableStateFlow<RootTabsState>

    init {
        val restored =
            savedState.get<String>(SELECTED_TAB_KEY)?.let { name -> RootTab.entries.firstOrNull { it.name == name } }
        val selected = restored ?: RootTab.Home
        stateFlow = MutableStateFlow(RootTabsState(selected, setOf(selected), existingTab = selected.ifExisting()))
    }

    val state: StateFlow<RootTabsState> = stateFlow.asStateFlow()

    /** Opens [tab], or takes it back to its top when it is already open. */
    fun select(tab: RootTab) {
        val current = stateFlow.value
        if (tab == current.selected) {
            if (tab == RootTab.Home) home?.popToRoot()
            stateFlow.value = current.copy(resets = current.resets + (tab to current.resetCount(tab) + 1))
            return
        }
        savedState[SELECTED_TAB_KEY] = tab.name
        stateFlow.value =
            current.copy(
                selected = tab,
                visited = current.visited + tab,
                existingTab = tab.ifExisting() ?: current.existingTab,
            )
    }

    /** Releases every tab the reader cannot see. They load again when next opened. */
    fun onMemoryWarning() {
        val current = stateFlow.value
        stateFlow.value = current.copy(visited = setOf(current.selected), existingTab = current.selected.ifExisting())
    }

    private fun RootTab.ifExisting(): RootTab? = takeIf { it.screen(flags) == TabScreen.Existing }
}

internal const val SELECTED_TAB_KEY = "orbin.presentation.rootTab"

/**
 * Saved state that opens a root on [selected], with only that tab loaded.
 * A fresh [SavedStateHandle] does not survive the process being killed; a host that keeps the
 * tab's name itself passes it back here on the next launch.
 */
fun savedStateWithRootTab(selected: RootTab): SavedStateHandle =
    SavedStateHandle().also { saved -> saved[SELECTED_TAB_KEY] = selected.name }

package com.orbin.ios

import com.orbin.presentation.nav.RootTab
import com.orbin.presentation.nav.RootTabs
import com.orbin.presentation.nav.savedStateWithRootTab
import kotlin.test.Test
import kotlin.test.assertEquals

class RootTabPersistenceTest {
    private class MemoryStore : SelectedRootTabStore {
        override var tabName: String? = null
    }

    private val store = MemoryStore()
    private val persistence = RootTabPersistence(store)

    @Test
    fun nothingStoredOpensHome() {
        val tab = persistence.restore(IOS_ROOT_FLAGS)
        val tabs = RootTabs(savedStateWithRootTab(tab), flags = IOS_ROOT_FLAGS)

        assertEquals(RootTab.Home, tab)
        assertEquals(RootTab.Home, tabs.state.value.selected)
        assertEquals(setOf(RootTab.Home), tabs.state.value.visited)
    }

    @Test
    fun aSelectedTabIsRestoredAndOnlyItIsLoaded() {
        persistence.remember(RootTab.Boards)
        val tab = persistence.restore(IOS_ROOT_FLAGS)
        val tabs = RootTabs(savedStateWithRootTab(tab), flags = IOS_ROOT_FLAGS)

        assertEquals(RootTab.Boards, tab)
        assertEquals(RootTab.Boards, tabs.state.value.selected)
        assertEquals(setOf(RootTab.Boards), tabs.state.value.visited)
    }

    @Test
    fun everyCurrentTabIsValidForTheIosFlags() {
        RootTab.entries.forEach { tab ->
            persistence.remember(tab)
            assertEquals(tab, persistence.restore(IOS_ROOT_FLAGS), tab.name)
        }
    }

    @Test
    fun aStoredTabTheFlagsCannotDrawIsIgnored() {
        val settingsRedesigned = IOS_ROOT_FLAGS.copy(settings = true)
        persistence.remember(RootTab.Settings)

        assertEquals(RootTab.Home, persistence.restore(settingsRedesigned))
        assertEquals("Settings", store.tabName)

        persistence.remember(RootTab.Library)
        assertEquals(RootTab.Library, persistence.restore(settingsRedesigned))
    }

    @Test
    fun anUnknownStoredNameIsIgnored() {
        store.tabName = "Posts"
        assertEquals(RootTab.Home, persistence.restore(IOS_ROOT_FLAGS))

        store.tabName = "Search"
        assertEquals(RootTab.Home, persistence.restore(IOS_ROOT_FLAGS))
    }
}

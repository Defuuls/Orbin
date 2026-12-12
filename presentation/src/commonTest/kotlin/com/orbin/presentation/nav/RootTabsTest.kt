package com.orbin.presentation.nav

import androidx.lifecycle.SavedStateHandle
import com.orbin.core.model.BoardId
import com.orbin.core.model.ProviderId
import com.orbin.core.model.ThreadId
import com.orbin.core.model.ThreadKey
import com.orbin.presentation.FakeSiteRegistry
import com.orbin.presentation.fourchanSite
import com.orbin.presentation.runOnMain
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TabScreenTest {
    private val allOff = TabFlags(feed = false, boards = false, library = false, settings = false)

    /** The iOS reader maps these names onto its own tabs (`NativeTab(rootTabName:)` in Swift). */
    @Test
    fun theTabNamesTheIosReaderMapsStayTheSame() {
        assertEquals(listOf("Home", "Boards", "Library", "Settings"), RootTab.entries.map { it.name })
    }

    @Test
    fun everyTabShowsItsExistingScreenWhileItsFlagIsOff() {
        RootTab.entries.forEach { assertEquals(TabScreen.Existing, it.screen(allOff), it.name) }
    }

    @Test
    fun eachFlagTurnsOnOnlyItsOwnTab() {
        val cases =
            mapOf(
                RootTab.Home to allOff.copy(feed = true),
                RootTab.Boards to allOff.copy(boards = true),
                RootTab.Library to allOff.copy(library = true),
                RootTab.Settings to allOff.copy(settings = true),
            )
        cases.forEach { (on, flags) ->
            RootTab.entries.forEach { tab ->
                val expected = if (tab == on) TabScreen.Redesigned else TabScreen.Existing
                assertEquals(expected, tab.screen(flags), "$tab with $on's flag on")
            }
        }
    }

    @Test
    fun theShippedFlagsAreTheBuildsScreenFlags() {
        assertEquals(
            TabFlags(
                com.orbin.presentation.flags.ScreenFlags.FEED,
                com.orbin.presentation.flags.ScreenFlags.BOARDS,
                com.orbin.presentation.flags.ScreenFlags.LIBRARY,
                com.orbin.presentation.flags.ScreenFlags.SETTINGS,
            ),
            TabFlags.current,
        )
    }
}

class RootTabsTest {
    @Test
    fun itOpensOnHomeWithOnlyHomeLoaded() {
        val off = TabFlags(feed = false, boards = false, library = false, settings = false)
        assertEquals(
            RootTabsState(RootTab.Home, setOf(RootTab.Home), existingTab = RootTab.Home),
            RootTabs(SavedStateHandle(), flags = off).state.value,
        )
        assertEquals(
            RootTabsState(RootTab.Home, setOf(RootTab.Home), existingTab = null),
            RootTabs(SavedStateHandle(), flags = off.copy(feed = true)).state.value,
        )
    }

    @Test
    fun theSharedExistingHostKeepsItsTabWhileARedesignedTabIsShown() {
        val flags = TabFlags(feed = false, boards = true, library = false, settings = true)
        val tabs = RootTabs(SavedStateHandle(), flags = flags)

        tabs.select(RootTab.Library)
        assertEquals(RootTab.Library, tabs.state.value.existingTab)
        tabs.select(RootTab.Boards)
        assertEquals(RootTab.Library, tabs.state.value.existingTab)
        tabs.select(RootTab.Home)
        assertEquals(RootTab.Home, tabs.state.value.existingTab)
    }

    @Test
    fun withEveryFlagOnThereIsNoExistingHost() {
        val flags = TabFlags(feed = true, boards = true, library = true, settings = true)
        val tabs = RootTabs(SavedStateHandle(), flags = flags)
        RootTab.entries.forEach(tabs::select)

        assertEquals(null, tabs.state.value.existingTab)
    }

    @Test
    fun aMemoryWarningReleasesTheExistingHostWhenARedesignedTabIsShown() {
        val flags = TabFlags(feed = false, boards = true, library = false, settings = false)
        val tabs = RootTabs(SavedStateHandle(), flags = flags)
        tabs.select(RootTab.Boards)

        tabs.onMemoryWarning()

        assertEquals(null, tabs.state.value.existingTab)
        assertEquals(setOf(RootTab.Boards), tabs.state.value.visited)
    }

    @Test
    fun aTabLoadsTheFirstTimeItIsOpenedAndStaysLoaded() {
        val tabs = RootTabs(SavedStateHandle())

        tabs.select(RootTab.Library)
        tabs.select(RootTab.Home)

        assertEquals(RootTab.Home, tabs.state.value.selected)
        assertEquals(setOf(RootTab.Home, RootTab.Library), tabs.state.value.visited)
    }

    @Test
    fun atMostTheFourTabsStayLoaded() {
        val tabs = RootTabs(SavedStateHandle())

        repeat(3) { RootTab.entries.forEach(tabs::select) }

        assertEquals(RootTab.entries.toSet(), tabs.state.value.visited)
        assertTrue(tabs.state.value.visited.size <= 4)
    }

    @Test
    fun aMemoryWarningKeepsOnlyTheTabOnScreen() {
        val tabs = RootTabs(SavedStateHandle())
        RootTab.entries.forEach(tabs::select)

        tabs.onMemoryWarning()

        assertEquals(setOf(RootTab.Settings), tabs.state.value.visited)
        assertEquals(RootTab.Settings, tabs.state.value.selected)
        tabs.select(RootTab.Boards)
        assertEquals(setOf(RootTab.Settings, RootTab.Boards), tabs.state.value.visited)
    }

    @Test
    fun reselectingATabResetsOnlyThatTab() {
        val tabs = RootTabs(SavedStateHandle())
        tabs.select(RootTab.Boards)

        tabs.select(RootTab.Boards)
        tabs.select(RootTab.Boards)

        assertEquals(2, tabs.state.value.resetCount(RootTab.Boards))
        assertEquals(0, tabs.state.value.resetCount(RootTab.Home))
        assertEquals(RootTab.Boards, tabs.state.value.selected)
    }

    @Test
    fun switchingToATabDoesNotResetIt() {
        val tabs = RootTabs(SavedStateHandle())
        tabs.select(RootTab.Library)
        tabs.select(RootTab.Home)
        tabs.select(RootTab.Library)

        assertEquals(0, tabs.state.value.resetCount(RootTab.Library))
    }

    @Test
    fun homesBackStackSurvivesSwitchingTabs() =
        runOnMain {
            val home = Navigator(FakeSiteRegistry(listOf(fourchanSite())), SavedStateHandle())
            val tabs = RootTabs(SavedStateHandle(), home)
            home.push(Destination.Board(ProviderId("fourchan"), BoardId("g")))
            home.push(Destination.Thread(threadKey()))

            tabs.select(RootTab.Boards)
            tabs.select(RootTab.Library)
            tabs.select(RootTab.Home)

            assertEquals(3, home.backStack.value.size)
            assertEquals(
                Destination.Thread(threadKey()),
                home.backStack.value
                    .last()
                    .destination,
            )
        }

    @Test
    fun reselectingHomePopsItToTheFeed() =
        runOnMain {
            val home = Navigator(FakeSiteRegistry(listOf(fourchanSite())), SavedStateHandle())
            val tabs = RootTabs(SavedStateHandle(), home)
            home.push(Destination.Board(ProviderId("fourchan"), BoardId("g")))
            home.push(Destination.Thread(threadKey()))

            tabs.select(RootTab.Home)

            assertEquals(listOf(Destination.Feed), home.backStack.value.map { it.destination })
            assertFalse(home.isBackEnabled)
        }

    @Test
    fun theSelectedTabIsRestoredButOnlyItIsLoaded() {
        val off = TabFlags(feed = false, boards = false, library = false, settings = false)
        val settingsOn = off.copy(settings = true)
        assertEquals(
            RootTabsState(RootTab.Settings, setOf(RootTab.Settings), existingTab = RootTab.Settings),
            restoredSettings(off),
        )
        assertEquals(
            RootTabsState(RootTab.Settings, setOf(RootTab.Settings), existingTab = null),
            restoredSettings(settingsOn),
        )
    }

    @Test
    fun anUnknownSavedTabFallsBackToHome() {
        val restored = RootTabs(SavedStateHandle(mapOf(SELECTED_TAB_KEY to "Search")))

        assertEquals(RootTab.Home, restored.state.value.selected)
    }

    @Test
    fun reselectingDoesNotChangeWhatIsSaved() {
        val saved = SavedStateHandle()
        val tabs = RootTabs(saved)
        tabs.select(RootTab.Library)
        tabs.select(RootTab.Library)

        assertEquals("Library", saved.get<String>(SELECTED_TAB_KEY))
    }

    @Test
    fun savedStateOpensOnTheTabItWasGiven() {
        val flags = TabFlags(feed = false, boards = false, library = false, settings = true)
        val tabs = RootTabs(savedStateWithRootTab(RootTab.Library), flags = flags)

        assertEquals(
            RootTabsState(RootTab.Library, setOf(RootTab.Library), existingTab = RootTab.Library),
            tabs.state.value,
        )
    }

    @Test
    fun aStoredLibraryTabOpensTheRedesignedLibrary() {
        val flags = TabFlags(feed = false, boards = false, library = true, settings = true)
        val tabs = RootTabs(savedStateWithRootTab(RootTab.Library), flags = flags)

        assertEquals(
            RootTabsState(RootTab.Library, setOf(RootTab.Library), existingTab = null),
            tabs.state.value,
        )
    }

    @Test
    fun aStoredSettingsTabOpensTheRedesignedSettings() {
        val flags = TabFlags(feed = false, boards = false, library = false, settings = true)
        val tabs = RootTabs(savedStateWithRootTab(RootTab.Settings), flags = flags)

        assertEquals(
            RootTabsState(RootTab.Settings, setOf(RootTab.Settings), existingTab = null),
            tabs.state.value,
        )
    }

    private fun restoredSettings(flags: TabFlags): RootTabsState {
        val saved = SavedStateHandle()
        RootTabs(saved, flags = flags).apply {
            select(RootTab.Boards)
            select(RootTab.Settings)
        }
        return RootTabs(saved, flags = flags).state.value
    }

    private fun threadKey() = ThreadKey(ProviderId("fourchan"), BoardId("g"), ThreadId(7))
}

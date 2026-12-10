@file:OptIn(ExperimentalCoroutinesApi::class)

package com.orbin.presentation.nav

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.navigationevent.DirectNavigationEventInput
import androidx.savedstate.read
import com.orbin.core.model.BoardId
import com.orbin.core.model.PostId
import com.orbin.core.model.ProviderId
import com.orbin.core.model.ThreadId
import com.orbin.core.model.ThreadKey
import com.orbin.presentation.FakeSiteRegistry
import com.orbin.presentation.addedSite
import com.orbin.presentation.copy.MessageKey
import com.orbin.presentation.fourchanSite
import com.orbin.presentation.runOnMain
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class NavigatorStackTest {
    @Test
    fun popToRootClearsEveryPoppedEntryAndKeepsTheFeed() =
        runOnMain {
            val nav = navigator()
            assertFalse(nav.popToRoot())
            val root = nav.backStack.value.single()
            val rootModel = root.viewModel<ClearedViewModel>(viewModelFactory { ClearedViewModel() })
            val board = nav.push(Destination.Board(ProviderId("fourchan"), BoardId("g")))
            val thread = nav.push(Destination.Thread(threadKey()))
            val boardModel = board.viewModel<ClearedViewModel>(viewModelFactory { ClearedViewModel() })
            val threadModel = thread.viewModel<ClearedViewModel>(viewModelFactory { ClearedViewModel() })

            assertTrue(nav.popToRoot())

            assertEquals(listOf(Destination.Feed), nav.destinations())
            assertSame(root, nav.backStack.value.single())
            assertTrue(boardModel.cleared)
            assertTrue(threadModel.cleared)
            assertFalse(rootModel.cleared)
            assertFalse(nav.isBackEnabled)
        }

    @Test
    fun pushThenPopAndBackPastTheRoot() =
        runOnMain {
            val nav = navigator()
            assertFalse(nav.pop())
            assertEquals(listOf(Destination.Feed), nav.destinations())

            val board = nav.push(Destination.Board(ProviderId("fourchan"), BoardId("g")))
            val thread = Destination.Thread(threadKey(), PostId(4))
            val threadEntry = nav.push(thread)
            val threadModel = threadEntry.viewModel<ClearedViewModel>(viewModelFactory { ClearedViewModel() })
            val boardModel = board.viewModel<ClearedViewModel>(viewModelFactory { ClearedViewModel() })
            assertSame(boardModel, board.viewModel<ClearedViewModel>(viewModelFactory { ClearedViewModel() }))

            assertTrue(nav.pop())
            assertTrue(threadModel.cleared)
            assertFalse(boardModel.cleared)
            assertEquals(Destination.Board(ProviderId("fourchan"), BoardId("g")), nav.destinations().last())
            assertTrue(nav.pop())
            assertFalse(nav.pop())
            assertEquals(listOf(Destination.Feed), nav.destinations())
        }

    @Test
    fun systemBackPopsAndStopsAtTheRoot() =
        runOnMain {
            val nav = navigator()
            assertFalse(nav.isBackEnabled)
            nav.push(Destination.Board(ProviderId("fourchan"), BoardId("g")))
            assertTrue(nav.isBackEnabled)
            val input = DirectNavigationEventInput()
            nav.navigationEventDispatcher.addInput(input)
            input.backCompleted()
            advanceUntilIdle()
            assertEquals(listOf(Destination.Feed), nav.destinations())
            assertFalse(nav.isBackEnabled)
            input.backCompleted()
            assertEquals(listOf(Destination.Feed), nav.destinations())
            assertFalse(nav.isBackEnabled)
            nav.navigationEventDispatcher.removeInput(input)
        }

    @Test
    fun expandedWindowKeepsListBesideDetail() =
        runOnMain {
            val nav = navigator()
            nav.push(Destination.Thread(threadKey()))
            val compact = nav.panes(WindowWidth.Compact)
            assertIs<Destination.Thread>(compact.primary.destination)
            assertNull(compact.detail)
            val expanded = nav.panes(WindowWidth.Expanded)
            assertEquals(Destination.Feed, expanded.primary.destination)
            assertIs<Destination.Thread>(expanded.detail?.destination)
            val medium = nav.panes(WindowWidth.Medium)
            assertEquals(Destination.Feed, medium.primary.destination)
            assertIs<Destination.Thread>(medium.detail?.destination)
        }
}

class NavigatorDeepLinkTest {
    @Test
    fun threadLinkAndAddedSiteOpen() =
        runOnMain {
            val nav = navigator()
            val thread = nav.open("https://boards.4chan.org/g/thread/123#p456")
            assertEquals(
                Destination.Thread(
                    ThreadKey(ProviderId("fourchan"), BoardId("g"), ThreadId(123)),
                    PostId(456),
                ),
                thread,
            )
            assertEquals(Destination.Site(ProviderId("site:example.org")), nav.open("site:example.org"))
            assertEquals(Destination.Feed, nav.destinations().first())
        }

    @Test
    fun removedSiteDeepLinkLandsOnAReadableError() =
        runOnMain {
            val nav = navigator()
            val missing = nav.open("site:gone.example")
            val unavailable = assertIs<Destination.Unavailable>(missing)
            assertEquals(ProviderId("site:gone.example"), unavailable.providerId)
            val error = unavailable.uiError()
            assertEquals(MessageKey.ERROR_UNKNOWN_SITE_DETAIL, error?.detail)
            assertEquals(ProviderId("site:gone.example"), error?.siteId)
            assertTrue("Add it again" in error!!.detail.text())
            assertTrue(error.detail.text().isNotBlank())

            val fromUrl = nav.open("https://gone.example/b/res/3.html")
            assertEquals(
                Destination.Unavailable(ProviderId("site:gone.example")),
                fromUrl,
            )
            assertTrue(nav.pop())
            assertEquals(missing, nav.destinations().last())
        }

    @Test
    fun unrecognizedLinkDoesNotCrash() =
        runOnMain {
            val nav = navigator()
            assertEquals(Destination.Unrecognized, nav.open("not a link"))
            val error = Destination.Unrecognized.uiError()
            assertEquals(MessageKey.ERROR_UNRECOGNIZED_LINK_DETAIL, error?.detail)
            assertTrue(error!!.detail.text().isNotBlank())
        }

    @Test
    fun removingASiteReplacesItWithTheError() =
        runOnMain {
            val registry = registry()
            val nav = Navigator(registry, SavedStateHandle())
            advanceUntilIdle()
            nav.open("site:example.org")
            registry.setSites(listOf(fourchanSite()))
            advanceUntilIdle()
            val top = assertIs<Destination.Unavailable>(nav.destinations().last())
            assertEquals(ProviderId("site:example.org"), top.providerId)
            assertTrue("Add it again" in top.uiError()!!.detail.text())
        }

    @Test
    fun readdingARemovedSiteRestoresTheSuspendedEntry() =
        runOnMain {
            val registry = registry()
            val nav = Navigator(registry, SavedStateHandle())
            advanceUntilIdle()
            val thread = nav.open("https://boards.4chan.org/g/thread/123")
            registry.setSites(listOf(addedSite()))
            advanceUntilIdle()
            assertIs<Destination.Unavailable>(nav.destinations().last())
            registry.setSites(listOf(fourchanSite(), addedSite()))
            advanceUntilIdle()
            assertEquals(thread, nav.destinations().last())
        }
}

class NavigatorRestoreTest {
    @Test
    fun processDeathRoundTripRestoresTheBackStack() =
        runOnMain {
            val handle = SavedStateHandle()
            val nav = Navigator(registry(), handle)
            advanceUntilIdle()
            nav.open("https://boards.4chan.org/g/thread/123")
            nav.push(Destination.Board(ProviderId("fourchan"), BoardId("g")))
            val saved = handle.savedStateProvider().saveState()
            val encoded = saved.read { getString(NAVIGATOR_STATE_KEY) }
            val empty = SavedStateHandle()
            val ignored = Navigator(registry(), empty)
            advanceUntilIdle()
            assertEquals(listOf(Destination.Feed), ignored.destinations())
            val restored = Navigator(registry(), SavedStateHandle(mapOf(NAVIGATOR_STATE_KEY to encoded)))
            advanceUntilIdle()
            assertEquals(nav.destinations(), restored.destinations())
            assertEquals(listOf(Destination.Feed), ignored.destinations())
            assertEquals(nav.entryIds(), restored.entryIds())
            assertNotSame(nav.backStack.value.last(), restored.backStack.value.last())
            val revived =
                restored.backStack.value
                    .last()
                    .viewModel<ClearedViewModel>(viewModelFactory { ClearedViewModel() })
            assertFalse(revived.cleared)
        }

    @Test
    fun corruptSavedStateOpensOnTheRoot() =
        runOnMain {
            val handle = SavedStateHandle(mapOf(NAVIGATOR_STATE_KEY to "not json"))
            val nav = Navigator(registry(), handle)
            advanceUntilIdle()
            assertEquals(listOf(Destination.Feed), nav.destinations())
        }

    @Test
    fun factoryRejectsADifferentClass() =
        runOnMain {
            val entry = navigator().push(Destination.Board(ProviderId("fourchan"), BoardId("g")))
            val error =
                assertFailsWith<IllegalStateException> {
                    entry.viewModel<OtherViewModel>(viewModelFactory { ClearedViewModel() })
                }
            assertTrue(error.message!!.contains("ClearedViewModel"))
            assertTrue(error.message!!.contains("OtherViewModel"))
        }
}

private class OtherViewModel : ViewModel()

private class ClearedViewModel : ViewModel() {
    var cleared = false
        private set

    override fun onCleared() {
        cleared = true
    }
}

private fun registry() = FakeSiteRegistry(listOf(fourchanSite(), addedSite()))

private fun navigator(handle: SavedStateHandle = SavedStateHandle()) = Navigator(registry(), handle)

private fun threadKey() = ThreadKey(ProviderId("fourchan"), BoardId("g"), ThreadId(7))

private fun Navigator.destinations(): List<Destination> = backStack.value.map { it.destination }

private fun Navigator.entryIds(): List<Long> = backStack.value.map { it.id }

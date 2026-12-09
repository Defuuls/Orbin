@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package com.orbin.presentation.feed

import com.orbin.core.model.BoardId
import com.orbin.core.model.ProviderId
import com.orbin.presentation.flags.ScreenFlags
import com.orbin.presentation.state.ScreenState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class FeedViewModelTest {
    @Test
    fun feedFlagStaysOff() {
        assertFalse(ScreenFlags.FEED)
    }

    @Test
    fun refreshFetchesAgainAndShowsIt() =
        runFeed {
            val gate = CompletableDeferred<Unit>()
            val site = homeSite(thread("alpha", "g", 1)).also { it.gate = gate }
            val reader = FakeFeedReader().apply { follow("alpha", "g") }
            val model = FeedViewModel(com.orbin.presentation.FakeSiteRegistry(listOf(site)), reader) { NOW }
            advanceUntilIdle()
            gate.complete(Unit)
            advanceUntilIdle()
            assertEquals(1, site.calls)
            val again = CompletableDeferred<Unit>()
            site.gate = again
            model.onIntent(FeedIntent.Refresh)
            val refreshing = model.state.value
            assertIs<ScreenState.Content<FeedContent>>(refreshing)
            assertTrue(refreshing.refreshing)
            again.complete(Unit)
            advanceUntilIdle()
            assertEquals(2, site.calls)
            assertFalse((model.state.value as ScreenState.Content).refreshing)
        }

    @Test
    fun retrySiteReloadsThatSite() =
        runFeed {
            val site = homeSite(thread("alpha", "g", 1))
            val model = feed(site)
            val before = site.calls
            model.onIntent(FeedIntent.RetrySite(ProviderId("alpha")))
            advanceUntilIdle()
            assertTrue(site.calls > before)
        }

    @Test
    fun openPostEmitsTheThread() =
        runFeed {
            val model = feed(homeSite(thread("alpha", "g", 4)))
            val seen = mutableListOf<FeedEffect>()
            val job = launch { model.effects.collect { seen += it } }
            model.onIntent(
                FeedIntent.OpenPost(
                    model
                        .shown()
                        .posts
                        .single()
                        .id,
                ),
            )
            advanceUntilIdle()
            assertIs<FeedEffect.Open>(seen.single())
            job.cancel()
        }

    @Test
    fun playPostEmitsTheFile() =
        runFeed {
            val model = feed(homeSite(thread("alpha", "g", 4)))
            val seen = mutableListOf<FeedEffect>()
            val job = launch { model.effects.collect { seen += it } }
            model.onIntent(
                FeedIntent.PlayPost(
                    model
                        .shown()
                        .posts
                        .single()
                        .id,
                ),
            )
            advanceUntilIdle()
            assertIs<FeedEffect.Play>(seen.single())
            job.cancel()
        }

    @Test
    fun revealMediaKeepsTheCoverOff() =
        runFeed {
            val model = feed(homeSite(thread("alpha", "g", 1)))
            val id =
                model
                    .shown()
                    .posts
                    .single()
                    .id
            model.onIntent(FeedIntent.RevealMedia(id))
            advanceUntilIdle()
            assertTrue(id in model.shown().revealed)
        }

    @Test
    fun hidePostDropsItUntilUnhidden() =
        runFeed {
            val model = feed(homeSite(thread("alpha", "g", 1), thread("alpha", "g", 2)))
            val id =
                model
                    .shown()
                    .posts
                    .first()
                    .id
            model.onIntent(FeedIntent.HidePost(id))
            advanceUntilIdle()
            assertEquals(1, model.shown().posts.size)
            model.onIntent(FeedIntent.ToggleHidden)
            model.onIntent(FeedIntent.UnhidePost(id))
            advanceUntilIdle()
            assertEquals(2, model.shown().posts.size)
        }

    @Test
    fun setLayoutIsStored() =
        runFeed {
            val reader = FakeFeedReader().apply { follow("alpha", "g") }
            val model = feed(homeSite(thread("alpha", "g", 1)), reader)
            model.onIntent(FeedIntent.SetLayout(FeedLayout.Grid))
            advanceUntilIdle()
            assertEquals(FeedLayout.Grid, reader.overrides.value["home"])
            assertEquals(FeedLayout.Compact, reader.layouts.value)
            assertEquals(FeedLayout.Grid, model.shown().layout)
        }

    @Test
    fun layoutFallsBackToTheCatalogModeUntilASurfaceStoresItsOwn() =
        runFeed {
            val reader =
                FakeFeedReader().apply {
                    follow("alpha", "g")
                    layouts.value = FeedLayout.Grid
                }
            val model = feed(homeSite(thread("alpha", "g", 1)), reader)
            assertEquals(FeedLayout.Grid, model.shown().layout)
            model.onIntent(FeedIntent.SetLayout(FeedLayout.Card))
            advanceUntilIdle()
            assertEquals(FeedLayout.Card, model.shown().layout)
            model.onIntent(FeedIntent.SetTarget(FeedTarget.Board(ProviderId("alpha"), BoardId("g"))))
            advanceUntilIdle()
            assertEquals(FeedLayout.Grid, model.shown().layout)
            model.onIntent(FeedIntent.SetTarget(FeedTarget.Home))
            advanceUntilIdle()
            assertEquals(FeedLayout.Card, model.shown().layout)
        }

    @Test
    fun aCollectorThatStartsAfterAnEffectWasDeliveredSeesNothing() =
        runFeed {
            val model = feed(homeSite(thread("alpha", "g", 4, subject = "Once")))
            val id =
                model
                    .shown()
                    .posts
                    .single()
                    .id
            val delivered = mutableListOf<FeedEffect>()
            val watching = launch { model.effects.collect { delivered += it } }
            advanceUntilIdle()
            model.onIntent(FeedIntent.OpenPost(id))
            advanceUntilIdle()
            assertIs<FeedEffect.Open>(delivered.single())
            watching.cancel()
            val late = mutableListOf<FeedEffect>()
            val again = launch { model.effects.collect { late += it } }
            advanceUntilIdle()
            assertTrue(late.isEmpty())
            again.cancel()
        }

    @Test
    fun setSortOrdersByReplies() =
        runFeed {
            val model =
                feed(
                    homeSite(
                        thread("alpha", "g", 1, replies = 1, bumped = 3_000L),
                        thread("alpha", "g", 2, replies = 9, bumped = 1_000L),
                    ),
                )
            model.onIntent(FeedIntent.SetSort(FeedSortChoice.Replies))
            advanceUntilIdle()
            assertEquals(listOf(2L, 1L), model.shown().posts.map { it.key.thread.value })
        }

    @Test
    fun setTargetStarredDoesNotFollow() =
        runFeed {
            val reader = FakeFeedReader().apply { star("alpha", "g") }
            val site = homeSite(thread("alpha", "g", 1))
            val model = feed(site, reader, FeedTarget.Starred)
            assertEquals(1, model.shown().posts.size)
            assertTrue(reader.subscribed(ProviderId("alpha")).first().isEmpty())
            model.onIntent(FeedIntent.SetTarget(FeedTarget.Home))
            advanceUntilIdle()
            assertIs<ScreenState.Empty>(model.state.value)
        }

    @Test
    fun setWatchedRecordsTheThread() =
        runFeed {
            val reader = FakeFeedReader().apply { follow("alpha", "g") }
            val model = feed(homeSite(thread("alpha", "g", 3, subject = "Hello")), reader)
            val id =
                model
                    .shown()
                    .posts
                    .single()
                    .id
            model.onIntent(FeedIntent.SetWatched(id, true))
            advanceUntilIdle()
            assertTrue(
                model
                    .shown()
                    .posts
                    .single()
                    .watched,
            )
            assertEquals(1, reader.watched.size)
        }

    @Test
    fun setSavedRecordsTheThread() =
        runFeed {
            val reader = FakeFeedReader().apply { follow("alpha", "g") }
            val model = feed(homeSite(thread("alpha", "g", 3)), reader)
            model.onIntent(
                FeedIntent.SetSaved(
                    model
                        .shown()
                        .posts
                        .single()
                        .id,
                    true,
                ),
            )
            advanceUntilIdle()
            assertEquals(listOf(true), reader.saves)
            assertTrue(
                model
                    .shown()
                    .posts
                    .single()
                    .saved,
            )
        }

    @Test
    fun scrollToTopBumpsTheToken() =
        runFeed {
            val model = feed(homeSite(thread("alpha", "g", 1)))
            model.onIntent(FeedIntent.ScrollToTop)
            advanceUntilIdle()
            assertEquals(1, model.shown().scrollToken)
        }

    @Test
    fun showNewFocusesTheUnreadThread() =
        runFeed {
            val reader = FakeFeedReader().apply { follow("alpha", "g") }
            val first = thread("alpha", "g", 1)
            val second = thread("alpha", "g", 2)
            reader.marks.value =
                listOf(
                    com.orbin.core.model.Bookmark(
                        key = second.key,
                        title = "Subject 2",
                        createdAtMillis = NOW,
                        isWatched = true,
                        lastSeenReplyCount = 0,
                        latestReplyCount = 4,
                    ),
                )
            val model = feed(homeSite(first, second), reader)
            model.onIntent(FeedIntent.ShowNew)
            advanceUntilIdle()
            assertEquals(
                model
                    .shown()
                    .posts
                    .first { it.unread > 0 }
                    .id,
                model.shown().focusId,
            )
        }

    @Test
    fun chooseBoardsEmitsWhenHomeIsEmpty() =
        runFeed {
            val reader = FakeFeedReader()
            val model = feed(homeSite(thread("alpha", "g", 1)), reader)
            assertEquals(MessageKeyEmpty, (model.state.value as ScreenState.Empty).reason.id)
            val seen = mutableListOf<FeedEffect>()
            val job = launch { model.effects.collect { seen += it } }
            model.onIntent(FeedIntent.ChooseBoards)
            advanceUntilIdle()
            assertIs<FeedEffect.ChooseBoards>(seen.single())
            job.cancel()
        }

    @Test
    fun hideReadDropsHistory() =
        runFeed {
            val reader = FakeFeedReader().apply { follow("alpha", "g") }
            val item = thread("alpha", "g", 1)
            reader.read.value = setOf(item.key)
            val model = feed(homeSite(item, thread("alpha", "g", 2)), reader)
            model.onIntent(FeedIntent.SetHideRead(true))
            advanceUntilIdle()
            assertEquals(listOf(2L), model.shown().posts.map { it.key.thread.value })
        }

    @Test
    fun toggleHiddenShowsWhatWasHidden() =
        runFeed {
            val model = feed(homeSite(thread("alpha", "g", 1)))
            val id =
                model
                    .shown()
                    .posts
                    .single()
                    .id
            model.onIntent(FeedIntent.HidePost(id))
            model.onIntent(FeedIntent.ToggleHidden)
            advanceUntilIdle()
            assertTrue(model.shown().showingHidden)
            assertEquals(
                id,
                model
                    .shown()
                    .posts
                    .single()
                    .id,
            )
        }

    @Test
    fun openMenuSelectsThePostAndDismissClearsIt() =
        runFeed {
            val model = feed(homeSite(thread("alpha", "g", 8, subject = "Menu")))
            val id =
                model
                    .shown()
                    .posts
                    .single()
                    .id
            model.onIntent(FeedIntent.OpenMenu(id))
            advanceUntilIdle()
            assertEquals(id, model.shown().menuPost?.id)
            model.onIntent(FeedIntent.DismissMenu)
            advanceUntilIdle()
            assertEquals(null, model.shown().menuPost)
        }

    @Test
    fun layoutSheetOpensAndImmersiveDoesNotChangeLayout() =
        runFeed {
            val model = feed(homeSite(thread("alpha", "g", 1)))
            val seen = mutableListOf<FeedEffect>()
            val job = launch { model.effects.collect { seen += it } }
            model.onIntent(FeedIntent.OpenLayout)
            advanceUntilIdle()
            assertTrue(model.shown().layoutSheet)
            model.onIntent(FeedIntent.OpenImmersive)
            advanceUntilIdle()
            assertFalse(model.shown().layoutSheet)
            assertEquals(FeedLayout.Compact, model.shown().layout)
            assertIs<FeedEffect.Immersive>(seen.single())
            job.cancel()
        }

    @Test
    fun moveSelectionStepsAndOpensBesideWhenAsked() =
        runFeed {
            val reader = FakeFeedReader().apply { follow("alpha", "g") }
            val model = feed(homeSite(thread("alpha", "g", 1), thread("alpha", "g", 2)), reader)
            advanceUntilIdle()
            val posts = model.shown().posts
            assertTrue(posts.size >= 2)
            model.onIntent(FeedIntent.MoveSelection(forward = true, openBeside = false))
            advanceUntilIdle()
            assertEquals(posts.first().id, model.shown().focusId)
            assertEquals(1, model.shown().focusToken)
            val seen = mutableListOf<FeedEffect>()
            val job = launch { model.effects.collect { seen += it } }
            model.onIntent(FeedIntent.MoveSelection(forward = true, openBeside = true))
            advanceUntilIdle()
            assertEquals(posts[1].id, model.shown().focusId)
            val opened = assertIs<FeedEffect.Open>(seen.single())
            assertEquals(posts[1].id, opened.post.id)
            job.cancel()
        }

    @Test
    fun moveSelectionOnAnEmptyListStaysPut() =
        runFeed {
            val model = feed(homeSite())
            val before = model.state.value
            val seen = mutableListOf<FeedEffect>()
            val job = launch { model.effects.collect { seen += it } }
            model.onIntent(FeedIntent.MoveSelection(forward = true, openBeside = false))
            model.onIntent(FeedIntent.MoveSelection(forward = false, openBeside = true))
            advanceUntilIdle()
            assertEquals(before, model.state.value)
            assertTrue(seen.isEmpty())
            job.cancel()
        }
}

private val MessageKeyEmpty = com.orbin.presentation.copy.MessageKey.EMPTY_CHOOSE_BOARDS.id

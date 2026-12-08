@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package com.orbin.presentation.search

import com.orbin.core.common.result.DataError
import com.orbin.core.common.result.OrbinResult
import com.orbin.core.model.AppSettings
import com.orbin.core.model.Board
import com.orbin.core.model.BoardId
import com.orbin.presentation.FakeSiteRegistry
import com.orbin.presentation.addedSite
import com.orbin.presentation.copy.MessageKey
import com.orbin.presentation.fourchanSite
import com.orbin.presentation.runOnMain
import com.orbin.presentation.state.ScreenState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.advanceUntilIdle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * Behaviour carried over from the previous search model: followed boards only, partial failure,
 * history, and the website search staying behind strict encrypted DNS.
 */
class SearchCharacterizationTest {
    @Test
    fun searchPopulatesResultsFromFollowedBoards() =
        runOnMain {
            val model = readyModel()
            model.onIntent(SearchIntent.QueryChanged("match"))
            model.onIntent(SearchIntent.Submit)
            advanceUntilIdle()
            assertEquals(listOf("Match"), model.shown().rows.map { it.title })
        }

    @Test
    fun anEmptyScopeAsksForFollowedBoards() =
        runOnMain {
            val model = searchModel(subscribed = { emptySet() })
            advanceUntilIdle()
            model.onIntent(SearchIntent.QueryChanged("kotlin"))
            model.onIntent(SearchIntent.Submit)
            advanceUntilIdle()
            val shown = model.shown()
            assertEquals(SearchResultsPhase.NO_BOARDS, shown.phase)
            assertEquals(MessageKey.SEARCH_FOLLOW_TITLE, shown.notice)
        }

    @Test
    fun aFavoriteWithoutASubscriptionIsExcludedAndNeverQueried() =
        runOnMain {
            val repository = MemorySearch()
            val model =
                searchModel(
                    repository = repository,
                    subscribed = { emptySet() },
                    favorites = { setOf(BoardId("g")) },
                )
            advanceUntilIdle()
            assertTrue(model.followedTargets.value.isEmpty())
            model.onIntent(SearchIntent.QueryChanged("match"))
            model.onIntent(SearchIntent.Submit)
            advanceUntilIdle()
            assertEquals(SearchResultsPhase.NO_BOARDS, model.shown().phase)
            assertTrue(repository.queries.isEmpty())
        }

    @Test
    fun aSearchIsNotStoredUnlessHistoryIsOn() =
        runOnMain {
            val repository = MemorySearch(listOf(sampleHit()))
            val model = searchModel(repository)
            model.followedTargets.first { it.isNotEmpty() }
            model.onIntent(SearchIntent.QueryChanged("kotlin"))
            model.onIntent(SearchIntent.Submit)
            advanceUntilIdle()
            assertTrue(repository.observeRecentQueries().first().isEmpty())
        }

    @Test
    fun aSearchIsStoredWhenHistoryIsOn() =
        runOnMain {
            val repository = MemorySearch(listOf(sampleHit()))
            val model = searchModel(repository, settings = AppSettings.Default.copy(saveSearchHistory = true))
            model.followedTargets.first { it.isNotEmpty() }
            model.onIntent(SearchIntent.QueryChanged("kotlin"))
            model.onIntent(SearchIntent.Submit)
            advanceUntilIdle()
            assertEquals(listOf("kotlin"), repository.observeRecentQueries().first())
        }

    @Test
    fun nsfwBoardsAreSearchedLikeAnyOther() =
        runOnMain {
            val boards = listOf(Board(BoardId("g"), "Technology"), Board(BoardId("b"), "Random", isNsfw = true))
            val model = searchModel(boards = boards, subscribed = { setOf(BoardId("g"), BoardId("b")) })
            val codes = model.followedTargets.first { it.size == 2 }.map { it.board.id.value }
            assertEquals(listOf("b", "g"), codes.sorted())
        }

    @Test
    fun oneBoardFailingLeavesTheOtherBoardsResults() =
        runOnMain {
            val boards = listOf(Board(BoardId("g"), "Technology"), Board(BoardId("v"), "Games"))
            val repository =
                MemorySearch(
                    onSearch = { query ->
                        if (query.board == BoardId("g")) {
                            OrbinResult.Failure(DataError.Offline())
                        } else {
                            OrbinResult.Success(listOf(sampleHit()))
                        }
                    },
                )
            val model = searchModel(repository, boards = boards, subscribed = { boards.map { it.id }.toSet() })
            model.followedTargets.first { it.size == 2 }
            model.onIntent(SearchIntent.QueryChanged("match"))
            model.onIntent(SearchIntent.Submit)
            advanceUntilIdle()
            val state = model.state.value
            assertIs<ScreenState.Content<SearchContent>>(state)
            assertEquals(listOf("Match"), state.data.rows.map { it.title })
            assertEquals(1, state.partialFailures.size)
            assertEquals(
                MessageKey.ERROR_OFFLINE_DETAIL,
                state.partialFailures
                    .single()
                    .error.detail,
            )
            assertEquals(
                MessageKey.ERROR_NETWORK_DNS_HINT,
                state.partialFailures
                    .single()
                    .error.hint,
            )
        }

    @Test
    fun everyBoardFailingSurfacesTheEncryptedDnsHint() =
        runOnMain {
            val repository = MemorySearch(onSearch = { OrbinResult.Failure(DataError.Offline()) })
            val model = searchModel(repository)
            model.followedTargets.first { it.isNotEmpty() }
            model.onIntent(SearchIntent.QueryChanged("match"))
            model.onIntent(SearchIntent.Submit)
            advanceUntilIdle()
            val shown = model.shown()
            assertEquals(SearchResultsPhase.FAILED, shown.phase)
            assertEquals(MessageKey.ERROR_OFFLINE_DETAIL, shown.failure?.detail)
            assertEquals(MessageKey.ERROR_NETWORK_DNS_HINT, shown.failure?.hint)
        }

    @Test
    fun matchingSubscribedBoardsKeepTheirSitesAndAFavoriteOnlySiteIsExcluded() =
        runOnMain {
            val first = fourchanSite()
            val second = addedSite("bbw.example")
            val favoriteOnly = addedSite("favorite.example")
            val registry = FakeSiteRegistry(listOf(first, second, favoriteOnly))
            val repository =
                MemorySearch(onSearch = { query ->
                    OrbinResult.Success(listOf(sampleHit(query.provider.value)))
                })
            val model =
                searchModel(
                    repository = repository,
                    registry = registry,
                    subscribed = { provider ->
                        if (provider ==
                            favoriteOnly.metadata.id
                        ) {
                            emptySet()
                        } else {
                            setOf(BoardId("g"))
                        }
                    },
                    favorites = { provider ->
                        if (provider ==
                            favoriteOnly.metadata.id
                        ) {
                            setOf(BoardId("g"))
                        } else {
                            emptySet()
                        }
                    },
                )
            model.followedTargets.first { it.size == 2 }
            model.onIntent(SearchIntent.QueryChanged("match"))
            model.onIntent(SearchIntent.Submit)
            advanceUntilIdle()
            assertEquals(setOf(first.metadata.id, second.metadata.id), repository.queries.map { it.provider }.toSet())
            assertEquals(setOf(BoardId("g")), repository.queries.map { it.board }.toSet())
            assertEquals(2, model.shown().rows.size)
        }

    @Test
    fun aBoardThatIsBothFavoriteAndSubscribedIsSearchedOnce() =
        runOnMain {
            val repository = MemorySearch(onSearch = { OrbinResult.Success(emptyList()) })
            val model = searchModel(repository, favorites = { setOf(BoardId("g")) })
            model.followedTargets.first { it.isNotEmpty() }
            model.onIntent(SearchIntent.QueryChanged("match"))
            model.onIntent(SearchIntent.Submit)
            advanceUntilIdle()
            assertEquals(1, repository.queries.size)
            assertEquals(SearchResultsPhase.NO_MATCHES, model.shown().phase)
        }

    @Test
    fun theWebSessionKeepsItsPageWhileLocalResultsChange() =
        runOnMain {
            val model = searchModel()
            model.webSearchAllowed.first { it }
            val session = checkNotNull(model.webSession)
            session.submit("cats")
            val request = session.state.value
            session.page(
                request.requestUrl,
                """{"recognized":true,"hits":[{"url":"https://boards.4chan.org/g/thread/7#p8","subject":"Cats","comment":"Reply match","name":"Anonymous"}],"next":25}""",
                request.requestId,
            )
            model.onIntent(SearchIntent.QueryChanged("local query"))
            model.onIntent(SearchIntent.Submit)
            advanceUntilIdle()
            assertSame(session, model.webSession)
            assertEquals(request.requestId, session.state.value.requestId)
            assertEquals(
                8L,
                session.state.value.hits
                    .single()
                    .link.post
                    ?.value,
            )
            assertEquals(25, session.state.value.nextOffset)
        }

    @Test
    fun webSearchIsOfferedOnceSettingsAllowTheSystemResolver() =
        runOnMain {
            val model = searchModel()
            val browser = RecordingBrowser()
            assertTrue(model.webSearchAllowed.first { it })
            assertSame(browser, model.attachWebBrowser { browser })
            assertSame(browser, model.attachWebBrowser { error("created twice") })
        }

    @Test
    fun strictEncryptedDnsNeverCreatesTheSearchBrowser() =
        runOnMain {
            val model = searchModel(settings = AppSettings.Default.copy(strictDohEnabled = true))
            advanceUntilIdle()
            assertTrue(!model.webSearchAllowed.value)
            assertNull(model.attachWebBrowser { error("browser created") })
        }

    @Test
    fun turningStrictEncryptedDnsOnClosesABrowserThatIsAlreadyOpen() =
        runOnMain {
            val settings = MemorySettings()
            val model = searchModel(settingsRepository = settings)
            val browser = RecordingBrowser()
            model.webSearchAllowed.first { it }
            model.attachWebBrowser { browser }
            settings.setStrictDohEnabled(true)
            advanceUntilIdle()
            assertEquals(1, browser.closes)
            assertNull(model.attachWebBrowser { error("browser created") })
        }

    @Test
    fun followedBoardsFollowSitesBeingAddedAndRemoved() =
        runOnMain {
            val builtIn = fourchanSite()
            val extra = addedSite()
            val registry = FakeSiteRegistry(listOf(builtIn))
            val model = searchModel(registry = registry)
            assertEquals(1, model.followedTargets.first { it.size == 1 }.size)
            registry.setSites(listOf(builtIn, extra))
            assertEquals(2, model.followedTargets.first { it.size == 2 }.size)
            registry.setSites(listOf(builtIn))
            assertEquals(1, model.followedTargets.first { it.size == 1 }.size)
        }

    @Test
    fun aPermanentlyFilteredHitIsDropped() =
        runOnMain {
            val repository = MemorySearch(listOf(sampleHit().copy(title = "cp thread")))
            val model = searchModel(repository)
            model.followedTargets.first { it.isNotEmpty() }
            model.onIntent(SearchIntent.QueryChanged("match"))
            model.onIntent(SearchIntent.Submit)
            advanceUntilIdle()
            assertEquals(SearchResultsPhase.NO_MATCHES, model.shown().phase)
            assertTrue(model.shown().rows.isEmpty())
        }
}

private class RecordingBrowser : SearchWebBrowser {
    var closes = 0

    override fun close() {
        closes += 1
    }
}

private fun readyModel(): SearchViewModel = searchModel()

private fun SearchViewModel.shown(): SearchContent {
    val state = state.value
    assertIs<ScreenState.Content<SearchContent>>(state)
    return state.data
}

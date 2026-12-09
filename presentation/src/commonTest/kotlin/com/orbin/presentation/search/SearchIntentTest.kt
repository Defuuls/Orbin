@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package com.orbin.presentation.search

import com.orbin.core.model.SearchResult
import com.orbin.presentation.FakeSiteRegistry
import com.orbin.presentation.addedSite
import com.orbin.presentation.fourchanSite
import com.orbin.presentation.runOnMain
import com.orbin.presentation.state.ScreenState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class SearchIntentTest {
    @Test
    fun queryChangedKeepsTheFieldAndDoesNotSearch() =
        runOnMain {
            val repository = MemorySearch(listOf(sampleHit()))
            val model = searchModel(repository)
            model.followedTargets.first { it.isNotEmpty() }

            model.onIntent(SearchIntent.QueryChanged("match"))
            advanceUntilIdle()

            val shown = model.shown()
            assertEquals("match", shown.query)
            assertEquals(SearchResultsPhase.IDLE, shown.phase)
            assertTrue(repository.queries.isEmpty())
        }

    @Test
    fun submitRunsTheQuery() =
        runOnMain {
            val model = searchModel()
            model.followedTargets.first { it.isNotEmpty() }
            model.onIntent(SearchIntent.QueryChanged("match"))

            model.onIntent(SearchIntent.Submit)
            advanceUntilIdle()

            val shown = model.shown()
            assertEquals(SearchResultsPhase.HITS, shown.phase)
            assertEquals(listOf("Match"), shown.rows.map { it.title })
        }

    @Test
    fun blankSubmitIsIgnored() =
        runOnMain {
            val model = searchModel()
            model.onIntent(SearchIntent.QueryChanged("   "))

            model.onIntent(SearchIntent.Submit)
            advanceUntilIdle()

            assertEquals(SearchResultsPhase.IDLE, model.shown().phase)
        }

    @Test
    fun clearQueryReturnsToIdle() =
        runOnMain {
            val model = searchModel()
            model.followedTargets.first { it.isNotEmpty() }
            model.onIntent(SearchIntent.QueryChanged("match"))
            model.onIntent(SearchIntent.Submit)
            advanceUntilIdle()

            model.onIntent(SearchIntent.ClearQuery)
            advanceUntilIdle()

            val shown = model.shown()
            assertEquals("", shown.query)
            assertEquals(SearchResultsPhase.IDLE, shown.phase)
            assertTrue(shown.rows.isEmpty())
        }

    @Test
    fun scopeSelectedOpensWebWhenItIsAllowed() =
        runOnMain {
            val model = searchModel()
            model.webSearchAllowed.first { it }

            model.onIntent(SearchIntent.ScopeSelected(SearchScopeChoice.WEB))

            val shown = model.shown()
            assertEquals(SearchScopeChoice.WEB, shown.scope)
            assertEquals(SearchResultsPhase.IDLE, shown.phase)
            assertTrue(shown.webOffered)
        }

    @Test
    fun scopeSelectedBlocksWebUnderStrictDns() =
        runOnMain {
            val model =
                searchModel(
                    settings =
                        com.orbin.core.model.AppSettings.Default
                            .copy(strictDohEnabled = true),
                )
            advanceUntilIdle()

            model.onIntent(SearchIntent.ScopeSelected(SearchScopeChoice.WEB))

            val shown = model.shown()
            assertEquals(SearchScopeChoice.WEB, shown.scope)
            assertEquals(SearchResultsPhase.WEB_BLOCKED, shown.phase)
            assertTrue(shown.webBlocked)
        }

    @Test
    fun chipSelectedFiltersToOneSource() =
        runOnMain {
            val first = fourchanSite()
            val second = addedSite()
            val registry = FakeSiteRegistry(listOf(first, second))
            val repository =
                MemorySearch(
                    onSearch = { query ->
                        oneHit(sampleHit(query.provider.value))
                    },
                )
            val model = searchModel(repository = repository, registry = registry)
            model.followedTargets.first { it.size == 2 }
            model.onIntent(SearchIntent.QueryChanged("match"))
            model.onIntent(SearchIntent.Submit)
            advanceUntilIdle()

            model.onIntent(SearchIntent.ChipSelected(second.metadata.id.value))

            val shown = model.shown()
            assertEquals(listOf(second.metadata.id.value), shown.rows.map { it.providerId })
            assertEquals(2, shown.matches.size)
        }

    @Test
    fun hitOpenedEmitsThatHit() =
        runOnMain {
            val model = searchModel()
            val opened = mutableListOf<SearchHit>()
            val collect = launch { model.opened.collect { opened += it } }
            model.followedTargets.first { it.isNotEmpty() }
            model.onIntent(SearchIntent.QueryChanged("match"))
            model.onIntent(SearchIntent.Submit)
            advanceUntilIdle()
            val id =
                model
                    .shown()
                    .rows
                    .single()
                    .id

            model.onIntent(SearchIntent.HitOpened(id))
            advanceUntilIdle()

            assertEquals(id, opened.single().id)
            collect.cancel()
        }

    @Test
    fun retryRunsTheSameQueryAgain() =
        runOnMain {
            val repository = MemorySearch(listOf(sampleHit()))
            val model = searchModel(repository)
            model.followedTargets.first { it.isNotEmpty() }
            model.onIntent(SearchIntent.QueryChanged("match"))
            model.onIntent(SearchIntent.Submit)
            advanceUntilIdle()

            model.onIntent(SearchIntent.Retry)
            advanceUntilIdle()

            assertEquals(2, repository.queries.size)
            assertEquals(SearchResultsPhase.HITS, model.shown().phase)
        }

    @Test
    fun recentSelectedSubmitsThatQuery() =
        runOnMain {
            val repository = MemorySearch(listOf(sampleHit()))
            val model =
                searchModel(
                    repository = repository,
                    settings =
                        com.orbin.core.model.AppSettings.Default
                            .copy(saveSearchHistory = true),
                )
            model.followedTargets.first { it.isNotEmpty() }
            model.onIntent(SearchIntent.QueryChanged("kotlin"))
            model.onIntent(SearchIntent.Submit)
            advanceUntilIdle()
            model.onIntent(SearchIntent.ClearQuery)

            model.onIntent(SearchIntent.RecentSelected("kotlin"))
            advanceUntilIdle()

            assertEquals("kotlin", model.shown().query)
            assertEquals(SearchResultsPhase.HITS, model.shown().phase)
        }

    @Test
    fun tabSelectedShowsThatList() =
        runOnMain {
            val model = searchModel()
            model.onIntent(SearchIntent.TabSelected(SearchTab.SAVED))
            assertEquals(SearchTab.SAVED, model.shown().tab)
            model.onIntent(SearchIntent.TabSelected(SearchTab.HISTORY))
            assertEquals(SearchTab.HISTORY, model.shown().tab)
        }

    @Test
    fun savedSelectedRunsThatQuery() =
        runOnMain {
            val repository = MemorySearch(listOf(sampleHit()))
            val id = repository.save("kotlin")
            val model = searchModel(repository)
            model.followedTargets.first { it.isNotEmpty() }
            model.state.first { (it as? ScreenState.Content)?.data?.saved?.isNotEmpty() == true }

            model.onIntent(SearchIntent.SavedSelected(id))
            advanceUntilIdle()

            val shown = model.shown()
            assertEquals("kotlin", shown.query)
            assertEquals(SearchTab.RESULTS, shown.tab)
            assertEquals(SearchResultsPhase.HITS, shown.phase)
        }
}

private fun oneHit(hit: SearchResult) =
    com.orbin.core.common.result.OrbinResult
        .Success(listOf(hit))

private fun SearchViewModel.shown(): SearchContent {
    val state = state.value
    assertIs<ScreenState.Content<SearchContent>>(state)
    return state.data
}

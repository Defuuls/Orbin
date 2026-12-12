package com.orbin.feature.search

import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import com.orbin.core.common.result.DataError
import com.orbin.core.common.result.OrbinResult
import com.orbin.core.model.AppSettings
import com.orbin.core.model.Board
import com.orbin.core.model.BoardId
import com.orbin.core.model.PostId
import com.orbin.core.model.ProviderId
import com.orbin.core.model.SearchQuery
import com.orbin.core.model.SearchResult
import com.orbin.core.model.ThreadId
import com.orbin.core.model.ThreadKey
import com.orbin.core.testing.MainDispatcherRule
import com.orbin.core.testing.repository.FakeBoardPreferencesRepository
import com.orbin.core.testing.repository.FakeBoardRepository
import com.orbin.core.testing.repository.FakeProviderRegistry
import com.orbin.core.testing.repository.FakeSearchRepository
import com.orbin.core.testing.repository.FakeSettingsRepository
import com.orbin.data.search.RetainedSearchBrowser
import com.orbin.domain.repository.BoardPreferencesRepository
import com.orbin.domain.repository.SearchRepository
import com.orbin.domain.usecase.ObserveActiveProviderUseCase
import com.orbin.provider.api.ImageBoardProvider
import com.orbin.provider.api.ProviderMetadata
import com.orbin.provider.api.ProviderRegistry
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

class SearchViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val result =
        SearchResult(
            key = ThreadKey(ProviderId("fourchan"), BoardId("g"), ThreadId(42)),
            title = "Match",
            snippet = "a match",
            matchedPost = PostId(42),
        )

    @Test
    fun `search populates results from the boards you follow`() =
        runTest {
            val viewModel = createViewModel(FakeSearchRepository(listOf(result)))
            viewModel.searchableBoards.first { it.isNotEmpty() }

            viewModel.search("match")

            viewModel.state.test {
                var state = awaitItem()
                while (state !is SearchUiState.Results) state = awaitItem()
                assertThat(state.results.map { it.title }).containsExactly("Match")
            }
        }

    @Test
    fun `blank query is ignored`() =
        runTest {
            val viewModel = createViewModel(FakeSearchRepository(listOf(result)))

            viewModel.search("   ")

            viewModel.state.test {
                assertThat(awaitItem()).isEqualTo(SearchUiState.Idle)
            }
        }

    @Test
    fun `an empty scope asks for followed boards rather than a separate favorites setup`() =
        runTest {
            val viewModel = createViewModel(FakeSearchRepository(), subscribed = emptySet())

            viewModel.search("kotlin")

            val state = viewModel.state.first { it is SearchUiState.Error } as SearchUiState.Error
            assertThat(state.message).isEqualTo("Follow a few boards to search them")
        }

    @Test
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    fun `a favorite without a subscription is excluded and never queried`() =
        runTest {
            val queries = mutableListOf<SearchQuery>()
            val repository =
                object : SearchRepository by FakeSearchRepository() {
                    override suspend fun search(query: SearchQuery): OrbinResult<List<SearchResult>> {
                        queries += query
                        return OrbinResult.Success(listOf(result))
                    }
                }
            val model = createViewModel(repository, subscribed = emptySet(), favorites = setOf(BoardId("g")))
            advanceUntilIdle()
            assertThat(model.searchableBoards.value).isEmpty()

            model.search("match")
            val failed = model.state.first { it is SearchUiState.Error } as SearchUiState.Error
            assertThat(failed.message).isEqualTo("Follow a few boards to search them")
            assertThat(queries).isEmpty()
        }

    @Test
    fun `a search is never stored`() =
        runTest {
            val repo = FakeSearchRepository(listOf(result))
            val viewModel = createViewModel(repo)
            viewModel.searchableBoards.first { it.isNotEmpty() }

            viewModel.search("kotlin")
            viewModel.state.first { it is SearchUiState.Results }

            assertThat(repo.observeRecentQueries().first()).isEmpty()
        }

    @Test
    fun `a search is stored when saveSearchHistory is enabled`() =
        runTest {
            val repo = FakeSearchRepository(listOf(result))
            val viewModel =
                createViewModel(
                    repo,
                    settings = AppSettings.Default.copy(saveSearchHistory = true),
                )
            viewModel.searchableBoards.first { it.isNotEmpty() }

            viewModel.search("kotlin")
            viewModel.state.first { it is SearchUiState.Results }

            assertThat(repo.observeRecentQueries().first()).containsExactly("kotlin")
        }

    @Test
    fun `nsfw boards are searched like any other`() =
        runTest {
            val boards = listOf(Board(BoardId("g"), "Technology"), Board(BoardId("b"), "Random", isNsfw = true))
            val subscribed = setOf(BoardId("g"), BoardId("b"))

            val showing = createViewModel(FakeSearchRepository(), AppSettings.Default, boards, subscribed)

            assertThat(showing.searchableBoards.first { it.size == 2 }.map { it.id.value }).containsExactly("b", "g")
        }

    @Test
    fun `a board that fails leaves the other boards' results`() =
        runTest {
            val boards = listOf(Board(BoardId("g"), "Technology"), Board(BoardId("v"), "Games"))
            val flaky =
                object : SearchRepository by FakeSearchRepository() {
                    override suspend fun search(query: SearchQuery): OrbinResult<List<SearchResult>> =
                        if (query.board == BoardId("g")) {
                            OrbinResult.Failure(DataError.Offline())
                        } else {
                            OrbinResult.Success(listOf(result))
                        }
                }
            val viewModel = createViewModel(flaky, boards = boards, subscribed = boards.map { it.id }.toSet())
            viewModel.searchableBoards.first { it.size == 2 }

            viewModel.search("match")

            val state = viewModel.state.first { it is SearchUiState.Results || it is SearchUiState.Error }
            assertThat(state).isInstanceOf(SearchUiState.Results::class.java)
            assertThat((state as SearchUiState.Results).results.map { it.title }).containsExactly("Match")
        }

    @Test
    fun `matching subscribed boards retain their sites and a favorite only site is excluded`() =
        runTest {
            val firstId = ProviderId("fourchan")
            val secondId = ProviderId("bbwchan")
            val favoriteOnly = ProviderId("favorite-only")
            val providers =
                listOf(firstId, secondId, favoriteOnly).map { id ->
                    mockk<ImageBoardProvider> {
                        every { metadata } returns ProviderMetadata(id, id.value, "https://example.org")
                    }
                }
            val registry =
                object : ProviderRegistry {
                    override fun all(): List<ImageBoardProvider> = providers

                    override fun default(): ImageBoardProvider = providers.first()

                    override fun get(id: ProviderId): ImageBoardProvider? = providers.find { it.metadata.id == id }
                }
            val preferences =
                object : BoardPreferencesRepository by FakeBoardPreferencesRepository(emptySet()) {
                    override fun observeSubscribedBoards(provider: ProviderId): Flow<Set<BoardId>> =
                        flowOf(if (provider != favoriteOnly) setOf(BoardId("g")) else emptySet())

                    override fun observeFavoriteBoards(provider: ProviderId): Flow<Set<BoardId>> =
                        flowOf(if (provider == favoriteOnly) setOf(BoardId("g")) else emptySet())
                }
            val queries = mutableListOf<SearchQuery>()
            val repository =
                object : SearchRepository by FakeSearchRepository() {
                    override suspend fun search(query: SearchQuery): OrbinResult<List<SearchResult>> {
                        queries += query
                        return OrbinResult.Success(
                            listOf(result.copy(key = result.key.copy(provider = query.provider))),
                        )
                    }
                }
            val settings = FakeSettingsRepository()
            val model =
                SearchViewModel(
                    searchRepository = repository,
                    boardRepository = FakeBoardRepository(),
                    boardPreferencesRepository = preferences,
                    settingsRepository = settings,
                    registry = registry,
                    observeActiveProvider = ObserveActiveProviderUseCase(registry, settings),
                )
            model.searchableBoards.first { it.size == 2 }
            model.search("match")
            val found = model.state.first { it is SearchUiState.Results } as SearchUiState.Results

            assertThat(queries.map { it.provider }).containsExactly(firstId, secondId)
            assertThat(queries.map { it.board }).containsExactly(BoardId("g"), BoardId("g"))
            assertThat(found.results.map { it.key.provider }).containsExactly(firstId, secondId)
        }

    @Test
    fun `a board that is both favorite and subscribed is searched once`() =
        runTest {
            val queries = mutableListOf<SearchQuery>()
            val repository =
                object : SearchRepository by FakeSearchRepository() {
                    override suspend fun search(query: SearchQuery): OrbinResult<List<SearchResult>> {
                        queries += query
                        return OrbinResult.Success(emptyList())
                    }
                }
            val model = createViewModel(repository, favorites = setOf(BoardId("g")))
            model.searchableBoards.first { it.isNotEmpty() }
            model.search("match")
            model.state.first { it is SearchUiState.Results }
            assertThat(queries).hasSize(1)
        }

    @Test
    fun `site search session retains a loaded reply and pagination while local results change`() =
        runTest {
            val provider =
                object : ImageBoardProvider by com.orbin.core.testing.repository
                    .FakeImageBoardProvider() {
                    override val metadata =
                        ProviderMetadata(ProviderId("fourchan"), "4chan", "https://boards.4chan.org")
                }
            val model = createViewModel(FakeSearchRepository(listOf(result)), registry = FakeProviderRegistry(provider))
            model.webSearchBoards!!.first { it.isNotEmpty() }
            val session = checkNotNull(model.webSearchSession)
            session.submit("cats")
            val request = session.state.value
            session.page(
                request.requestUrl,
                """{"recognized":true,"hits":[{"url":"https://boards.4chan.org/g/thread/7#p8","subject":"Cats","comment":"Reply match","name":"Anonymous"}],"next":25}""",
                request.requestId,
            )
            model.search("local query")
            model.state.first { it is SearchUiState.Results }
            assertThat(model.webSearchSession).isSameInstanceAs(session)
            assertThat(session.state.value.requestId).isEqualTo(request.requestId)
            assertThat(
                session.state.value.hits
                    .single()
                    .link.post
                    ?.value,
            ).isEqualTo(8L)
            assertThat(session.state.value.nextOffset).isEqualTo(25)
        }

    @Test
    fun `web search is offered once settings load without strict encrypted DNS`() =
        runTest {
            val model = createViewModel(FakeSearchRepository(), registry = FakeProviderRegistry(fourchan()))
            val browser = mockk<RetainedSearchBrowser>(relaxed = true)

            assertThat(model.webSearchAllowed.first { it }).isTrue()
            assertThat(model.webSearchBrowser(mockk(relaxed = true)) { _, _ -> browser }).isSameInstanceAs(browser)
            // Retained: asking again must not build a second web view.
            assertThat(model.webSearchBrowser(mockk(relaxed = true)) { _, _ -> error("created twice") })
                .isSameInstanceAs(browser)
        }

    @Test
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    fun `strict encrypted DNS never creates the search web view`() =
        runTest {
            val model =
                createViewModel(
                    FakeSearchRepository(),
                    settings = AppSettings.Default.copy(strictDohEnabled = true),
                    registry = FakeProviderRegistry(fourchan()),
                )
            advanceUntilIdle()

            assertThat(model.webSearchAllowed.value).isFalse()
            assertThat(model.webSearchBrowser(mockk(relaxed = true)) { _, _ -> error("web view created") }).isNull()
        }

    @Test
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    fun `turning strict encrypted DNS on closes a search web view that is already open`() =
        runTest {
            val settings = FakeSettingsRepository()
            val model =
                createViewModel(
                    FakeSearchRepository(),
                    registry = FakeProviderRegistry(fourchan()),
                    settingsRepository = settings,
                )
            val browser = mockk<RetainedSearchBrowser>(relaxed = true)
            model.webSearchAllowed.first { it }
            model.webSearchBrowser(mockk(relaxed = true)) { _, _ -> browser }

            settings.setStrictDohEnabled(true)
            advanceUntilIdle()

            verify(exactly = 1) { browser.close() }
            assertThat(model.webSearchBrowser(mockk(relaxed = true)) { _, _ -> error("web view created") }).isNull()
        }

    @Test
    fun `followed boards to search follow sites being added and removed`() =
        runTest {
            val builtIn = fourchan()
            val added =
                com.orbin.core.testing.repository
                    .FakeImageBoardProvider(id = "site:example.org", displayName = "example.org")
            val registry = FakeProviderRegistry(builtIn)
            val model = createViewModel(FakeSearchRepository(), registry = registry)
            assertThat(model.searchableBoards.value).hasSize(1)

            registry.setSites(listOf(builtIn, added))
            assertThat(model.searchableBoards.value.map { it.id.value }).containsExactly("g", "g")

            registry.setSites(listOf(builtIn))
            assertThat(model.searchableBoards.value).hasSize(1)
        }

    private fun fourchan(): ImageBoardProvider =
        object : ImageBoardProvider by com.orbin.core.testing.repository
            .FakeImageBoardProvider() {
            override val metadata = ProviderMetadata(ProviderId("fourchan"), "4chan", "https://boards.4chan.org")
        }

    private fun createViewModel(
        repository: SearchRepository,
        settings: AppSettings = AppSettings.Default,
        boards: List<Board> = listOf(Board(BoardId("g"), "Technology")),
        subscribed: Set<BoardId> = setOf(BoardId("g")),
        favorites: Set<BoardId> = emptySet(),
        registry: ProviderRegistry = FakeProviderRegistry(),
        settingsRepository: FakeSettingsRepository = FakeSettingsRepository(settings),
    ): SearchViewModel =
        SearchViewModel(
            searchRepository = repository,
            boardRepository = FakeBoardRepository(boards),
            boardPreferencesRepository = FakeBoardPreferencesRepository(subscribed, favorites),
            settingsRepository = settingsRepository,
            registry = registry,
            observeActiveProvider = ObserveActiveProviderUseCase(registry, settingsRepository),
        )
}

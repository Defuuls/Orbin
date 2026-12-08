package com.orbin.presentation.search

import com.orbin.core.common.result.OrbinResult
import com.orbin.core.model.AccentTheme
import com.orbin.core.model.AndroidReaderSettings
import com.orbin.core.model.AppSettings
import com.orbin.core.model.AppThemeMode
import com.orbin.core.model.Board
import com.orbin.core.model.BoardId
import com.orbin.core.model.CatalogMode
import com.orbin.core.model.DohProvider
import com.orbin.core.model.FeedThreadLimit
import com.orbin.core.model.FormFactor
import com.orbin.core.model.PlaybackScope
import com.orbin.core.model.PlaybackSettings
import com.orbin.core.model.PostFilterRule
import com.orbin.core.model.PostId
import com.orbin.core.model.ProviderId
import com.orbin.core.model.SavedSearch
import com.orbin.core.model.SearchQuery
import com.orbin.core.model.SearchResult
import com.orbin.core.model.SharpPreviewsMode
import com.orbin.core.model.ThreadId
import com.orbin.core.model.ThreadKey
import com.orbin.core.model.ThreadLayout
import com.orbin.domain.repository.BoardPreferencesRepository
import com.orbin.domain.repository.BoardRepository
import com.orbin.domain.repository.SearchRepository
import com.orbin.domain.repository.SettingsRepository
import com.orbin.presentation.FakeSiteRegistry
import com.orbin.presentation.fourchanSite
import com.orbin.provider.api.ImageBoardProvider
import com.orbin.provider.api.ProviderRegistry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf

internal class MemorySearch(
    private val results: List<SearchResult> = emptyList(),
    private val onSearch: (SearchQuery) -> OrbinResult<List<SearchResult>> = { OrbinResult.Success(results) },
) : SearchRepository {
    private val recents = MutableStateFlow<List<String>>(emptyList())
    private val saved = MutableStateFlow<List<SavedSearch>>(emptyList())
    val queries = mutableListOf<SearchQuery>()

    fun save(text: String): Long {
        val id = saved.value.size.toLong() + 1L
        saved.value = saved.value + SavedSearch(id = id, text = text)
        return id
    }

    override suspend fun search(query: SearchQuery): OrbinResult<List<SearchResult>> {
        queries += query
        return onSearch(query)
    }

    override fun observeRecentQueries(): Flow<List<String>> = recents

    override suspend fun recordQuery(text: String) {
        recents.value = (listOf(text) + recents.value).distinct()
    }

    override suspend fun clearRecentQueries() {
        recents.value = emptyList()
    }

    override fun observeSavedSearches(): Flow<List<SavedSearch>> = saved

    override suspend fun saveSearch(search: SavedSearch): Long = 0

    override suspend fun deleteSearch(id: Long) = Unit
}

internal class MemoryBoards(
    private val boards: List<Board>,
) : BoardRepository {
    override fun observeBoards(provider: ProviderId): Flow<List<Board>> = flowOf(boards)

    override suspend fun refreshBoards(provider: ProviderId): OrbinResult<List<Board>> = OrbinResult.Success(boards)
}

internal class MemoryPreferences(
    private val subscribedFor: (ProviderId) -> Set<BoardId>,
    private val favoritesFor: (ProviderId) -> Set<BoardId> = { emptySet() },
) : BoardPreferencesRepository {
    override fun observeFavoriteBoards(provider: ProviderId): Flow<Set<BoardId>> = flowOf(favoritesFor(provider))

    override fun observeSubscribedBoards(provider: ProviderId): Flow<Set<BoardId>> = flowOf(subscribedFor(provider))

    override suspend fun setFavoriteBoard(
        provider: ProviderId,
        board: BoardId,
        favorite: Boolean,
    ) = Unit

    override suspend fun setSubscribedBoard(
        provider: ProviderId,
        board: BoardId,
        subscribed: Boolean,
    ) = Unit

    override fun observeFeedThreadLimit(
        provider: ProviderId,
        board: BoardId,
    ): Flow<FeedThreadLimit?> = flowOf(null)

    override suspend fun setFeedThreadLimit(
        provider: ProviderId,
        board: BoardId,
        limit: FeedThreadLimit?,
    ) = Unit
}

internal class MemorySettings(
    initial: AppSettings = AppSettings.Default,
) : SettingsRepository {
    private val state = MutableStateFlow(initial)
    override val settings: Flow<AppSettings> = state

    override suspend fun setStrictDohEnabled(enabled: Boolean) {
        state.value = state.value.copy(strictDohEnabled = enabled)
    }

    override suspend fun setSaveSearchHistory(enabled: Boolean) {
        state.value = state.value.copy(saveSearchHistory = enabled)
    }

    override suspend fun setAccentTheme(value: AccentTheme) = Unit

    override suspend fun setThreadLayout(value: ThreadLayout) = Unit

    override suspend fun setAutoScrollToLastSeen(value: Boolean) = Unit

    override suspend fun setCollectionNewestFirst(value: Boolean) = Unit

    override suspend fun setShowStickyThreads(value: Boolean) = Unit

    override suspend fun setHistorySessionOnly(value: Boolean) = Unit

    override suspend fun setPrivateSavedFiles(value: Boolean) = Unit

    override suspend fun setAskBeforePhotos(value: Boolean) = Unit

    override suspend fun setShowSavedMediaTab(value: Boolean) = Unit

    override suspend fun setFullscreenAutoAdvance(value: Boolean) = Unit

    override suspend fun setHiddenThreadPatterns(value: List<String>) = Unit

    override suspend fun setPostFilterRules(value: List<PostFilterRule>) = Unit

    override suspend fun setPlaybackSettings(
        scope: PlaybackScope,
        settings: PlaybackSettings?,
    ) = Unit

    override suspend fun setDeepMediaScan(enabled: Boolean) = Unit

    override suspend fun setOpenThreadComments(enabled: Boolean) = Unit

    override suspend fun setThemeMode(mode: AppThemeMode) = Unit

    override suspend fun setAmoled(enabled: Boolean) = Unit

    override suspend fun setBiometricLockEnabled(enabled: Boolean) = Unit

    override suspend fun setScreenPrivacyEnabled(enabled: Boolean) = Unit

    override suspend fun setDohProvider(provider: DohProvider) = Unit

    override suspend fun setSaveBrowsingHistory(enabled: Boolean) = Unit

    override suspend fun setOnboardingCompleted(completed: Boolean) = Unit

    override suspend fun setActiveProviderId(id: ProviderId) = Unit

    override suspend fun setFeedColumns(
        formFactor: FormFactor,
        columns: Int,
    ) = Unit

    override suspend fun setCatalogMode(mode: CatalogMode) = Unit

    override suspend fun setSharpPreviews(mode: SharpPreviewsMode) = Unit

    override suspend fun setVideoCacheMegabytes(megabytes: Int) = Unit

    override suspend fun setThreadReadingSettings(settings: com.orbin.core.model.ThreadReadingSettings) = Unit

    override suspend fun setAndroidReaderSettings(settings: AndroidReaderSettings) = Unit
}

internal fun sampleHit(provider: String = "fourchan"): SearchResult =
    SearchResult(
        key = ThreadKey(ProviderId(provider), BoardId("g"), ThreadId(42)),
        title = "Match",
        snippet = "a match",
        matchedPost = PostId(42),
    )

internal fun searchModel(
    repository: MemorySearch = MemorySearch(listOf(sampleHit())),
    settings: AppSettings = AppSettings.Default,
    boards: List<Board> = listOf(Board(BoardId("g"), "Technology")),
    subscribed: (ProviderId) -> Set<BoardId> = { setOf(BoardId("g")) },
    favorites: (ProviderId) -> Set<BoardId> = { emptySet() },
    registry: ProviderRegistry = FakeSiteRegistry(listOf(fourchanSite())),
    settingsRepository: MemorySettings = MemorySettings(settings),
): SearchViewModel =
    SearchViewModel(
        searchRepository = repository,
        boardRepository = MemoryBoards(boards),
        preferences = MemoryPreferences(subscribed, favorites),
        settingsRepository = settingsRepository,
        sites = registry,
    )

internal fun site(id: String): ImageBoardProvider =
    com.orbin.presentation.FakeSite(id = id, name = id, url = "https://$id.example")

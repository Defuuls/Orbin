package com.orbin.core.testing.repository

import com.orbin.core.common.result.OrbinResult
import com.orbin.core.model.AccentTheme
import com.orbin.core.model.AppSettings
import com.orbin.core.model.AppThemeMode
import com.orbin.core.model.Board
import com.orbin.core.model.BoardId
import com.orbin.core.model.CatalogMode
import com.orbin.core.model.CatalogRequest
import com.orbin.core.model.CatalogThread
import com.orbin.core.model.DohProvider
import com.orbin.core.model.FeedThreadLimit
import com.orbin.core.model.FormFactor
import com.orbin.core.model.PlaybackScope
import com.orbin.core.model.PlaybackSettings
import com.orbin.core.model.PostFilterRule
import com.orbin.core.model.ProviderId
import com.orbin.core.model.SavedSearch
import com.orbin.core.model.SearchQuery
import com.orbin.core.model.SearchResult
import com.orbin.core.model.SharpPreviewsMode
import com.orbin.core.model.Thread
import com.orbin.core.model.ThreadId
import com.orbin.core.model.ThreadLayout
import com.orbin.domain.repository.BoardPreferencesRepository
import com.orbin.domain.repository.BoardRepository
import com.orbin.domain.repository.SearchRepository
import com.orbin.domain.repository.SettingsRepository
import com.orbin.provider.api.ImageBoardProvider
import com.orbin.provider.api.ProviderCapabilities
import com.orbin.provider.api.ProviderException
import com.orbin.provider.api.ProviderMetadata
import com.orbin.provider.api.ProviderRegistry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/** Minimal [ImageBoardProvider] for tests; only metadata/capabilities and search are meaningful. */
class FakeImageBoardProvider(
    id: String = "fourchan",
    displayName: String = "Test Provider",
    private val searchResults: List<SearchResult> = emptyList(),
) : ImageBoardProvider {
    override val metadata = ProviderMetadata(ProviderId(id), displayName, "https://example.org")
    override val capabilities = ProviderCapabilities(supportsSearch = true)

    override suspend fun getBoards(): List<Board> = emptyList()

    override suspend fun getCatalog(request: CatalogRequest): List<CatalogThread> = emptyList()

    override suspend fun getThread(
        board: BoardId,
        thread: ThreadId,
    ): Thread = throw ProviderException.NotFound("not used in tests")

    override suspend fun search(query: SearchQuery): List<SearchResult> = searchResults
}

/**
 * [ProviderRegistry] over a changeable list of sites, a single one by default. [setSites] stands in
 * for the reader adding or removing a site, so tests can check that a screen follows the live list.
 */
class FakeProviderRegistry(
    initial: List<ImageBoardProvider>,
) : ProviderRegistry {
    constructor(provider: ImageBoardProvider = FakeImageBoardProvider()) : this(listOf(provider))

    private val state = MutableStateFlow(initial)

    override val providers: StateFlow<List<ImageBoardProvider>> = state.asStateFlow()

    fun setSites(sites: List<ImageBoardProvider>) {
        state.value = sites
    }

    override fun all(): List<ImageBoardProvider> = state.value

    override fun get(id: ProviderId): ImageBoardProvider? = state.value.firstOrNull { it.metadata.id == id }

    override fun default(): ImageBoardProvider = state.value.first()
}

/** In-memory [SearchRepository] returning preset [results] and recording queries. */
class FakeSearchRepository(
    private val results: List<SearchResult> = emptyList(),
) : SearchRepository {
    private val recents = MutableStateFlow<List<String>>(emptyList())
    private val saved = MutableStateFlow<List<SavedSearch>>(emptyList())
    private var nextSavedId = 1L

    override suspend fun search(query: SearchQuery): OrbinResult<List<SearchResult>> = OrbinResult.Success(results)

    override fun observeRecentQueries(): Flow<List<String>> = recents

    override suspend fun recordQuery(text: String) {
        recents.value = (listOf(text) + recents.value).distinct()
    }

    override suspend fun clearRecentQueries() {
        recents.value = emptyList()
    }

    override fun observeSavedSearches(): Flow<List<SavedSearch>> = saved

    override suspend fun saveSearch(search: SavedSearch): Long {
        val id = nextSavedId++
        val saved = search.copy(id = id)
        this.saved.value = this.saved.value + saved
        return id
    }

    override suspend fun replaceSavedSearches(searches: List<SavedSearch>) {
        this.saved.value = searches.map { it.copy(id = nextSavedId++) }
    }

    override suspend fun deleteSearch(id: Long) {
        saved.value = saved.value.filterNot { it.id == id }
    }
}

class FakeBoardRepository(
    private val boards: List<Board> = listOf(Board(BoardId("g"), "Technology")),
) : BoardRepository {
    override fun observeBoards(provider: ProviderId): Flow<List<Board>> = flowOf(boards)

    override suspend fun refreshBoards(provider: ProviderId): OrbinResult<List<Board>> = OrbinResult.Success(boards)
}

class FakeBoardPreferencesRepository(
    subscribed: Set<BoardId> = setOf(BoardId("g")),
    favorites: Set<BoardId> = emptySet(),
) : BoardPreferencesRepository {
    private val subscribedState = MutableStateFlow(subscribed)
    private val favoritesState = MutableStateFlow(favorites)
    private val threadLimits = MutableStateFlow<Map<BoardId, FeedThreadLimit?>>(emptyMap())

    override fun observeFavoriteBoards(provider: ProviderId): Flow<Set<BoardId>> = favoritesState

    override fun observeSubscribedBoards(provider: ProviderId): Flow<Set<BoardId>> = subscribedState

    override suspend fun setFavoriteBoard(
        provider: ProviderId,
        board: BoardId,
        favorite: Boolean,
    ) {
        favoritesState.update { if (favorite) it + board else it - board }
    }

    override suspend fun setSubscribedBoard(
        provider: ProviderId,
        board: BoardId,
        subscribed: Boolean,
    ) {
        subscribedState.update { if (subscribed) it + board else it - board }
    }

    override suspend fun replaceFavoriteBoards(
        provider: ProviderId,
        boards: Set<BoardId>,
    ) {
        favoritesState.value = boards
    }

    override suspend fun replaceSubscribedBoards(
        provider: ProviderId,
        boards: Set<BoardId>,
    ) {
        subscribedState.value = boards
    }

    override fun observeFeedThreadLimit(
        provider: ProviderId,
        board: BoardId,
    ): Flow<FeedThreadLimit?> = threadLimits.map { it[board] }

    override suspend fun setFeedThreadLimit(
        provider: ProviderId,
        board: BoardId,
        limit: FeedThreadLimit?,
    ) {
        threadLimits.update { it + (board to limit) }
    }
}

@Suppress("TooManyFunctions")
class FakeSettingsRepository(
    initial: AppSettings = AppSettings.Default,
) : SettingsRepository {
    private val state = MutableStateFlow(initial)

    override val settings: Flow<AppSettings> = state

    override suspend fun setAccentTheme(value: AccentTheme) = state.update { it.copy(accentTheme = value) }

    override suspend fun setThreadLayout(value: ThreadLayout) = state.update { it.copy(threadLayout = value) }

    override suspend fun setAutoScrollToLastSeen(value: Boolean) =
        state.update { it.copy(autoScrollToLastSeen = value) }

    override suspend fun setCollectionNewestFirst(value: Boolean) =
        state.update { it.copy(collectionNewestFirst = value) }

    override suspend fun setShowStickyThreads(value: Boolean) = state.update { it.copy(showStickyThreads = value) }

    override suspend fun setHistorySessionOnly(value: Boolean) = state.update { it.copy(historySessionOnly = value) }

    override suspend fun setPrivateSavedFiles(value: Boolean) = state.update { it.copy(privateSavedFiles = value) }

    override suspend fun setAskBeforePhotos(value: Boolean) = state.update { it.copy(askBeforePhotos = value) }

    override suspend fun setShowSavedMediaTab(value: Boolean) = state.update { it.copy(showSavedMediaTab = value) }

    override suspend fun setFullscreenAutoAdvance(value: Boolean) =
        state.update { it.copy(fullscreenAutoAdvance = value) }

    override suspend fun setHiddenThreadPatterns(value: List<String>) =
        state.update {
            it.copy(hiddenThreadPatterns = value)
        }

    override suspend fun setPostFilterRules(value: List<PostFilterRule>) =
        state.update { it.copy(postFilterRules = value) }

    override suspend fun setPlaybackSettings(
        scope: PlaybackScope,
        settings: PlaybackSettings?,
    ) {
        update { copy(playbackPreferences = playbackPreferences.withSettings(scope, settings)) }
    }

    override suspend fun setDeepMediaScan(enabled: Boolean) {
        update { copy(deepMediaScan = enabled) }
    }

    override suspend fun setOpenThreadComments(enabled: Boolean) {
        update { copy(openThreadComments = enabled) }
    }

    override suspend fun setThemeMode(mode: AppThemeMode) {
        update { copy(themeMode = mode) }
    }

    override suspend fun setAmoled(enabled: Boolean) {
        update { copy(amoled = enabled) }
    }

    override suspend fun setBiometricLockEnabled(enabled: Boolean) {
        update { copy(biometricLockEnabled = enabled) }
    }

    override suspend fun setScreenPrivacyEnabled(enabled: Boolean) {
        update { copy(screenPrivacyEnabled = enabled) }
    }

    override suspend fun setDimScreen(enabled: Boolean) {
        update { copy(dimScreen = enabled) }
    }

    override suspend fun setThreadReadingSettings(settings: com.orbin.core.model.ThreadReadingSettings) {
        update { copy(threadReading = settings) }
    }

    override suspend fun setTintedMediaBackground(enabled: Boolean) {
        update { copy(tintedMediaBackground = enabled) }
    }

    override suspend fun setMediaPreload(preload: com.orbin.core.model.MediaPreload) {
        update { copy(mediaPreload = preload) }
    }

    override suspend fun setNightSchedule(schedule: com.orbin.core.model.NightSchedule) {
        update { copy(nightSchedule = schedule) }
    }

    override suspend fun setCustomColor(argb: Long?) {
        update { copy(customColorArgb = argb) }
    }

    override suspend fun setReaderFonts(fonts: com.orbin.core.model.ReaderFonts) {
        update { copy(readerFonts = fonts) }
    }

    override suspend fun setSavedThemes(themes: List<String>) {
        update { copy(savedThemes = themes) }
    }

    override suspend fun setBackOpensDrawer(enabled: Boolean) {
        update { copy(backOpensDrawer = enabled) }
    }

    override suspend fun setMarkReadOnScroll(enabled: Boolean) {
        update { copy(markReadOnScroll = enabled) }
    }

    override suspend fun setPeekMediaOnLongPress(enabled: Boolean) {
        update { copy(peekMediaOnLongPress = enabled) }
    }

    override suspend fun setCardAutoplay(mode: com.orbin.core.model.CardAutoplayMode) {
        update { copy(cardAutoplay = mode) }
    }

    override suspend fun setHideBarsOnScroll(enabled: Boolean) {
        update { copy(hideBarsOnScroll = enabled) }
    }

    override suspend fun setSwipeSettings(settings: com.orbin.core.model.SwipeSettings) {
        update { copy(swipeSettings = settings) }
    }

    override suspend fun setAndroidReaderSettings(settings: com.orbin.core.model.AndroidReaderSettings) {
        update { copy(androidReader = settings) }
    }

    override suspend fun setNativeLaunchBoard(value: String) {
        update { copy(nativeLaunchBoard = value) }
    }

    override suspend fun setSwipeAnywhereToGoBack(enabled: Boolean) {
        update { copy(swipeAnywhereToGoBack = enabled) }
    }

    override suspend fun setIosDisplayPreferences(
        compactPosts: Boolean,
        largeCards: Boolean,
        commentTheme: String,
        textSize: String,
    ) {
        update {
            copy(
                iosCompactPosts = compactPosts,
                iosLargeCards = largeCards,
                iosCommentTheme = commentTheme,
                iosTextSize = textSize,
            )
        }
    }

    override suspend fun setDohProvider(provider: DohProvider) {
        update { copy(dohProvider = provider) }
    }

    override suspend fun setStrictDohEnabled(enabled: Boolean) {
        update { copy(strictDohEnabled = enabled) }
    }

    override suspend fun setSaveSearchHistory(enabled: Boolean) {
        update { copy(saveSearchHistory = enabled) }
    }

    override suspend fun setSaveBrowsingHistory(enabled: Boolean) {
        update { copy(saveBrowsingHistory = enabled) }
    }

    override suspend fun setOnboardingCompleted(completed: Boolean) {
        update { copy(onboardingCompleted = completed) }
    }

    override suspend fun setFirstRunChoicesSeen(seen: Boolean) {
        update { copy(firstRunChoicesSeen = seen) }
    }

    override suspend fun setActiveProviderId(id: ProviderId) {
        update { copy(activeProviderId = id.value) }
    }

    override suspend fun setFeedColumns(
        formFactor: FormFactor,
        columns: Int,
    ) {
        update {
            when (formFactor) {
                FormFactor.PHONE -> this
                FormFactor.FOLDABLE -> copy(unfoldedFeedColumns = columns)
                FormFactor.TABLET -> copy(tabletFeedColumns = columns)
            }
        }
    }

    override suspend fun setCatalogMode(mode: CatalogMode) {
        update { copy(catalogMode = mode) }
    }

    override suspend fun setSharpPreviews(mode: SharpPreviewsMode) {
        update { copy(sharpPreviews = mode) }
    }

    override suspend fun setVideoCacheMegabytes(megabytes: Int) {
        update { copy(videoCacheMegabytes = megabytes) }
    }

    /** The settings as they stand now, for asserting that a screen wrote through. */
    val current: AppSettings get() = state.value

    private fun update(block: AppSettings.() -> AppSettings) {
        state.update { it.block() }
    }
}

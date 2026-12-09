package com.orbin.presentation.search

import androidx.lifecycle.viewModelScope
import com.orbin.core.common.concurrent.FanOut
import com.orbin.core.common.result.DataError
import com.orbin.core.common.result.OrbinResult
import com.orbin.core.model.AppSettings
import com.orbin.core.model.ProviderId
import com.orbin.core.model.SearchQuery
import com.orbin.core.model.SearchScope
import com.orbin.core.model.allowsSystemNetworkFeatures
import com.orbin.core.model.isPermanentlyFiltered
import com.orbin.domain.repository.BoardPreferencesRepository
import com.orbin.domain.repository.BoardRepository
import com.orbin.domain.repository.SearchRepository
import com.orbin.domain.repository.SettingsRepository
import com.orbin.domain.search.searchEachBoard
import com.orbin.presentation.ScreenViewModel
import com.orbin.presentation.copy.MessageKey
import com.orbin.presentation.state.PartialFailure
import com.orbin.presentation.state.ScreenState
import com.orbin.presentation.state.UiError
import com.orbin.presentation.state.toUiError
import com.orbin.provider.api.FourchanSearchSession
import com.orbin.provider.api.ProviderMetadata
import com.orbin.provider.api.ProviderRegistry
import com.orbin.provider.api.combinePerSite
import com.orbin.provider.api.fourchanWebSearchProvider
import com.orbin.provider.api.isVisibleInOrbin
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * One query across the boards the reader follows, plus the 4chan website search when a built-in
 * 4chan site is configured. The host attaches the web browser; this model only decides whether
 * that browser may exist.
 */
class SearchViewModel(
    private val searchRepository: SearchRepository,
    private val boardRepository: BoardRepository,
    private val preferences: BoardPreferencesRepository,
    private val settingsRepository: SettingsRepository,
    sites: ProviderRegistry,
) : ScreenViewModel<SearchContent, SearchIntent>(sites) {
    private val content = MutableStateFlow(SearchContent())
    private val refreshing = MutableStateFlow(false)
    private val partials = MutableStateFlow<List<PartialFailure>>(emptyList())
    private val openedEvents = MutableSharedFlow<SearchHit>(extraBufferCapacity = 1)
    private val webSearchAllowedState = MutableStateFlow(false)
    private var latestSettings = AppSettings.Default
    private var searchJob: Job? = null
    private var webWatch: Job? = null
    private var browser: SearchWebBrowser? = null

    /** Hits the host opens. Collecting this is the only navigation out of search. */
    val opened: SharedFlow<SearchHit> = openedEvents.asSharedFlow()

    /** False until settings load, and false while strict encrypted DNS is on. */
    val webSearchAllowed: StateFlow<Boolean> = webSearchAllowedState

    /** The website-search session, when this install has a 4chan site. The host does not build it. */
    var webSession: FourchanSearchSession? = null
        private set

    /** Followed boards, in site order, with the same safety filters as Home. */
    internal val followedTargets: StateFlow<List<SearchTarget>> =
        sites
            .combinePerSite { provider ->
                combine(
                    boardRepository.observeBoards(provider.metadata.id),
                    preferences.observeSubscribedBoards(provider.metadata.id),
                ) { boards, subscribed ->
                    boards
                        .filter { it.id in subscribed && !it.isPermanentlyFiltered() }
                        .sortedBy { it.id.value }
                        .map { SearchTarget(provider.metadata.id, provider.metadata.displayName, it) }
                }
            }.map { groups -> groups.flatten() }
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    override val state: StateFlow<ScreenState<SearchContent>> =
        combine(content, refreshing, partials) { data, busy, failures ->
            ScreenState.Content(data.prepared(), refreshing = busy, partialFailures = failures)
        }.stateIn(viewModelScope, SharingStarted.Eagerly, ScreenState.Loading)

    init {
        fourchanWebSearchProvider(sites.all().map { it.metadata })?.let(::startWebSession)
        viewModelScope.launch { collectSettings() }
        viewModelScope.launch { collectRecents() }
        viewModelScope.launch { collectSaved() }
        refreshNewSites()
    }

    override fun onIntent(intent: SearchIntent) {
        when (intent) {
            is SearchIntent.QueryChanged -> edit { copy(query = intent.text) }
            SearchIntent.Submit, SearchIntent.Retry -> submit()
            SearchIntent.ClearQuery -> clearQuery()
            is SearchIntent.ScopeSelected -> selectScope(intent.scope)
            is SearchIntent.ChipSelected -> edit { copy(selectedSource = intent.sourceId) }
            is SearchIntent.HitOpened -> open(intent.id)
            is SearchIntent.RecentSelected -> {
                edit { copy(query = intent.text, tab = SearchTab.RESULTS) }
                submit()
            }
            is SearchIntent.TabSelected -> edit { copy(tab = intent.tab) }
            is SearchIntent.SavedSelected -> openSaved(intent.id)
        }
    }

    /**
     * Returns the browser the host already attached, or [create] when web search is allowed.
     * Strict encrypted DNS never calls [create].
     */
    fun attachWebBrowser(create: () -> SearchWebBrowser): SearchWebBrowser? {
        if (webSession == null || !webSearchAllowed.value) return null
        return browser ?: create().also { browser = it }
    }

    override fun onCleared() {
        searchJob?.cancel()
        webWatch?.cancel()
        closeWebBrowser()
    }

    private fun submit() {
        val text = content.value.query.trim()
        if (text.isEmpty()) return
        if (content.value.scope == SearchScopeChoice.WEB) {
            submitWeb(text)
        } else {
            startFollowedSearch(text)
        }
    }

    private fun startFollowedSearch(text: String) {
        searchJob?.cancel()
        webWatch?.cancel()
        searchJob =
            viewModelScope.launch {
                refreshing.value = true
                val boards = followedTargets.value
                if (boards.isEmpty()) {
                    publishEmptyFollow(SearchResultsPhase.NO_BOARDS, null)
                    return@launch
                }
                val found = searchBoards(text, boards)
                if (!isActive) return@launch
                if (!found.allFailed && latestSettings.saveSearchHistory) {
                    searchRepository.recordQuery(text)
                }
                publishFollowed(found)
            }
    }

    private fun publishEmptyFollow(
        phase: SearchResultsPhase,
        failure: UiError?,
    ) {
        partials.value = emptyList()
        edit { copy(matches = emptyList(), phase = phase, failure = failure, selectedSource = null) }
        refreshing.value = false
    }

    private fun publishFollowed(found: Found) {
        if (found.allFailed) {
            publishEmptyFollow(SearchResultsPhase.FAILED, found.failure)
            return
        }
        partials.value = found.failures
        edit {
            copy(
                matches = found.hits,
                phase = if (found.hits.isEmpty()) SearchResultsPhase.NO_MATCHES else SearchResultsPhase.HITS,
                failure = null,
                selectedSource = selectedSource.takeIf { id -> found.hits.any { it.providerId == id } },
            )
        }
        refreshing.value = false
    }

    private suspend fun searchBoards(
        text: String,
        boards: List<SearchTarget>,
    ): Found {
        val failures = mutableListOf<PartialFailure>()
        val gate = Mutex()
        val outcome =
            searchEachBoard(boards) { target ->
                val query = SearchQuery(target.provider, text, SearchScope.BOARD_CATALOG, target.board.id)
                when (val result = searchRepository.search(query)) {
                    is OrbinResult.Success ->
                        result.data
                            .filterNot { it.isPermanentlyFiltered() }
                            .map { it.toHit(target.providerName) }
                    is OrbinResult.Failure -> {
                        gate.withLock {
                            failures += PartialFailure(target.provider, target.providerName, result.error.toUiError())
                        }
                        throw SearchBoardFailed(result.error)
                    }
                }
            }
        return Found(
            hits = outcome.results,
            failures = failures.toList(),
            failure = (outcome.firstError as? SearchBoardFailed)?.error?.toUiError(),
            allFailed = outcome.allFailed,
        )
    }

    private fun submitWeb(text: String) {
        val session = webSession
        if (session == null || !webSearchAllowed.value) {
            edit { copy(scope = SearchScopeChoice.WEB, phase = SearchResultsPhase.WEB_BLOCKED, failure = null) }
            return
        }
        searchJob?.cancel()
        session.submit(text)
        watchWeb(session)
    }

    private fun watchWeb(session: FourchanSearchSession) {
        webWatch?.cancel()
        webWatch =
            viewModelScope.launch {
                session.state.collect { page ->
                    if (content.value.scope != SearchScopeChoice.WEB) return@collect
                    val hits = page.hits.map { it.toHit(session.provider.displayName) }
                    val failed = page.error != null && hits.isEmpty() && !page.loading
                    edit {
                        copy(
                            scope = SearchScopeChoice.WEB,
                            matches = hits,
                            phase = webPhase(failed, hits.isNotEmpty(), page.loading, phase),
                            failure = if (failed) unknownFailure() else null,
                        )
                    }
                    refreshing.value = page.loading
                }
            }
    }

    private fun selectScope(scope: SearchScopeChoice) {
        val blocked = scope == SearchScopeChoice.WEB && (webSession == null || !webSearchAllowed.value)
        edit {
            copy(
                scope = scope,
                phase =
                    when {
                        blocked -> SearchResultsPhase.WEB_BLOCKED
                        scope == SearchScopeChoice.FOLLOWED && phase == SearchResultsPhase.WEB_BLOCKED ->
                            SearchResultsPhase.IDLE
                        else -> phase
                    },
            )
        }
    }

    private fun clearQuery() {
        searchJob?.cancel()
        webWatch?.cancel()
        refreshing.value = false
        partials.value = emptyList()
        edit {
            copy(
                query = "",
                matches = emptyList(),
                phase = SearchResultsPhase.IDLE,
                failure = null,
                selectedSource = null,
            )
        }
    }

    private fun open(id: String) {
        val hit = content.value.matches.firstOrNull { it.id == id } ?: content.value.rows.firstOrNull { it.id == id }
        if (hit != null) openedEvents.tryEmit(hit)
    }

    private suspend fun collectSettings() {
        settingsRepository.settings.collect { current ->
            latestSettings = current
            val allowed = current.allowsSystemNetworkFeatures
            webSearchAllowedState.value = allowed
            edit { copy(webBlocked = !allowed, webOffered = webSession != null) }
            webSession?.refilter()
            if (!allowed) closeWebBrowser()
        }
    }

    private suspend fun collectRecents() {
        searchRepository.observeRecentQueries().collect { queries -> edit { copy(recentQueries = queries) } }
    }

    private suspend fun collectSaved() {
        searchRepository.observeSavedSearches().collect { queries ->
            edit { copy(saved = queries.map { SavedQuery(it.id, it.text) }) }
        }
    }

    private fun openSaved(id: Long) {
        val text =
            content.value.saved
                .firstOrNull { it.id == id }
                ?.text ?: return
        edit { copy(query = text, tab = SearchTab.RESULTS) }
        submit()
    }

    private fun refreshNewSites() {
        val refreshed = mutableSetOf<ProviderId>()
        sites.providers
            .onEach { listed ->
                val added = listed.filter { refreshed.add(it.metadata.id) }
                if (added.isNotEmpty()) {
                    viewModelScope.launch { FanOut.run(added) { boardRepository.refreshBoards(it.metadata.id) } }
                }
            }.launchIn(viewModelScope)
    }

    private fun startWebSession(provider: ProviderMetadata) {
        val boards =
            boardRepository
                .observeBoards(provider.id)
                .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
        webSession =
            FourchanSearchSession(provider) { hit ->
                hit.isVisibleInOrbin(latestSettings, boards.value)
            }
        edit { copy(webOffered = true) }
    }

    private fun closeWebBrowser() {
        browser?.close()
        browser = null
    }

    private fun edit(block: SearchContent.() -> SearchContent) {
        content.value = content.value.block()
    }
}

private data class Found(
    val hits: List<SearchHit>,
    val failures: List<PartialFailure>,
    val failure: UiError?,
    val allFailed: Boolean,
)

private class SearchBoardFailed(
    val error: DataError,
) : Exception(error.message, error.cause)

private fun webPhase(
    failed: Boolean,
    hasHits: Boolean,
    loading: Boolean,
    current: SearchResultsPhase,
): SearchResultsPhase =
    when {
        failed -> SearchResultsPhase.FAILED
        hasHits -> SearchResultsPhase.HITS
        loading -> current
        else -> SearchResultsPhase.NO_MATCHES
    }

private fun unknownFailure(): UiError = UiError(MessageKey.ERROR_UNKNOWN_TITLE, MessageKey.ERROR_UNKNOWN_DETAIL)

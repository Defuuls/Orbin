package com.orbin.feature.search

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.orbin.core.common.concurrent.FanOut
import com.orbin.core.common.result.DataError
import com.orbin.core.common.result.fold
import com.orbin.core.model.AppSettings
import com.orbin.core.model.Board
import com.orbin.core.model.ProviderId
import com.orbin.core.model.SearchQuery
import com.orbin.core.model.SearchScope
import com.orbin.core.model.allowsSystemNetworkFeatures
import com.orbin.core.model.isPermanentlyFiltered
import com.orbin.data.search.RetainedSearchBrowser
import com.orbin.domain.repository.BoardPreferencesRepository
import com.orbin.domain.repository.BoardRepository
import com.orbin.domain.repository.SearchRepository
import com.orbin.domain.repository.SettingsRepository
import com.orbin.domain.search.searchEachBoard
import com.orbin.domain.usecase.ObserveActiveProviderUseCase
import com.orbin.provider.api.FourchanSearchSession
import com.orbin.provider.api.ProviderRegistry
import com.orbin.provider.api.combinePerSite
import com.orbin.provider.api.isVisibleInOrbin
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Drives one query across explicitly subscribed boards on every registered source.
 *
 * There is nothing to configure. NSFW boards are skipped when Settings hides them, the same as the
 * feed does, and nothing about a search is stored.
 */
@HiltViewModel
class SearchViewModel
    @Inject
    constructor(
        private val searchRepository: SearchRepository,
        private val boardRepository: BoardRepository,
        boardPreferencesRepository: BoardPreferencesRepository,
        private val settingsRepository: SettingsRepository,
        private val registry: ProviderRegistry,
        @Suppress("UNUSED_PARAMETER") observeActiveProvider: ObserveActiveProviderUseCase,
    ) : ViewModel() {
        // Web search is only offered for a built-in site, which is never added or removed, so the
        // list at start is enough here.
        internal val webSearchProvider =
            com.orbin.provider.api
                .fourchanWebSearchProvider(registry.all().map { it.metadata })
        internal val webSearchSettings =
            settingsRepository.settings
                .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings.Default)
        internal val webSearchBoards =
            webSearchProvider?.let { provider ->
                boardRepository
                    .observeBoards(provider.id)
                    .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
            }

        internal val webSearchSession =
            webSearchProvider?.let { provider ->
                FourchanSearchSession(provider) { hit ->
                    hit.isVisibleInOrbin(webSearchSettings.value, webSearchBoards?.value.orEmpty())
                }.also { session ->
                    viewModelScope.launch {
                        combine(
                            webSearchSettings,
                            checkNotNull(webSearchBoards),
                        ) { _, _ -> Unit }.collect { session.refilter() }
                    }
                }
            }
        private var retainedSearchBrowser: RetainedSearchBrowser? = null

        /**
         * False under strict encrypted DNS: the web search runs in a system web view, whose
         * lookups use the device's resolver. The screen explains instead of searching.
         */
        internal val webSearchAllowed: StateFlow<Boolean> =
            settingsRepository.settings
                .map { it.allowsSystemNetworkFeatures }
                // Blocked until the saved setting has been read: the default must not open a web
                // view for a reader whose strict mode simply has not loaded yet.
                .stateIn(viewModelScope, SharingStarted.Eagerly, false)

        init {
            // Turning strict mode on mid-search must stop a browser that is already loading.
            viewModelScope.launch {
                webSearchAllowed.filter { !it }.collect { closeWebSearchBrowser() }
            }
        }

        internal fun webSearchBrowser(
            context: Context,
            create: (Context, FourchanSearchSession) -> RetainedSearchBrowser = { appContext, session ->
                RetainedSearchBrowser(appContext, session, viewModelScope)
            },
        ): RetainedSearchBrowser? {
            val session = webSearchSession ?: return null
            if (!webSearchAllowed.value) return null
            return retainedSearchBrowser ?: create(context.applicationContext, session)
                .also { retainedSearchBrowser = it }
        }

        private fun closeWebSearchBrowser() {
            retainedSearchBrowser?.close()
            retainedSearchBrowser = null
        }

        override fun onCleared() {
            closeWebSearchBrowser()
            super.onCleared()
        }

        // A board code alone is ambiguous: both sites can have /g/. Keep the provider attached
        // until the request is issued, independent of the source selected in the Boards tab.
        private val searchBoards: StateFlow<List<SearchBoard>> =
            registry
                .combinePerSite { provider ->
                    combine(
                        boardRepository.observeBoards(provider.metadata.id),
                        boardPreferencesRepository.observeSubscribedBoards(provider.metadata.id),
                        settingsRepository.settings,
                    ) { boards, subscribed, settings ->
                        boards
                            .filter { it.id in subscribed }
                            .filterNot { it.isPermanentlyFiltered() }
                            .sortedBy { it.id.value }
                            .map { SearchBoard(provider.metadata.id, it) }
                    }
                }.map { perSite -> perSite.flatten() }
                .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

        /** Explicit subscriptions across sites, with the same safety filters as Home. */
        val searchableBoards: StateFlow<ImmutableList<Board>> =
            searchBoards
                .map { entries -> entries.map { it.board }.toImmutableList() }
                .stateIn(viewModelScope, SharingStarted.Eagerly, persistentListOf())

        private val _state = MutableStateFlow<SearchUiState>(SearchUiState.Idle)
        val state: StateFlow<SearchUiState> = _state.asStateFlow()

        init {
            // Each site's board list loads once: those present now, then any the reader adds.
            val refreshed = mutableSetOf<ProviderId>()
            registry.providers
                .onEach { sites ->
                    val added = sites.filter { refreshed.add(it.metadata.id) }
                    if (added.isNotEmpty()) {
                        viewModelScope.launch {
                            FanOut.run(added) { provider -> boardRepository.refreshBoards(provider.metadata.id) }
                        }
                    }
                }.launchIn(viewModelScope)
        }

        private var searchJob: Job? = null

        fun search(text: String) {
            val trimmed = text.trim()
            if (trimmed.isEmpty()) return
            searchJob?.cancel()
            searchJob =
                viewModelScope.launch {
                    _state.value = SearchUiState.Loading
                    val boards = searchBoards.value
                    if (boards.isEmpty()) {
                        _state.value = SearchUiState.Error("Follow a few boards to search them")
                        return@launch
                    }
                    // Boards are searched a few at a time; one that fails leaves the others' results.
                    val outcome =
                        searchEachBoard(boards) { board ->
                            searchRepository
                                .search(SearchQuery(board.provider, trimmed, SearchScope.BOARD_CATALOG, board.board.id))
                                .fold(onSuccess = { it }, onFailure = { throw BoardSearchFailed(it) })
                        }
                    if (outcome.allFailed) {
                        _state.value = SearchUiState.Error(outcome.firstError?.message ?: "Search failed")
                        return@launch
                    }
                    if (settingsRepository.settings.first().saveSearchHistory) {
                        searchRepository.recordQuery(trimmed)
                    }
                    val results = outcome.results
                    _state.value = SearchUiState.Results(results.toImmutableList())
                }
        }
    }

/** A source-qualified search target; source identity must survive identical board codes. */
private data class SearchBoard(
    val provider: ProviderId,
    val board: Board,
)

/** A board's search failure, carried through [searchEachBoard] with its readable message. */
private class BoardSearchFailed(
    error: DataError,
) : Exception(error.message, error.cause)

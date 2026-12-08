package com.orbin.presentation.boards

import androidx.lifecycle.viewModelScope
import com.orbin.core.common.result.OrbinResult
import com.orbin.core.model.ProviderId
import com.orbin.core.model.matchesFilterTokens
import com.orbin.domain.repository.BoardPreferencesRepository
import com.orbin.domain.repository.BoardRepository
import com.orbin.presentation.ScreenViewModel
import com.orbin.presentation.copy.MessageKey
import com.orbin.presentation.state.ScreenState
import com.orbin.presentation.state.toUiError
import com.orbin.provider.api.ImageBoardProvider
import com.orbin.provider.api.ProviderRegistry
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Board directory. Sites come from [ProviderRegistry.providers] and load through [SiteFanOut].
 * Favourites and follows are independent. An adult board stays listed.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class BoardsViewModel(
    sites: ProviderRegistry,
    private val boards: BoardRepository,
    private val preferences: BoardPreferencesRepository,
) : ScreenViewModel<BoardsData, BoardsIntent>(sites) {
    private val query = MutableStateFlow("")
    private val request = MutableStateFlow<BoardsRequest?>(null)
    private val loaded = followSites(MessageKey.EMPTY_NO_SITES, ::loadSite)
    private val membership = membershipFlow()

    override val state: StateFlow<ScreenState<BoardsData>> =
        combine(loaded.state, membership, query, request, ::assembleBoards)
            .stateIn(viewModelScope, SharingStarted.Eagerly, ScreenState.Loading)

    override fun onIntent(intent: BoardsIntent) {
        when (intent) {
            BoardsIntent.Refresh, BoardsIntent.Retry -> loaded.refresh()
            is BoardsIntent.SetQuery -> query.value = intent.query
            is BoardsIntent.ToggleFavorite -> setFavorite(intent)
            is BoardsIntent.ToggleFollow -> setFollowed(intent)
            is BoardsIntent.Open ->
                request.value = BoardsRequest.Open(intent.providerId, intent.boardId, intent.title)
            is BoardsIntent.OpenInBrowser -> openInBrowser(intent)
            BoardsIntent.ConsumeRequest -> request.value = null
        }
    }

    private fun setFavorite(intent: BoardsIntent.ToggleFavorite) {
        viewModelScope.launch {
            val on = membership.value[intent.providerId]?.favorite?.contains(intent.boardId) == true
            preferences.setFavoriteBoard(intent.providerId, intent.boardId, !on)
        }
    }

    private fun setFollowed(intent: BoardsIntent.ToggleFollow) {
        viewModelScope.launch {
            val on = membership.value[intent.providerId]?.followed?.contains(intent.boardId) == true
            preferences.setSubscribedBoard(intent.providerId, intent.boardId, !on)
        }
    }

    private fun openInBrowser(intent: BoardsIntent.OpenInBrowser) {
        val site = sites.get(intent.providerId)
        request.value =
            BoardsRequest.Browse(
                boardWebUrl(site?.metadata?.id?.value, site?.metadata?.baseUrl, intent.boardId.value),
            )
    }

    private suspend fun loadSite(site: ImageBoardProvider): SiteBoardLoad {
        val id = site.metadata.id
        val result = boards.refreshBoards(id)
        val fresh = (result as? OrbinResult.Success)?.data
        val shown = fresh ?: boards.observeBoards(id).first()
        val visible = shown.filterNot { it.matchesFilterTokens(emptySet()) }
        val failure = (result as? OrbinResult.Failure)?.error?.toUiError()
        return SiteBoardLoad(id, site.metadata.displayName, site.metadata.baseUrl, visible, failure)
    }

    private fun membershipFlow(): StateFlow<Map<ProviderId, Membership>> =
        sites.providers
            .flatMapLatest { listed -> membershipOf(listed) }
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    private fun membershipOf(listed: List<ImageBoardProvider>): Flow<Map<ProviderId, Membership>> {
        if (listed.isEmpty()) return flowOf(emptyMap())
        val flows =
            listed.map { site ->
                combine(
                    preferences.observeFavoriteBoards(site.metadata.id),
                    preferences.observeSubscribedBoards(site.metadata.id),
                ) { favorite, followed ->
                    site.metadata.id to Membership(favorite, followed)
                }
            }
        return combine(flows) { pairs -> pairs.toMap() }
    }
}

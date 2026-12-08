package com.orbin.app.redesign

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.orbin.core.model.BoardId
import com.orbin.core.model.ProviderId
import com.orbin.graph.SharedGraph
import com.orbin.presentation.boards.BoardsIntent
import com.orbin.presentation.boards.BoardsRequest
import com.orbin.presentation.boards.BoardsViewModel
import com.orbin.presentation.boards.boardWebUrl
import com.orbin.presentation.catalog.CatalogIntent
import com.orbin.presentation.catalog.CatalogNavigation
import com.orbin.presentation.catalog.CatalogTarget
import com.orbin.presentation.catalog.CatalogViewModel
import com.orbin.presentation.catalog.RegistryCatalogLoader
import com.orbin.presentation.catalog.RepositoryCatalogPreferences
import com.orbin.presentation.state.ScreenState
import com.orbin.ui.boards.BoardsContent
import com.orbin.ui.catalog.CatalogContent
import com.orbin.ui.theme.OrbinTheme

@Composable
fun BoardListRoute(
    graph: SharedGraph,
    onOpenBoard: (String, String, String) -> Unit,
    onBrowse: (String) -> Unit,
) {
    val model =
        viewModel {
            BoardsViewModel(graph.providerRegistry, graph.boards, graph.boardPreferencesRepository)
        }
    val state by model.state.collectAsStateWithLifecycle()
    val request = (state as? ScreenState.Content)?.data?.request
    LaunchedEffect(request) {
        when (request) {
            is BoardsRequest.Open -> onOpenBoard(request.providerId.value, request.boardId.value, request.title)
            is BoardsRequest.Browse -> request.url?.let(onBrowse)
            null -> Unit
        }
        if (request != null) model.onIntent(BoardsIntent.ConsumeRequest)
    }
    OrbinTheme { BoardsContent(state, model::onIntent) }
}

@Composable
fun CatalogRoute(
    graph: SharedGraph,
    providerId: String,
    boardId: String,
    title: String,
    onOpenThread: (String, String, Long, String) -> Unit,
    onBrowse: (String) -> Unit,
    onBack: () -> Unit,
    savedState: SavedStateHandle = SavedStateHandle(),
) {
    val provider = ProviderId(providerId)
    val board = BoardId(boardId)
    val model =
        viewModel(key = "$providerId/$boardId") {
            val site = graph.providerRegistry.get(provider)
            CatalogViewModel(
                target = CatalogTarget(provider, board, title, site?.metadata?.displayName.orEmpty()),
                savedState = savedState,
                loader = RegistryCatalogLoader(graph.providerRegistry),
                preferences = RepositoryCatalogPreferences(graph.settings),
                bookmarks = graph.bookmarks,
                history = graph.history,
                membership = graph.boardPreferencesRepository,
                boardUrl = { boardWebUrl(site?.metadata?.id?.value, site?.metadata?.baseUrl, boardId) },
            )
        }
    val state by model.state.collectAsStateWithLifecycle()
    val request = (state as? ScreenState.Content)?.data?.request
    LaunchedEffect(request) {
        when (request) {
            is CatalogNavigation.OpenThread -> onOpenThread(providerId, boardId, request.threadId, request.title)
            is CatalogNavigation.Browse -> request.url?.let(onBrowse)
            CatalogNavigation.Back -> onBack()
            null -> Unit
        }
        if (request != null) model.onIntent(CatalogIntent.ConsumeRequest)
    }
    OrbinTheme { CatalogContent("/$boardId/", state, model::onIntent) }
}

package com.orbin.app.redesign

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.SingletonImageLoader
import com.orbin.app.navigation.CatalogOpenedThread
import com.orbin.core.model.BoardId
import com.orbin.core.model.MediaAttachment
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
import com.orbin.ui.media.CoilMediaRenderer
import com.orbin.ui.media.LocalCoilImageLoader
import com.orbin.ui.media.LocalMediaRenderer
import com.orbin.ui.state.HandleRequests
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
    HandleRequests(request, consume = { model.onIntent(BoardsIntent.ConsumeRequest) }) { current ->
        when (current) {
            is BoardsRequest.Open -> onOpenBoard(current.providerId.value, current.boardId.value, current.title)
            is BoardsRequest.Browse -> current.url?.let(onBrowse)
        }
    }
    OrbinTheme { BoardsContent(state, model::onIntent) }
}

private fun CatalogNavigation.OpenShownFile.toAttachment(): MediaAttachment =
    MediaAttachment(
        id = attachmentId,
        originalFileName = fileName,
        extension = extension,
        type = type,
        sourceUrl = sourceUrl,
        thumbnailUrl = thumbnailUrl,
        width = width,
        height = height,
        isSpoiler = spoiler,
        durationMs = durationMs,
    )

@Composable
fun CatalogRoute(
    graph: SharedGraph,
    providerId: String,
    boardId: String,
    title: String,
    onOpenThread: (String, String, Long, String) -> Unit,
    onBrowse: (String) -> Unit,
    onBack: () -> Unit,
    onOpenMedia: (Long, Int) -> Unit,
    onOpenShownFile: (Long, MediaAttachment) -> Unit,
    onOpenMediaFiltered: ((Long, Int, String) -> Unit)? = null,
    savedState: SavedStateHandle = SavedStateHandle(),
) {
    val provider = ProviderId(providerId)
    val board = BoardId(boardId)
    val model =
        viewModel(key = "$providerId/$boardId") {
            val site = graph.providerRegistry.get(provider)
            val target =
                CatalogTarget(provider, board, title, site?.metadata?.displayName.orEmpty()).let { base ->
                    site?.let { base.copy(supportedSorts = it.capabilities.supportedSortOptions) } ?: base
                }
            CatalogViewModel(
                target = target,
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
    HandleRequests(request, consume = { model.onIntent(CatalogIntent.ConsumeRequest) }) { current ->
        when (current) {
            is CatalogNavigation.OpenThread -> onOpenThread(providerId, boardId, current.threadId, current.title)
            is CatalogNavigation.OpenShownFile -> onOpenShownFile(current.threadId, current.toAttachment())
            is CatalogNavigation.Browse -> current.url?.let(onBrowse)
            CatalogNavigation.Back -> onBack()
        }
    }
    val context = LocalContext.current
    val images = remember(context) { SingletonImageLoader.get(context) }
    OrbinTheme {
        CompositionLocalProvider(
            LocalCoilImageLoader provides images,
            LocalMediaRenderer provides CoilMediaRenderer,
        ) {
            val rows = (state as? ScreenState.Content)?.data?.rows
            CatalogContent(
                title = "/$boardId/",
                state = state,
                onIntent = model::onIntent,
                threadPane = { threadId ->
                    val threadTitle = rows?.firstOrNull { it.threadId == threadId }?.title ?: title
                    CatalogOpenedThread(
                        provider = providerId,
                        board = boardId,
                        thread = threadId,
                        title = threadTitle,
                        onOpenMedia = { index -> onOpenMedia(threadId, index) },
                        onOpenMediaFiltered =
                            onOpenMediaFiltered?.let { open ->
                                { index, filter -> open(threadId, index, filter) }
                            },
                        store = model.detailThread,
                    )
                },
                onDetailSelection = { id -> if (id == null) model.detailThread.close() },
            )
        }
    }
}

package com.orbin.ios

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.SavedStateHandle
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.network.ktor3.KtorNetworkFetcherFactory
import com.orbin.core.model.BoardId
import com.orbin.core.model.ProviderId
import com.orbin.core.model.ThreadId
import com.orbin.core.model.ThreadKey
import com.orbin.presentation.boards.BoardsViewModel
import com.orbin.presentation.boards.boardWebUrl
import com.orbin.presentation.catalog.CatalogTarget
import com.orbin.presentation.catalog.CatalogViewModel
import com.orbin.presentation.catalog.RegistryCatalogLoader
import com.orbin.presentation.catalog.RepositoryCatalogPreferences
import com.orbin.presentation.flags.ScreenFlags
import com.orbin.presentation.nav.OpenThreadStore
import com.orbin.presentation.state.ScreenState
import com.orbin.presentation.thread.ThreadIntent
import com.orbin.ui.catalog.LocalCatalogDetailClose
import com.orbin.ui.host.boardsController
import com.orbin.ui.host.catalogController
import com.orbin.ui.state.HandleRequests
import com.orbin.ui.thread.ThreadLiveWhileComposed
import com.orbin.ui.thread.ThreadWithArchive
import platform.UIKit.UIViewController

fun redesignBoardsEnabled(): Boolean = ScreenFlags.BOARDS

fun redesignCatalogEnabled(): Boolean = ScreenFlags.CATALOG

fun redesignBoardsController(onOpen: (String, String, String) -> Unit): UIViewController? {
    if (!ScreenFlags.BOARDS) return null
    val model = BoardsViewModel(AppGraph.providerRegistry, AppGraph.boardsRepository, AppGraph.boardMembership)
    return boardsController(model, onOpen) { url -> NativeUiLinks.open(url) }
}

fun redesignCatalogController(
    providerId: String,
    boardId: String,
    title: String,
    siteName: String,
    onOpenThread: (Long, String) -> Unit,
    onBack: () -> Unit,
    onOpenViewer: (Long, ThreadViewerRequest) -> Unit = { _, _ -> },
): UIViewController? {
    if (!ScreenFlags.CATALOG) return null
    val provider = ProviderId(providerId)
    val board = BoardId(boardId)
    val site = AppGraph.providerRegistry.get(provider)
    val target =
        CatalogTarget(provider, board, title, siteName).let { base ->
            site?.let { base.copy(supportedSorts = it.capabilities.supportedSortOptions) } ?: base
        }
    val model =
        CatalogViewModel(
            target = target,
            savedState = SavedStateHandle(),
            loader = RegistryCatalogLoader(AppGraph.providerRegistry),
            preferences = RepositoryCatalogPreferences(AppGraph.readerSettings),
            bookmarks = AppGraph.bookmarksRepository,
            history = AppGraph.historyRepository,
            membership = AppGraph.boardMembership,
            boardUrl = { boardWebUrl(site?.metadata?.id?.value, site?.metadata?.baseUrl, boardId) },
        )
    return catalogController(
        model,
        "/$boardId/",
        sharedCatalogImages,
        onOpenThread,
        { url -> NativeUiLinks.open(url) },
        onBack,
        onOpenShownFile = { threadId, url, video ->
            onOpenViewer(
                threadId,
                ThreadViewerRequest(
                    index = 0,
                    postId = threadId,
                    url = url,
                    files =
                        listOf(
                            IosThreadViewerFile(
                                postId = threadId,
                                url = url,
                                video = video,
                                animated = false,
                                spoiler = false,
                            ),
                        ),
                ),
            )
        },
        windows = IosWindows.directory,
        windowId = foregroundIosWindowId(),
        threadPane = { threadId ->
            val rowTitle =
                (model.state.value as? ScreenState.Content)
                    ?.data
                    ?.rows
                    ?.firstOrNull { it.threadId == threadId }
                    ?.title ?: title
            IosCatalogThread(providerId, boardId, threadId, rowTitle, onOpenViewer, model.detailThread)
        },
    )
}

@Composable
private fun IosCatalogThread(
    providerId: String,
    boardId: String,
    threadId: Long,
    title: String,
    onOpenViewer: (Long, ThreadViewerRequest) -> Unit,
    store: OpenThreadStore,
) {
    val key = ThreadKey(ProviderId(providerId), BoardId(boardId), ThreadId(threadId))
    val model = store.modelFor(key) { catalogThreadViewModel(key, title) }
    val state by model.state.collectAsState()
    val effect = (state as? ScreenState.Content)?.data?.effect
    val close = LocalCatalogDetailClose.current
    HandleRequests(effect, consume = { model.onIntent(ThreadIntent.ConsumeEffect) }) { current ->
        deliver(current, onOpenViewer = { request -> onOpenViewer(threadId, request) }, onClose = close)
    }
    ThreadLiveWhileComposed(model)
    ThreadWithArchive(model, onClose = close)
}

private val sharedCatalogImages: ImageLoader by lazy {
    ImageLoader
        .Builder(PlatformContext.INSTANCE)
        .components {
            add(KtorNetworkFetcherFactory(httpClient = { AppGraph.client }))
        }.build()
}

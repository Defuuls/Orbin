package com.orbin.ios

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
import com.orbin.presentation.state.ScreenState
import com.orbin.presentation.thread.ThreadEffect
import com.orbin.presentation.thread.ThreadIntent
import com.orbin.presentation.thread.ThreadReaderPorts
import com.orbin.presentation.thread.ThreadViewModel
import com.orbin.ui.catalog.LocalCatalogDetailClose
import com.orbin.ui.host.boardsController
import com.orbin.ui.host.catalogController
import com.orbin.ui.thread.ThreadScreen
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
        threadPane = { threadId -> IosCatalogThread(providerId, boardId, threadId, title) },
    )
}

@Composable
private fun IosCatalogThread(
    providerId: String,
    boardId: String,
    threadId: Long,
    title: String,
) {
    val key = ThreadKey(ProviderId(providerId), BoardId(boardId), ThreadId(threadId))
    val model =
        remember(key) {
            ThreadViewModel(
                sites = AppGraph.sites,
                key = key,
                title = title,
                ports =
                    ThreadReaderPorts(
                        threads = AppGraph.threads,
                        bookmarks = AppGraph.bookmarks,
                        memory = AppGraph.threadMemory,
                        history = AppGraph.history,
                        savedThreads = AppGraph.savedThreads,
                        settings = AppGraph.readerSettings.settings,
                    ),
            )
        }
    val state by model.state.collectAsState()
    val effect = (state as? ScreenState.Content)?.data?.effect
    val close = LocalCatalogDetailClose.current
    LaunchedEffect(effect) {
        when (effect) {
            ThreadEffect.Close -> close()
            is ThreadEffect.OpenLink -> NativeUiLinks.open(effect.url)
            null -> return@LaunchedEffect
            else -> Unit
        }
        model.onIntent(ThreadIntent.ConsumeEffect)
    }
    ThreadScreen(state = state, onIntent = model::onIntent)
}

private val sharedCatalogImages: ImageLoader by lazy {
    ImageLoader
        .Builder(PlatformContext.INSTANCE)
        .components {
            add(KtorNetworkFetcherFactory(httpClient = { AppGraph.client }))
        }.build()
}

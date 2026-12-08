package com.orbin.ios

import androidx.lifecycle.SavedStateHandle
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.network.ktor3.KtorNetworkFetcherFactory
import com.orbin.core.model.BoardId
import com.orbin.core.model.ProviderId
import com.orbin.presentation.boards.BoardsViewModel
import com.orbin.presentation.boards.boardWebUrl
import com.orbin.presentation.catalog.CatalogTarget
import com.orbin.presentation.catalog.CatalogViewModel
import com.orbin.presentation.catalog.RegistryCatalogLoader
import com.orbin.presentation.catalog.RepositoryCatalogPreferences
import com.orbin.presentation.flags.ScreenFlags
import com.orbin.ui.host.boardsController
import com.orbin.ui.host.catalogController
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
    )
}

private val sharedCatalogImages: ImageLoader by lazy {
    ImageLoader
        .Builder(PlatformContext.INSTANCE)
        .components {
            add(KtorNetworkFetcherFactory(httpClient = { AppGraph.client }))
        }.build()
}

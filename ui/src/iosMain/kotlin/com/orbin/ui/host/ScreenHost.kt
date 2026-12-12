package com.orbin.ui.host

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.window.ComposeUIViewController
import coil3.ImageLoader
import com.orbin.core.model.MediaType
import com.orbin.presentation.boards.BoardsIntent
import com.orbin.presentation.boards.BoardsRequest
import com.orbin.presentation.boards.BoardsViewModel
import com.orbin.presentation.catalog.CatalogIntent
import com.orbin.presentation.catalog.CatalogNavigation
import com.orbin.presentation.catalog.CatalogViewModel
import com.orbin.presentation.nav.ShortcutSlot
import com.orbin.presentation.state.ScreenState
import com.orbin.ui.boards.BoardsContent
import com.orbin.ui.catalog.CatalogContent
import com.orbin.ui.catalog.CloseOpenThreadWhenReleased
import com.orbin.ui.chrome.LocalWindowDirectory
import com.orbin.ui.chrome.LocalWindowId
import com.orbin.ui.chrome.WindowDirectory
import com.orbin.ui.keyboard.LocalShortcutSlot
import com.orbin.ui.keyboard.withShortcutCommands
import com.orbin.ui.media.CoilMediaRenderer
import com.orbin.ui.media.LocalCoilImageLoader
import com.orbin.ui.media.LocalMediaRenderer
import com.orbin.ui.state.HandleRequests
import com.orbin.ui.theme.OrbinTheme
import platform.UIKit.UIViewController

fun boardsController(
    model: BoardsViewModel,
    onOpen: (String, String, String) -> Unit,
    onBrowse: (String) -> Unit,
): UIViewController =
    ComposeUIViewController {
        val state by model.state.collectAsState()
        val request = (state as? ScreenState.Content)?.data?.request
        HandleRequests(request, consume = { model.onIntent(BoardsIntent.ConsumeRequest) }) { current ->
            when (current) {
                is BoardsRequest.Open -> onOpen(current.providerId.value, current.boardId.value, current.title)
                is BoardsRequest.Browse -> current.url?.let(onBrowse)
            }
        }
        OrbinTheme { BoardsContent(state, model::onIntent) }
    }

fun catalogController(
    model: CatalogViewModel,
    title: String,
    images: ImageLoader,
    onOpenThread: (Long, String) -> Unit,
    onBrowse: (String) -> Unit,
    onBack: () -> Unit,
    threadPane: @Composable (Long) -> Unit = {},
    onOpenShownFile: (Long, String, Boolean) -> Unit = { _, _, _ -> },
    windows: WindowDirectory? = null,
    windowId: String? = null,
    threadsBeside: Boolean = true,
): UIViewController {
    val slot = ShortcutSlot()
    val compose =
        ComposeUIViewController {
            CloseOpenThreadWhenReleased(model.detailThread)
            val state by model.state.collectAsState()
            val request = (state as? ScreenState.Content)?.data?.request
            HandleRequests(request, consume = { model.onIntent(CatalogIntent.ConsumeRequest) }) { current ->
                when (current) {
                    is CatalogNavigation.OpenThread -> onOpenThread(current.threadId, current.title)
                    is CatalogNavigation.OpenShownFile ->
                        onOpenShownFile(current.threadId, current.sourceUrl, current.type == MediaType.VIDEO)
                    is CatalogNavigation.Browse -> current.url?.let(onBrowse)
                    CatalogNavigation.Back -> onBack()
                }
            }
            OrbinTheme {
                CompositionLocalProvider(
                    LocalShortcutSlot provides slot,
                    LocalWindowDirectory provides windows,
                    LocalWindowId provides windowId,
                    LocalCoilImageLoader provides images,
                    LocalMediaRenderer provides CoilMediaRenderer,
                ) {
                    CatalogContent(
                        title,
                        state,
                        model::onIntent,
                        threadPane = threadPane,
                        onDetailSelection = { id -> if (id == null) model.detailThread.close() },
                        threadsBeside = threadsBeside,
                    )
                }
            }
        }
    return compose.withShortcutCommands(slot)
}

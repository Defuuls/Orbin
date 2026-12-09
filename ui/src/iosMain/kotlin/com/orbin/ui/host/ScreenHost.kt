package com.orbin.ui.host

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.window.ComposeUIViewController
import coil3.ImageLoader
import com.orbin.presentation.boards.BoardsIntent
import com.orbin.presentation.boards.BoardsRequest
import com.orbin.presentation.boards.BoardsViewModel
import com.orbin.presentation.catalog.CatalogIntent
import com.orbin.presentation.catalog.CatalogNavigation
import com.orbin.presentation.catalog.CatalogViewModel
import com.orbin.presentation.state.ScreenState
import com.orbin.ui.boards.BoardsContent
import com.orbin.ui.catalog.CatalogContent
import com.orbin.ui.catalog.CloseOpenThreadWhenReleased
import com.orbin.ui.media.CoilMediaRenderer
import com.orbin.ui.media.LocalCoilImageLoader
import com.orbin.ui.media.LocalMediaRenderer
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
        androidx.compose.runtime.LaunchedEffect(request) {
            when (request) {
                is BoardsRequest.Open -> onOpen(request.providerId.value, request.boardId.value, request.title)
                is BoardsRequest.Browse -> request.url?.let(onBrowse)
                null -> Unit
            }
            if (request != null) model.onIntent(BoardsIntent.ConsumeRequest)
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
): UIViewController =
    ComposeUIViewController {
        CloseOpenThreadWhenReleased(model.detailThread)
        val state by model.state.collectAsState()
        val request = (state as? ScreenState.Content)?.data?.request
        androidx.compose.runtime.LaunchedEffect(request) {
            when (request) {
                is CatalogNavigation.OpenThread -> onOpenThread(request.threadId, request.title)
                is CatalogNavigation.Browse -> request.url?.let(onBrowse)
                CatalogNavigation.Back -> onBack()
                null -> Unit
            }
            if (request != null) model.onIntent(CatalogIntent.ConsumeRequest)
        }
        OrbinTheme {
            CompositionLocalProvider(
                LocalCoilImageLoader provides images,
                LocalMediaRenderer provides CoilMediaRenderer,
            ) {
                CatalogContent(
                    title,
                    state,
                    model::onIntent,
                    threadPane = threadPane,
                    onDetailSelection = { id -> if (id == null) model.detailThread.close() },
                )
            }
        }
    }

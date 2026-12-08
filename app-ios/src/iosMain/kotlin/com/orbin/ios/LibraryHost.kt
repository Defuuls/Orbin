package com.orbin.ios

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.CreationExtras
import com.orbin.data.repository.DownloadRepositoryImpl
import com.orbin.domain.bookmarks.BookmarkStatusRefresher
import com.orbin.presentation.library.LibraryEffect
import com.orbin.presentation.library.LibraryTab
import com.orbin.presentation.library.LibraryViewModel
import com.orbin.provider.api.require
import com.orbin.ui.library.libraryViewController
import platform.UIKit.UIViewController
import kotlin.reflect.KClass

/**
 * Shared Library screen for the iOS host. Swift calls this only when [com.orbin.presentation.flags.ScreenFlags.LIBRARY]
 * is true; the current library stays on screen while the flag is off.
 */
fun makeLibraryController(
    section: String,
    onOpenThread: (String, String, Long, String) -> Unit,
    onOpenFile: (String) -> Unit,
): UIViewController {
    val graph = AppGraph
    val store = ViewModelStore()
    val viewModel =
        ViewModelProvider.create(
            store,
            libraryFactory(graph, LibraryTab.fromSection(section)),
        )[LibraryViewModel::class]
    return libraryViewController(
        viewModel = viewModel,
        onEffect = { effect ->
            when (effect) {
                is LibraryEffect.OpenThread ->
                    onOpenThread(effect.providerId, effect.boardId, effect.threadId, effect.title)
                is LibraryEffect.OpenFile -> onOpenFile(effect.id)
            }
        },
        onRelease = { store.clear() },
    )
}

private fun libraryFactory(
    graph: AppGraph,
    tab: LibraryTab,
): ViewModelProvider.Factory =
    object : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(
            modelClass: KClass<T>,
            extras: CreationExtras,
        ): T {
            val downloads = DownloadRepositoryImpl(graph.downloadDao)
            val statuses =
                BookmarkStatusRefresher(
                    graph.bookmarks,
                    fetch = { key ->
                        graph.providerRegistry.require(key.provider).getThread(key.board, key.thread)
                    },
                )
            @Suppress("UNCHECKED_CAST")
            return LibraryViewModel(
                sites = graph.providerRegistry,
                bookmarks = graph.bookmarks,
                history = graph.history,
                settings = graph.settings,
                memory = graph.threadMemory,
                boards = graph.boards,
                media = graph.mediaLibrary,
                downloads = downloads,
                statuses = statuses,
                initialTab = tab,
            ) as T
        }
    }

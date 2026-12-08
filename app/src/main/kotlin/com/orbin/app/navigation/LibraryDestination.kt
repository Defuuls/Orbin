package com.orbin.app.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import com.orbin.domain.bookmarks.BookmarkStatusRefresher
import com.orbin.domain.repository.BoardRepository
import com.orbin.domain.repository.BookmarkRepository
import com.orbin.domain.repository.DownloadRepository
import com.orbin.domain.repository.HistoryRepository
import com.orbin.domain.repository.MediaLibraryRepository
import com.orbin.domain.repository.SettingsRepository
import com.orbin.domain.repository.ThreadMemoryRepository
import com.orbin.presentation.library.LibraryEffect
import com.orbin.presentation.library.LibraryTab
import com.orbin.presentation.library.LibraryViewModel
import com.orbin.provider.api.ProviderRegistry
import com.orbin.ui.library.LibraryScreen
import com.orbin.ui.theme.OrbinTheme
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlin.reflect.KClass

/** Repositories the Library model reads. Hilt stays in the Android host; the model does not. */
@HiltViewModel
class LibraryBindings
    @Inject
    constructor(
        val bookmarks: BookmarkRepository,
        val history: HistoryRepository,
        val settings: SettingsRepository,
        val memory: ThreadMemoryRepository,
        val boards: BoardRepository,
        val sites: ProviderRegistry,
        val media: MediaLibraryRepository,
        val downloads: DownloadRepository,
        val statuses: BookmarkStatusRefresher,
    ) : ViewModel()

@Composable
internal fun LibraryDestination(
    tab: LibraryTab,
    onOpenThread: OpenSourceThread,
    onBack: (() -> Unit)? = null,
    onOpenFile: (String) -> Unit = {},
    bottomBar: (@Composable () -> Unit)? = null,
) {
    val bindings = hiltViewModel<LibraryBindings>()
    val owner = checkNotNull(LocalViewModelStoreOwner.current)
    val viewModel =
        remember(owner, tab) {
            ViewModelProvider.create(owner, libraryFactory(bindings, tab))[LibraryViewModel::class]
        }
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is LibraryEffect.OpenThread ->
                    onOpenThread(effect.providerId, effect.boardId, effect.threadId, effect.title)
                is LibraryEffect.OpenFile -> onOpenFile(effect.id)
            }
        }
    }
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
            OrbinTheme {
                LibraryScreen(
                    state = state,
                    onIntent = viewModel::onIntent,
                    onBack = onBack,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        bottomBar?.invoke()
    }
}

private fun libraryFactory(
    bindings: LibraryBindings,
    tab: LibraryTab,
): ViewModelProvider.Factory =
    object : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(
            modelClass: KClass<T>,
            extras: CreationExtras,
        ): T {
            @Suppress("UNCHECKED_CAST")
            return LibraryViewModel(
                sites = bindings.sites,
                bookmarks = bindings.bookmarks,
                history = bindings.history,
                settings = bindings.settings,
                memory = bindings.memory,
                boards = bindings.boards,
                media = bindings.media,
                downloads = bindings.downloads,
                statuses = bindings.statuses,
                initialTab = tab,
            ) as T
        }
    }

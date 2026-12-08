package com.orbin.app.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.CreationExtras
import com.orbin.app.di.LibraryBindings
import com.orbin.presentation.library.LibraryEffect
import com.orbin.presentation.library.LibraryTab
import com.orbin.presentation.library.LibraryViewModel
import com.orbin.ui.library.LibraryScreen
import com.orbin.ui.theme.OrbinTheme
import kotlin.reflect.KClass

@Composable
internal fun LibraryDestination(
    viewModel: LibraryViewModel,
    onOpenThread: OpenSourceThread,
    onBack: (() -> Unit)? = null,
    onOpenFile: (String) -> Unit = {},
    bottomBar: (@Composable () -> Unit)? = null,
) {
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

internal fun libraryViewModelFactory(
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

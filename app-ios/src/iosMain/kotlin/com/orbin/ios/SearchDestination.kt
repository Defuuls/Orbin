package com.orbin.ios

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.ComposeUIViewController
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import com.orbin.presentation.flags.DestinationFlags
import com.orbin.presentation.nav.viewModelFactory
import com.orbin.presentation.search.SearchViewModel
import com.orbin.ui.search.SearchScreen
import com.orbin.ui.theme.OrbinTheme
import platform.UIKit.UIViewController

/** Read by the iOS host. Off leaves the existing search screen in place. */
fun searchDestinationEnabled(): Boolean = DestinationFlags.SEARCH

/** The shared search screen. [onOpenThread] receives provider, board, thread number, and title. */
fun searchViewController(onOpenThread: (String, String, Long, String) -> Unit): UIViewController =
    ComposeUIViewController { SearchHost(onOpenThread) }

@Composable
private fun SearchHost(onOpenThread: (String, String, Long, String) -> Unit) {
    val store = remember { ViewModelStore() }
    val owner =
        remember(store) {
            object : ViewModelStoreOwner {
                override val viewModelStore: ViewModelStore = store
            }
        }
    DisposableEffect(store) {
        onDispose { store.clear() }
    }
    val model =
        remember(owner) {
            ViewModelProvider.create(
                owner,
                viewModelFactory {
                    SearchViewModel(
                        searchRepository = AppGraph.searchRepository,
                        boardRepository = AppGraph.boardRepository,
                        preferences = AppGraph.boardPreferencesRepository,
                        settingsRepository = AppGraph.settingsRepository,
                        sites = AppGraph.providerRegistry,
                    )
                },
            )[SearchViewModel::class]
        }
    val state by model.state.collectAsState()
    LaunchedEffect(model) {
        model.opened.collect { hit ->
            onOpenThread(hit.providerId, hit.board, hit.thread, hit.title)
        }
    }
    OrbinTheme {
        SearchScreen(state = state, onIntent = model::onIntent, modifier = Modifier.fillMaxSize())
    }
}

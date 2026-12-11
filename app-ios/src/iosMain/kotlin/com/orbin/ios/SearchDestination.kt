package com.orbin.ios

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import com.orbin.presentation.flags.ScreenFlags
import com.orbin.presentation.nav.ShortcutSlot
import com.orbin.presentation.nav.viewModelFactory
import com.orbin.presentation.search.SearchViewModel
import com.orbin.ui.keyboard.LocalShortcutSlot
import com.orbin.ui.keyboard.withShortcutCommands
import com.orbin.ui.search.SearchScreen
import com.orbin.ui.theme.OrbinTheme
import platform.UIKit.UIViewController

/** Read by the iOS host. On shows the shared search screen. Off leaves the existing search in place. */
fun searchDestinationEnabled(): Boolean = ScreenFlags.SEARCH

/** The shared search screen. [onOpenThread] receives provider, board, thread number, and title. */
fun searchViewController(onOpenThread: (String, String, Long, String) -> Unit): UIViewController {
    val slot = ShortcutSlot()
    val compose =
        ComposeUIViewController {
            CompositionLocalProvider(LocalShortcutSlot provides slot) {
                SearchHost(onOpenThread)
            }
        }
    return compose.withShortcutCommands(slot)
}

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
                        searchRepository = AppGraph.search,
                        boardRepository = AppGraph.boardRepository,
                        preferences = AppGraph.boardPreferencesRepository,
                        settingsRepository = AppGraph.settings,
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

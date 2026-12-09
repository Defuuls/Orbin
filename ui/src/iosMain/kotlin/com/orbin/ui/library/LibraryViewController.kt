package com.orbin.ui.library

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.window.ComposeUIViewController
import com.orbin.presentation.library.LibraryEffect
import com.orbin.presentation.library.LibraryViewModel
import com.orbin.presentation.nav.ShortcutSlot
import com.orbin.ui.keyboard.LocalShortcutSlot
import com.orbin.ui.keyboard.withShortcutCommands
import com.orbin.ui.theme.OrbinTheme
import platform.UIKit.UIViewController

/**
 * Library as a view controller. The host owns [viewModel] and [onRelease] drops it when this
 * controller's composition leaves.
 */
fun libraryViewController(
    viewModel: LibraryViewModel,
    onEffect: (LibraryEffect) -> Unit,
    onRelease: () -> Unit = {},
): UIViewController {
    val slot = ShortcutSlot()
    val compose =
        ComposeUIViewController {
            DisposableEffect(viewModel) {
                onDispose(onRelease)
            }
            val state by viewModel.state.collectAsState()
            LaunchedEffect(viewModel) {
                viewModel.effects.collect(onEffect)
            }
            OrbinTheme {
                CompositionLocalProvider(LocalShortcutSlot provides slot) {
                    LibraryScreen(state = state, onIntent = viewModel::onIntent)
                }
            }
        }
    return compose.withShortcutCommands(slot)
}

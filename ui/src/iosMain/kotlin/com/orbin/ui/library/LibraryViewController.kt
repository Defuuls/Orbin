package com.orbin.ui.library

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.window.ComposeUIViewController
import com.orbin.presentation.library.LibraryEffect
import com.orbin.presentation.library.LibraryViewModel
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
): UIViewController =
    ComposeUIViewController {
        DisposableEffect(viewModel) {
            onDispose(onRelease)
        }
        val state by viewModel.state.collectAsState()
        LaunchedEffect(viewModel) {
            viewModel.effects.collect(onEffect)
        }
        OrbinTheme {
            LibraryScreen(state = state, onIntent = viewModel::onIntent)
        }
    }

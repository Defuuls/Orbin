package com.orbin.ui.thread

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.window.ComposeUIViewController
import com.orbin.presentation.nav.ShortcutSlot
import com.orbin.presentation.state.ScreenState
import com.orbin.presentation.thread.ThreadEffect
import com.orbin.presentation.thread.ThreadIntent
import com.orbin.presentation.thread.ThreadViewModel
import com.orbin.ui.keyboard.LocalShortcutSlot
import com.orbin.ui.keyboard.withShortcutCommands
import com.orbin.ui.state.HandleRequests
import com.orbin.ui.theme.OrbinTheme
import kotlinx.coroutines.flow.StateFlow
import platform.UIKit.UIViewController

/** Hosts the shared Thread screen. The caller handles effects such as the existing viewer. */
fun threadComposeController(
    viewModel: ThreadViewModel,
    onEffect: (ThreadEffect) -> Unit,
    initialPostId: Long? = null,
    mediaScrollIndex: Int? = null,
): UIViewController {
    val slot = ShortcutSlot()
    val compose =
        ComposeUIViewController {
            CompositionLocalProvider(LocalShortcutSlot provides slot) {
                ThreadHost(viewModel, onEffect, initialPostId, mediaScrollIndex)
            }
        }
    return compose.withShortcutCommands(slot)
}

@Composable
private fun ThreadHost(
    viewModel: ThreadViewModel,
    onEffect: (ThreadEffect) -> Unit,
    initialPostId: Long?,
    mediaScrollIndex: Int?,
) {
    val state = viewModel.state.collectState()
    val effect = (state as? ScreenState.Content)?.data?.effect
    var pendingPost by remember(initialPostId) { mutableStateOf(initialPostId) }
    var pendingMedia by remember(mediaScrollIndex) { mutableStateOf(mediaScrollIndex) }
    HandleRequests(effect, consume = { viewModel.onIntent(ThreadIntent.ConsumeEffect) }, handle = onEffect)
    ThreadLiveWhileComposed(viewModel)
    OrbinTheme {
        ThreadWithArchive(
            viewModel,
            onClose = { onEffect(ThreadEffect.Close) },
            initialPostId = pendingPost,
            onInitialPostConsumed = { pendingPost = null },
            mediaScrollIndex = pendingMedia,
            onMediaScrollConsumed = { pendingMedia = null },
        )
    }
}

@Composable
private fun <T> StateFlow<T>.collectState(): T {
    val flow = this
    var value by remember(flow) { mutableStateOf(flow.value) }
    LaunchedEffect(flow) { flow.collect { value = it } }
    return value
}

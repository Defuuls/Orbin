package com.orbin.ui.feed

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.window.ComposeUIViewController
import com.orbin.presentation.feed.FeedMedia
import com.orbin.presentation.feed.FeedPost
import com.orbin.presentation.feed.FeedViewModel
import com.orbin.presentation.feed.collectIosNavigation
import com.orbin.presentation.feed.iosImmersiveRequest
import com.orbin.presentation.flags.ScreenFlags
import com.orbin.presentation.nav.ShortcutSlot
import com.orbin.presentation.state.ScreenState
import com.orbin.ui.keyboard.LocalShortcutSlot
import com.orbin.ui.keyboard.withShortcutCommands
import com.orbin.ui.theme.OrbinTheme
import platform.UIKit.UIViewController

/**
 * The shared feed, hosted inside the iOS posts tab.
 * Effects are consumed here so Open, Play and Choose boards reach the existing navigation.
 */
fun feedViewController(
    model: FeedViewModel,
    onOpen: (String, String, String, String) -> Unit,
    onPlay: (String, String, String, String) -> Unit,
    onChooseBoards: () -> Unit,
    onShare: (String, String?) -> Unit = { _, _ -> },
    onSaveFile: (FeedPost, FeedMedia) -> Unit = { _, _ -> },
): UIViewController {
    val slot = ShortcutSlot()
    val compose =
        ComposeUIViewController {
            val state by model.state.collectAsState()
            var immersiveOpen by remember { mutableStateOf(false) }
            SideEffect { iosImmersiveRequest = { immersiveOpen = true } }
            DisposableEffect(Unit) {
                onDispose { iosImmersiveRequest = null }
            }
            LaunchedEffect(model) {
                model.collectIosNavigation(onOpen, onPlay, onChooseBoards)
            }
            val shown = (state as? ScreenState.Content)?.data
            OrbinTheme {
                CompositionLocalProvider(LocalShortcutSlot provides slot) {
                    if (ScreenFlags.IMMERSIVE && immersiveOpen && shown != null) {
                        IosImmersivePager(
                            posts = shown.posts,
                            startId = shown.focusId,
                            onClose = { immersiveOpen = false },
                            onOpen = onOpen,
                            onPlay = onPlay,
                            onFeed = model::onIntent,
                            onShare = onShare,
                            onSaveFile = onSaveFile,
                        )
                    } else {
                        FeedScreen(state = state, onIntent = model::onIntent)
                    }
                }
            }
        }
    return compose.withShortcutCommands(slot)
}

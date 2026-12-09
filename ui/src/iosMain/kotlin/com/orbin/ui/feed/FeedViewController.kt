package com.orbin.ui.feed

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.window.ComposeUIViewController
import com.orbin.presentation.feed.FeedViewModel
import com.orbin.presentation.feed.collectIosNavigation
import com.orbin.presentation.nav.ShortcutSlot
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
): UIViewController {
    val slot = ShortcutSlot()
    val compose =
        ComposeUIViewController {
            val state by model.state.collectAsState()
            LaunchedEffect(model) {
                model.collectIosNavigation(onOpen, onPlay, onChooseBoards)
            }
            OrbinTheme {
                CompositionLocalProvider(LocalShortcutSlot provides slot) {
                    FeedScreen(state = state, onIntent = model::onIntent)
                }
            }
        }
    return compose.withShortcutCommands(slot)
}

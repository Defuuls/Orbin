package com.orbin.ui.feed

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.window.ComposeUIViewController
import com.orbin.presentation.feed.FeedViewModel
import com.orbin.presentation.feed.IosFeedNavigation
import com.orbin.presentation.feed.iosNavigation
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
): UIViewController =
    ComposeUIViewController {
        val state by model.state.collectAsState()
        LaunchedEffect(model) {
            model.effects.collect { effect ->
                when (val call = effect.iosNavigation()) {
                    is IosFeedNavigation.Open -> onOpen(call.provider, call.board, call.thread, call.title)
                    is IosFeedNavigation.Play -> onPlay(call.provider, call.board, call.thread, call.url)
                    IosFeedNavigation.ChooseBoards -> onChooseBoards()
                    null -> Unit
                }
            }
        }
        OrbinTheme {
            FeedScreen(state = state, onIntent = model::onIntent)
        }
    }

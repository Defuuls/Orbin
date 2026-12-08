package com.orbin.ui.feed

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.window.ComposeUIViewController
import com.orbin.presentation.feed.FeedViewModel
import com.orbin.ui.theme.OrbinTheme
import platform.UIKit.UIViewController

/** The shared feed, hosted for the iOS app. The app shows it only when the feed flag is on. */
fun feedViewController(model: FeedViewModel): UIViewController =
    ComposeUIViewController {
        val state by model.state.collectAsState()
        OrbinTheme {
            FeedScreen(state = state, onIntent = model::onIntent)
        }
    }

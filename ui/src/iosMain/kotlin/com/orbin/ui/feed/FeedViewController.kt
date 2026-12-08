package com.orbin.ui.feed

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.window.ComposeUIViewController
import com.orbin.presentation.feed.FeedEffect
import com.orbin.presentation.feed.FeedViewModel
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
                when (effect) {
                    is FeedEffect.Open ->
                        onOpen(
                            effect.post.key.provider.value,
                            effect.post.key.board.value,
                            effect.post.key.thread.value
                                .toString(),
                            effect.post.title,
                        )
                    is FeedEffect.Play ->
                        effect.post.media?.let { media ->
                            onPlay(
                                effect.post.key.provider.value,
                                effect.post.key.board.value,
                                effect.post.key.thread.value
                                    .toString(),
                                media.sourceUrl,
                            )
                        }
                    FeedEffect.ChooseBoards -> onChooseBoards()
                    FeedEffect.Immersive -> Unit
                }
            }
        }
        OrbinTheme {
            FeedScreen(state = state, onIntent = model::onIntent)
        }
    }

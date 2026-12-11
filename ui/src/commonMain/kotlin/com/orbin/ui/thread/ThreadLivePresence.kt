package com.orbin.ui.thread

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import com.orbin.presentation.thread.ThreadIntent
import com.orbin.presentation.thread.ThreadViewModel

/**
 * Starts live refresh while [model] is composed and the app is in the foreground.
 * Android hosts use the resumed lifecycle instead. iOS pauses when the scene resigns active,
 * which is the same moment an Android activity leaves the resumed state.
 */
@Composable
fun ThreadLiveWhileComposed(model: ThreadViewModel) {
    val foreground = rememberThreadForeground()
    DisposableEffect(model, foreground) {
        if (foreground) model.onIntent(ThreadIntent.Shown)
        onDispose { model.onIntent(ThreadIntent.Hidden) }
    }
}

@Composable
internal expect fun rememberThreadForeground(): Boolean

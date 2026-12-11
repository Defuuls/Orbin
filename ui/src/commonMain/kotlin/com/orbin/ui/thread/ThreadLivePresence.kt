package com.orbin.ui.thread

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import com.orbin.presentation.thread.ThreadIntent
import com.orbin.presentation.thread.ThreadViewModel

/**
 * Starts live refresh while [model] is composed and stops it when the composition leaves.
 * Android uses the resumed lifecycle instead, so a backgrounded activity does not keep polling.
 */
@Composable
fun ThreadLiveWhileComposed(model: ThreadViewModel) {
    DisposableEffect(model) {
        model.onIntent(ThreadIntent.Shown)
        onDispose { model.onIntent(ThreadIntent.Hidden) }
    }
}

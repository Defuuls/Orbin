package com.orbin.ui.catalog

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import com.orbin.presentation.nav.OpenThreadStore

/**
 * Drops [store] when this composition leaves. The iOS catalog controller calls it, so the open
 * thread ends when that controller is released or popped. A cover that keeps the composition,
 * such as the media viewer, does not.
 */
@Composable
fun CloseOpenThreadWhenReleased(store: OpenThreadStore) {
    DisposableEffect(store) {
        onDispose { store.close() }
    }
}

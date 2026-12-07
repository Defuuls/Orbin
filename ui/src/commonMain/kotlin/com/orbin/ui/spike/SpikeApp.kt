package com.orbin.ui.spike

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import com.orbin.ui.design.Orbin
import com.orbin.ui.design.OrbinTheme

/**
 * The Phase 0 spike: the redesign's hardest screens on the real data path, with frame pacing,
 * start time, memory and swipe-to-video latency recorded for the Results screen. Debug only.
 *
 * [onClose] runs when back is pressed on the feed; the host's own back gesture calls [SpikeState.back].
 */
@Composable
fun SpikeApp(
    host: SpikeHost,
    state: SpikeState,
    onClose: () -> Unit,
) {
    LaunchedEffect(Unit) {
        withFrameNanos { }
        host.metrics.firstFrame()
    }
    OrbinTheme {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(Orbin.colors.ground)
                    .windowInsetsPadding(WindowInsets.safeDrawing),
        ) {
            val screen = state.current
            SpikeTopBar(
                title = screen.title(state),
                backLabel = if (state.canGoBack) "Back" else "Close",
                onBack = { if (!state.back()) onClose() },
                onMenu = if (screen == SpikeScreen.Feed) ({ state.open(SpikeScreen.Menu) }) else null,
            )
            when (screen) {
                SpikeScreen.Feed -> FeedScreen(state, host)
                is SpikeScreen.Thread -> ThreadScreen(screen, state, host)
                is SpikeScreen.Viewer -> ViewerScreen(screen, host)
                SpikeScreen.Immersive -> ImmersiveScreen(state, host)
                SpikeScreen.Menu -> MenuScreen(state, host)
                SpikeScreen.Report -> ReportScreen(host)
            }
        }
    }
}

private fun SpikeScreen.title(state: SpikeState): String =
    when (this) {
        SpikeScreen.Feed -> state.source.label
        is SpikeScreen.Thread -> title
        is SpikeScreen.Viewer -> "Files"
        SpikeScreen.Immersive -> "Immersive"
        SpikeScreen.Menu -> "Redesign spike"
        SpikeScreen.Report -> "Results"
    }

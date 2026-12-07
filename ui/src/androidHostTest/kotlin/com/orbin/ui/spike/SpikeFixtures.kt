package com.orbin.ui.spike

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import coil3.ImageLoader

/**
 * A video that is prepared as soon as it is composed, shows its first frame the moment it
 * becomes active, and counts activations.
 */
internal class FakeVideo : SpikeVideo {
    val activated = mutableListOf<String>()
    val prepared = mutableListOf<String>()

    @Composable
    override fun Content(
        url: String,
        active: Boolean,
        onReady: () -> Unit,
        onFirstFrame: () -> Unit,
        modifier: Modifier,
    ) {
        LaunchedEffect(url) {
            prepared += url
            onReady()
        }
        LaunchedEffect(url, active) {
            if (active) {
                activated += url
                onFirstFrame()
            }
        }
        Box(modifier)
    }
}

/** Fixtures, a fake video and an image loader with no network: images show their placeholder. */
internal fun fixtureHost(
    context: Context,
    video: SpikeVideo = FakeVideo(),
    metrics: SpikeMetrics = SpikeMetrics(),
) = SpikeHost(
    platform = "Robolectric",
    imageLoader = ImageLoader.Builder(context).build(),
    video = video,
    liveSource = null,
    metrics = metrics,
)

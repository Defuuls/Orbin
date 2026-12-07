package com.orbin.ui.spike

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import coil3.ImageLoader

/**
 * What a platform hands the spike. Images and video go through the app's own clients: the host
 * builds [imageLoader] on the app's HTTP client, and [video] is the app's native player, so the
 * spike measures the networking and playback the redesign would really ship.
 */
class SpikeHost(
    val platform: String,
    val imageLoader: ImageLoader,
    val video: SpikeVideo,
    val liveSource: SpikeSource?,
    val metrics: SpikeMetrics,
)

/** A native video surface placed inside the Compose tree. */
interface SpikeVideo {
    /**
     * Plays [url] silently on a loop while [active]; an inactive one may prepare but must not
     * play. [onReady] is called each time this content finishes preparing the video (downloaded
     * or converted as the platform needs), whether or not it is active; a platform that cannot
     * tell never calls it, and the report then shows no preparation split. [onFirstFrame] is
     * called once each time the video is active with a frame on screen.
     */
    @Composable
    fun Content(
        url: String,
        active: Boolean,
        onReady: () -> Unit,
        onFirstFrame: () -> Unit,
        modifier: Modifier,
    )
}

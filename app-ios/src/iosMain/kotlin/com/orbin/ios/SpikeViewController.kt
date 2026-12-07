package com.orbin.ios

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.UIKitView
import androidx.compose.ui.window.ComposeUIViewController
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.memory.MemoryCache
import coil3.network.ktor3.KtorNetworkFetcherFactory
import coil3.serviceLoaderEnabled
import com.orbin.ui.spike.SpikeApp
import com.orbin.ui.spike.SpikeHost
import com.orbin.ui.spike.SpikeMetrics
import com.orbin.ui.spike.SpikePreparationGate
import com.orbin.ui.spike.SpikeState
import com.orbin.ui.spike.SpikeVideo
import com.orbin.ui.spike.spikeLiveSource
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.readValue
import kotlinx.coroutines.awaitCancellation
import platform.AVFoundation.AVLayerVideoGravityResizeAspect
import platform.AVFoundation.AVPlayerItem
import platform.AVFoundation.AVPlayerLayer
import platform.AVFoundation.AVPlayerLooper
import platform.AVFoundation.AVQueuePlayer
import platform.AVFoundation.muted
import platform.AVFoundation.pause
import platform.AVFoundation.play
import platform.CoreGraphics.CGRectZero
import platform.Foundation.NSURL
import platform.QuartzCore.CATransaction
import platform.UIKit.UIDevice
import platform.UIKit.UIView
import platform.UIKit.UIViewController

// A fixed cap, so memory after the warm-up swipes stays flat unless something leaks. A share of
// RAM would let the cache grow to gigabytes on a current iPhone.
private const val IMAGE_MEMORY_BYTES = 128 * 1024 * 1024

/**
 * The redesign spike (Phase 0) on iOS, opened from a hidden gesture in Settings. Images go
 * through the app's own client and video through [NativeUiMedia.preparePlayback], so the spike
 * measures the networking and playback the app already ships.
 */
@Suppress("unused", "FunctionName") // Called from Swift as SpikeViewControllerKt.SpikeViewController(onClose:).
fun SpikeViewController(onClose: () -> Unit): UIViewController {
    // Made before the controller, so the open-to-frame times include Compose's own start-up.
    val metrics = SpikeMetrics()
    ensureNativeUiAppStarted()
    val host =
        SpikeHost(
            platform = "${UIDevice.currentDevice.model}, iOS ${UIDevice.currentDevice.systemVersion}",
            imageLoader = spikeImageLoader(),
            video = AvPlayerVideo,
            liveSource = spikeLiveSource(AppGraph.providers),
            metrics = metrics,
        )
    val state = SpikeState(host.liveSource)
    return ComposeUIViewController { SpikeApp(host = host, state = state, onClose = onClose) }
}

/**
 * Coil on the app's client, so images keep its encrypted DNS and identification. The service
 * loader stays off: left on, Coil's Ktor module registers its own default client, which resolves
 * names with the system's plain DNS. `scripts/validate_repo.py` keeps it off.
 */
private fun spikeImageLoader(): ImageLoader {
    val context = PlatformContext.INSTANCE
    return ImageLoader
        .Builder(context)
        .serviceLoaderEnabled(false)
        .components { add(KtorNetworkFetcherFactory(httpClient = { AppGraph.client })) }
        .memoryCache { MemoryCache.Builder().maxSizeBytes(IMAGE_MEMORY_BYTES.toLong()).build() }
        .diskCache(null)
        .build()
}

/**
 * AVPlayer in a UIKit island, fed by the app's own playback preparation (WebM is converted).
 * Off-screen videos take turns through [preparationGate]; the one on screen never waits.
 */
private val preparationGate = SpikePreparationGate()

private object AvPlayerVideo : SpikeVideo {
    @OptIn(ExperimentalForeignApi::class)
    @Composable
    override fun Content(
        url: String,
        active: Boolean,
        onReady: () -> Unit,
        onFirstFrame: () -> Unit,
        modifier: Modifier,
    ) {
        var readyUrl by remember(url) { mutableStateOf<String?>(null) }
        val currentOnReady by rememberUpdatedState(onReady)
        val currentActive by rememberUpdatedState(active)
        LaunchedEffect(url) {
            // Off screen, wait for the one preparation slot, so WebM conversions never pile up.
            val turn = preparationGate.awaitTurn { currentActive }
            val task =
                NativeUiMedia.preparePlayback(url) { state ->
                    if (state.failed) turn.release()
                    val ready = state.readyUrl
                    if (ready != null && readyUrl == null) {
                        readyUrl = ready
                        turn.release()
                        currentOnReady()
                    }
                }
            try {
                awaitCancellation()
            } finally {
                // Cancelling the task stops a conversion still running and deletes its files.
                task.cancel()
                turn.release()
            }
        }
        val playable = readyUrl?.let { NSURL.URLWithString(it) } ?: return
        val loop = remember(playable) { LoopingPlayer(playable) }
        DisposableEffect(loop) { onDispose { loop.release() } }
        LaunchedEffect(loop, active) { if (active) loop.player.play() else loop.player.pause() }
        LaunchedEffect(loop, active) {
            if (!active) return@LaunchedEffect
            while (!loop.layer.readyForDisplay) withFrameNanos { }
            onFirstFrame()
        }
        UIKitView(factory = { PlayerLayerView(loop.layer) }, modifier = modifier)
    }
}

/** A muted, looping player and the layer that shows it. */
private class LoopingPlayer(
    url: NSURL,
) {
    val player = AVQueuePlayer().apply { muted = true }
    private val looper = AVPlayerLooper.playerLooperWithPlayer(player, AVPlayerItem(uRL = url))
    val layer = AVPlayerLayer.playerLayerWithPlayer(player).apply { videoGravity = AVLayerVideoGravityResizeAspect }

    fun release() {
        looper.disableLooping()
        player.pause()
        player.removeAllItems()
    }
}

/** Keeps the player layer the size of its view. */
@OptIn(ExperimentalForeignApi::class)
private class PlayerLayerView(
    private val playerLayer: AVPlayerLayer,
) : UIView(frame = CGRectZero.readValue()) {
    init {
        layer.addSublayer(playerLayer)
        userInteractionEnabled = false
    }

    override fun layoutSubviews() {
        super.layoutSubviews()
        CATransaction.begin()
        CATransaction.setDisableActions(true)
        playerLayer.frame = bounds
        CATransaction.commit()
    }
}

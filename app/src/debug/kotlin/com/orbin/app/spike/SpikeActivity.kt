package com.orbin.app.spike

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import coil3.ImageLoader
import com.orbin.media.video.InlineLoop
import com.orbin.provider.api.ProviderRegistry
import com.orbin.ui.spike.SpikeApp
import com.orbin.ui.spike.SpikeHost
import com.orbin.ui.spike.SpikeMetrics
import com.orbin.ui.spike.SpikeState
import com.orbin.ui.spike.SpikeVideo
import com.orbin.ui.spike.spikeLiveSource
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * The redesign spike on Android, in debug builds only. It uses the app's own image loader and
 * providers (so the same OkHttp client and encrypted DNS) and the app's pooled inline video.
 */
@AndroidEntryPoint
class SpikeActivity : ComponentActivity() {
    @Inject lateinit var providers: ProviderRegistry

    @Inject lateinit var imageLoader: ImageLoader

    // Before onCreate, so the open-to-frame times include the activity's own start-up.
    private val metrics = SpikeMetrics()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val host =
            SpikeHost(
                platform = "Android ${android.os.Build.VERSION.RELEASE}, ${android.os.Build.MODEL}",
                imageLoader = imageLoader,
                video = InlineLoopVideo,
                liveSource = spikeLiveSource(providers.all()),
                metrics = metrics,
            )
        val state = SpikeState(host.liveSource)
        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    if (!state.back()) finish()
                }
            },
        )
        setContent { SpikeApp(host = host, state = state, onClose = ::finish) }
    }
}

/**
 * The app's inline loop. It prepares only while active, so it never reports [onReady] and the
 * report shows no preparation split on Android.
 */
private object InlineLoopVideo : SpikeVideo {
    @Composable
    override fun Content(
        url: String,
        active: Boolean,
        onReady: () -> Unit,
        onFirstFrame: () -> Unit,
        modifier: Modifier,
    ) {
        InlineLoop(url = url, modifier = modifier, active = active, onFirstFrame = onFirstFrame)
    }
}

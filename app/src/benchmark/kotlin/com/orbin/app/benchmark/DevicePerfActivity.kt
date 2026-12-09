package com.orbin.app.benchmark

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import com.orbin.media.video.VideoFirstFrameTrace
import com.orbin.media.video.VideoPlayer
import com.orbin.ui.theme.OrbinTheme
import com.orbin.ui.tokens.AppearancePreference
import org.json.JSONObject
import java.io.File

/**
 * Offline device-perf journeys. Compiled only into the benchmark variants. The production launcher
 * is unchanged. Clips are read from the app's media directory; nothing is fetched.
 *
 * The feed and the long thread are drawn by [DevicePerfFeedScreen] and [DevicePerfThreadScreen].
 */
class DevicePerfActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val journey = intent.getStringExtra(JOURNEY_EXTRA) ?: JOURNEY_FEED
        val root = devicePerfRoot(this)
        val manifest = loadDevicePerfManifest(root)
        if (manifest == null || !manifest.clipsPresent(root)) {
            setContent { PerfTheme { MissingFixture(journey) } }
            return
        }
        setContent {
            PerfTheme {
                when (journey) {
                    JOURNEY_IMMERSIVE -> ImmersiveJourney(manifest, root)
                    JOURNEY_THREAD -> ThreadJourney(root, manifest.threadVideo, manifest.threadReplies)
                    else -> FeedJourney(manifest, root)
                }
            }
        }
    }

    companion object {
        const val JOURNEY_EXTRA = "devicePerfJourney"
        const val JOURNEY_FEED = "feed"
        const val JOURNEY_IMMERSIVE = "immersive"
        const val JOURNEY_THREAD = "thread"
        const val STATUS_TAG = "device-perf-status"
    }
}

@Composable
private fun PerfTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = darkColorScheme()) {
        OrbinTheme(preference = AppearancePreference.Dark, content = content)
    }
}

@Suppress("DEPRECATION")
internal fun devicePerfRoot(context: Context): File {
    val media = context.externalMediaDirs.firstOrNull()
    return File(media ?: context.filesDir, "device-perf")
}

internal data class DevicePerfManifest(
    val items: List<DevicePerfItem>,
    val threadReplies: Int,
    val threadVideo: String,
)

internal data class DevicePerfItem(
    val id: String,
    val title: String,
    val file: String,
)

internal fun loadDevicePerfManifest(root: File): DevicePerfManifest? {
    val file = File(root, "feed.json")
    if (!file.isFile) return null
    val json = JSONObject(file.readText())
    val itemsJson = json.getJSONArray("items")
    val items =
        List(itemsJson.length()) { index ->
            val item = itemsJson.getJSONObject(index)
            DevicePerfItem(item.getString("id"), item.getString("title"), item.getString("file"))
        }
    return DevicePerfManifest(items, json.getInt("threadReplies"), json.getString("threadVideo"))
}

private fun DevicePerfManifest.clipsPresent(root: File): Boolean =
    items.all { item -> File(root, "clips/${item.file}").isFile } &&
        File(root, "clips/$threadVideo").isFile

private fun DevicePerfItem.clipUri(root: File): String = File(root, "clips/$file").toURI().toString()

@Composable
private fun MissingFixture(journey: String) {
    StatusFrame("journey=$journey;ready=false;error=missing-clips") { Box(Modifier.fillMaxSize()) }
}

@Composable
private fun FeedJourney(
    manifest: DevicePerfManifest,
    root: File,
) {
    StatusFrame("journey=feed;ready=true;players=${VideoFirstFrameTrace.playerCount()}") {
        DevicePerfFeedScreen(
            items = manifest.items,
            clipUrl = { item -> item.clipUri(root) },
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
private fun ImmersiveJourney(
    manifest: DevicePerfManifest,
    root: File,
) {
    val pager = rememberPagerState(pageCount = { manifest.items.size + 1 })
    val page = pager.settledPage
    val nextId = manifest.items.getOrNull(page)?.id
    val nextPrepared = nextId == null || VideoFirstFrameTrace.isPrepared(nextId)
    val players = VideoFirstFrameTrace.playerCount()
    StatusFrame(
        "journey=immersive;page=$page;nextPrepared=$nextPrepared;players=$players;ready=true",
    ) {
        VerticalPager(
            state = pager,
            beyondViewportPageCount = 1,
            modifier = Modifier.fillMaxSize().testTag(PAGER_TAG),
        ) { index ->
            if (index == 0) {
                Box(Modifier.fillMaxSize())
            } else {
                val item = manifest.items[index - 1]
                VideoPlayer(
                    url = item.clipUri(root),
                    modifier = Modifier.fillMaxSize(),
                    autoPlay = true,
                    muted = true,
                    active = pager.settledPage == index,
                    loop = true,
                    feedMode = true,
                    perfClipId = item.id,
                )
            }
        }
    }
}

@Composable
private fun ThreadJourney(
    root: File,
    videoFile: String,
    replies: Int,
) {
    val listState = rememberLazyListState()
    val video = File(root, "clips/$videoFile").toURI().toString()
    val shown =
        listState.layoutInfo.visibleItemsInfo
            .lastOrNull()
            ?.index ?: 0
    val players = VideoFirstFrameTrace.playerCount()
    StatusFrame("journey=thread;threadIndex=$shown;players=$players;ready=true") {
        DevicePerfThreadScreen(
            replies = replies,
            videoUrl = video,
            listState = listState,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun StatusFrame(
    status: String,
    content: @Composable () -> Unit,
) {
    Box(
        Modifier
            .fillMaxSize()
            .testTag(DevicePerfActivity.STATUS_TAG)
            .semantics {
                testTagsAsResourceId = true
                contentDescription = status
            },
    ) {
        content()
    }
}

private const val PAGER_TAG = "device-perf-pager"

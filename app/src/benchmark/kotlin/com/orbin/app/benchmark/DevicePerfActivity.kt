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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.lifecycle.lifecycleScope
import com.orbin.core.model.BoardId
import com.orbin.core.model.MediaAttachment
import com.orbin.core.model.MediaType
import com.orbin.core.model.PostComment
import com.orbin.core.model.PostId
import com.orbin.core.model.PostNode
import com.orbin.core.model.PosterInfo
import com.orbin.core.model.ProviderId
import com.orbin.core.model.ThreadId
import com.orbin.core.model.ThreadKey
import com.orbin.core.model.ThreadStats
import com.orbin.core.reader.ReaderPostComment
import com.orbin.core.reader.ThreadPresentationIndex
import com.orbin.core.reader.preparePresentation
import com.orbin.media.video.VideoFirstFrameTrace
import com.orbin.media.video.VideoPlayer
import com.orbin.uinext.components.FeedRow
import com.orbin.uinext.components.NextTheme
import com.orbin.uinext.screens.CatalogMode
import com.orbin.uinext.screens.FeedScreen
import com.orbin.uinext.screens.FeedScreenActions
import com.orbin.uinext.screens.FeedScreenState
import com.orbin.uinext.screens.ThreadScreen
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toPersistentList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import com.orbin.core.model.Post as ModelPost
import com.orbin.core.model.Thread as ModelThread

/**
 * Offline device-perf journeys. Compiled only into the benchmark variants. The production launcher
 * is unchanged. Clips are read from the app's media directory; nothing is fetched.
 */
class DevicePerfActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val journey = intent.getStringExtra(JOURNEY_EXTRA) ?: JOURNEY_FEED
        val root = devicePerfRoot(this)
        val manifest = loadDevicePerfManifest(root)
        if (manifest == null || !manifest.clipsPresent(root)) {
            setContent { NextTheme(darkTheme = true) { MissingFixture(journey) } }
            return
        }
        lifecycleScope.launch {
            val thread =
                if (journey == JOURNEY_THREAD) {
                    withContext(Dispatchers.Default) { manifest.longThread(root) }
                } else {
                    null
                }
            setContent {
                NextTheme(darkTheme = true) {
                    when (journey) {
                        JOURNEY_IMMERSIVE -> ImmersiveJourney(manifest, root)
                        JOURNEY_THREAD -> ThreadJourney(thread!!, root, manifest.threadVideo)
                        else -> FeedJourney(manifest)
                    }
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

private suspend fun DevicePerfManifest.longThread(root: File): ThreadPresentationIndex {
    val key = ThreadKey(ProviderId("device-perf"), BoardId("perf"), ThreadId(1))
    val video = File(root, "clips/$threadVideo").toURI().toString()
    val posts =
        List(threadReplies + 1) { index ->
            ModelPost(
                id = PostId(index + 1L),
                board = key.board,
                threadId = key.thread,
                isOriginalPost = index == 0,
                subject = if (index == 0) "Device perf thread" else null,
                poster = PosterInfo(name = "Perf ${index + 1}"),
                createdAtMillis = FIXTURE_TIME_MILLIS,
                comment =
                    PostComment(
                        raw = "",
                        nodes = persistentListOf(PostNode.Text("Device perf reply ${index + 1}.")),
                    ),
                attachments =
                    if (index == 0) {
                        persistentListOf(
                            MediaAttachment(
                                id = "perf-video",
                                originalFileName = threadVideo,
                                extension = "mp4",
                                type = MediaType.VIDEO,
                                sourceUrl = video,
                                thumbnailUrl = video,
                                width = CLIP_WIDTH,
                                height = CLIP_HEIGHT,
                            ),
                        )
                    } else {
                        persistentListOf()
                    },
            )
        }
    return ModelThread(
        key = key,
        originalPost = posts.first(),
        replies = posts.drop(1).toPersistentList(),
        stats = ThreadStats(replyCount = threadReplies, imageCount = 1),
    ).preparePresentation(nowMillis = FIXTURE_TIME_MILLIS)
}

@Composable
private fun MissingFixture(journey: String) {
    StatusFrame("journey=$journey;ready=false;error=missing-clips") { Box(Modifier.fillMaxSize()) }
}

@Composable
private fun FeedJourney(manifest: DevicePerfManifest) {
    val rows =
        manifest.items.mapIndexed { index, item ->
            FeedRow(
                id = item.id,
                subject = item.title,
                board = "/perf/",
                activity = "now",
                replies = index,
                media = 1,
                excerpt = "Device perf fixture",
                site = "Device perf",
                hasPreview = true,
            )
        }
    StatusFrame("journey=feed;ready=true;players=${VideoFirstFrameTrace.playerCount()}") {
        FeedScreen(
            state = FeedScreenState(rows = rows, mode = CatalogMode.CARD, wideWindow = false),
            actions = FeedScreenActions(),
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
    thread: ThreadPresentationIndex,
    root: File,
    videoFile: String,
) {
    val listState = rememberLazyListState()
    val video = remember(videoFile) { File(root, "clips/$videoFile").toURI().toString() }
    val shown = listState.firstVisibleItemIndex
    val players = VideoFirstFrameTrace.playerCount()
    StatusFrame("journey=thread;threadIndex=$shown;players=$players;ready=true") {
        ThreadScreen(
            subject = "Device perf thread",
            board = "/perf/",
            posts = thread.rowModels,
            listState = listState,
            media = { row, modifier ->
                val attachment =
                    thread.rowsById[row.id]
                        ?.post
                        ?.attachments
                        ?.firstOrNull()
                if (attachment?.type == MediaType.VIDEO) {
                    VideoPlayer(
                        url = video,
                        modifier = modifier,
                        autoPlay = true,
                        muted = true,
                        active = true,
                        loop = true,
                        feedMode = true,
                        perfClipId = "thread-video",
                    )
                } else {
                    Box(modifier)
                }
            },
            body = { post -> ReaderPostComment(thread.rowsById.getValue(post.id)) },
            statusText = "${thread.rows.size} posts",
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
private const val FIXTURE_TIME_MILLIS = 1_700_000_000_000L
private const val CLIP_WIDTH = 1920
private const val CLIP_HEIGHT = 1080

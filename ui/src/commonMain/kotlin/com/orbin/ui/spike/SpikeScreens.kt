package com.orbin.ui.spike

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.orbin.ui.design.Orbin
import com.orbin.ui.design.OrbinSpace
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged

private const val THREAD_MEMORY_INTERVAL_MS = 1_000L
private val POST_MEDIA_HEIGHT = 240.dp

@Composable
internal fun FeedScreen(
    state: SpikeState,
    host: SpikeHost,
) {
    val load by rememberLoad(state.source) { state.catalog() }
    LoadView(load) { threads ->
        LaunchedEffect(threads) {
            withFrameNanos { }
            host.metrics.contentReady()
        }
        val list = rememberLazyListState()
        RecordFrames(host.metrics.frames(SpikeScenario.FEED), list.isScrollInProgress)
        LazyColumn(
            state = list,
            contentPadding = PaddingValues(OrbinSpace.gutter),
            verticalArrangement = Arrangement.spacedBy(OrbinSpace.gap),
            modifier = Modifier.fillMaxSize(),
        ) {
            items(threads, key = { it.id }, contentType = { if (it.media == null) 0 else 1 }) { thread ->
                ThreadCard(thread, host) { state.open(SpikeScreen.Thread(thread.id, thread.title)) }
            }
        }
    }
}

@Composable
private fun ThreadCard(
    thread: SpikeThread,
    host: SpikeHost,
    onOpen: () -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(OrbinSpace.radius))
                .background(Orbin.colors.surface)
                .clickable(onClick = onOpen)
                .padding(OrbinSpace.gutter),
        verticalArrangement = Arrangement.spacedBy(OrbinSpace.tight),
    ) {
        SpikeText(thread.title, Orbin.type.rowTitle, maxLines = 2)
        thread.media?.let { media ->
            SpikeImage(
                media = media,
                loader = host.imageLoader,
                contentScale = ContentScale.Crop,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(media.listRatio)
                        .clip(RoundedCornerShape(OrbinSpace.radius)),
            )
        }
        if (thread.excerpt.isNotBlank()) SpikeText(thread.excerpt, Orbin.type.body, maxLines = 3)
        SpikeText("${thread.replies} replies · ${thread.files} files", Orbin.type.meta, muted = true)
    }
}

@Composable
internal fun ThreadScreen(
    screen: SpikeScreen.Thread,
    state: SpikeState,
    host: SpikeHost,
) {
    val load by rememberLoad(screen.id) { state.posts(screen.id) }
    LaunchedEffect(screen.id) {
        while (true) {
            host.metrics.threadMemory(readMemory())
            delay(THREAD_MEMORY_INTERVAL_MS)
        }
    }
    LoadView(load) { posts ->
        val media = remember(posts) { posts.mapNotNull { it.media }.toImmutableList() }
        val list = rememberLazyListState()
        RecordFrames(host.metrics.frames(SpikeScenario.THREAD), list.isScrollInProgress)
        LazyColumn(
            state = list,
            contentPadding = PaddingValues(OrbinSpace.gutter),
            verticalArrangement = Arrangement.spacedBy(OrbinSpace.gap),
            modifier = Modifier.fillMaxSize(),
        ) {
            items(posts, key = { it.id }, contentType = { if (it.media == null) 0 else 1 }) { post ->
                PostRow(post, host) { opened ->
                    state.open(SpikeScreen.Viewer(media, media.indexOf(opened).coerceAtLeast(0)))
                }
            }
        }
    }
}

@Composable
private fun PostRow(
    post: SpikePost,
    host: SpikeHost,
    onOpenMedia: (SpikeMedia) -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(OrbinSpace.radius))
                .background(if (post.isOriginal) Orbin.colors.surfaceRaised else Orbin.colors.surface)
                .padding(OrbinSpace.gutter),
        verticalArrangement = Arrangement.spacedBy(OrbinSpace.tight),
    ) {
        SpikeText("${post.name} · No.${post.id}", Orbin.type.meta, muted = true)
        post.media?.let { media ->
            SpikeImage(
                media = media,
                loader = host.imageLoader,
                contentScale = ContentScale.Crop,
                modifier =
                    Modifier
                        .heightIn(max = POST_MEDIA_HEIGHT)
                        .aspectRatio(media.listRatio, matchHeightConstraintsFirst = true)
                        .clip(RoundedCornerShape(OrbinSpace.radius))
                        .clickable { onOpenMedia(media) },
            )
        }
        if (post.text.isNotBlank()) SpikeText(post.text, Orbin.type.body)
    }
}

/**
 * Pages composed, and so prepared, on each side of the one on screen. Two, so a quick second
 * swipe still lands on a prepared video.
 */
private const val PREPARE_AHEAD = 2

/**
 * A file on a settled page: its video plays over its thumbnail, anything else shows full size.
 * With [prepareVideo] off, a video shows only its thumbnail and nothing is prepared for it.
 */
@Composable
private fun MediaPage(
    media: SpikeMedia,
    active: Boolean,
    host: SpikeHost,
    prepareVideo: Boolean = true,
) {
    Box(modifier = Modifier.fillMaxSize().background(Orbin.colors.ground), contentAlignment = Alignment.Center) {
        SpikeImage(
            media = media,
            loader = host.imageLoader,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize(),
            full = true,
        )
        if (media.isVideo && prepareVideo) {
            host.video.Content(
                url = media.url,
                active = active,
                onReady = { host.metrics.videoReady(media.id) },
                onFirstFrame = { host.metrics.videoFirstFrame(media.id) },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/** Times the settled page's video and reads memory after each swipe. */
@Composable
private fun TrackSwipes(
    key: Any,
    host: SpikeHost,
    settled: () -> SpikeMedia?,
) {
    LaunchedEffect(key) {
        snapshotFlow(settled).distinctUntilChanged().collect { media ->
            host.metrics.swipeSettled(media?.id?.takeIf { media.isVideo })
            host.metrics.swipeMemory(readMemory())
        }
    }
}

@Composable
internal fun ViewerScreen(
    screen: SpikeScreen.Viewer,
    host: SpikeHost,
) {
    val pager = rememberPagerState(initialPage = screen.start) { screen.media.size }
    RecordFrames(host.metrics.frames(SpikeScenario.VIEWER), pager.isScrollInProgress)
    TrackSwipes(pager, host) { screen.media.getOrNull(pager.settledPage) }
    HorizontalPager(
        state = pager,
        beyondViewportPageCount = PREPARE_AHEAD,
        key = { screen.media[it].id },
        modifier = Modifier.fillMaxSize(),
    ) { page ->
        MediaPage(screen.media[page], active = page == pager.settledPage, host = host)
    }
}

/**
 * Threads one after another, each a full screen; a thread's own files swipe sideways. The first
 * file comes from the catalog, so a page draws at once and the rest arrive with the thread.
 */
@Composable
internal fun ImmersiveScreen(
    state: SpikeState,
    host: SpikeHost,
) {
    val load by rememberLoad(state.source) { state.catalog().filter { it.media != null }.toImmutableList() }
    LoadView(load) { threads ->
        val files = remember(threads) { mutableStateMapOf<Long, ImmutableList<SpikeMedia>>() }
        val settledFile = remember(threads) { mutableStateMapOf<Long, Int>() }
        val pager = rememberPagerState { threads.size }

        fun filesOf(thread: SpikeThread) = files[thread.id] ?: persistentListOf(checkNotNull(thread.media))
        RecordFrames(host.metrics.frames(SpikeScenario.IMMERSIVE), pager.isScrollInProgress)
        TrackSwipes(pager, host) {
            threads.getOrNull(pager.settledPage)?.let { thread ->
                filesOf(thread).getOrNull(settledFile[thread.id] ?: 0)
            }
        }
        VerticalPager(
            state = pager,
            beyondViewportPageCount = PREPARE_AHEAD,
            key = { threads[it].id },
            modifier = Modifier.fillMaxSize(),
        ) { page ->
            val thread = threads[page]
            LaunchedEffect(thread.id) {
                runCatching { state.posts(thread.id) }.onSuccess { posts ->
                    val loaded = posts.mapNotNull { it.media }
                    if (loaded.isNotEmpty()) files[thread.id] = loaded.toImmutableList()
                }
            }
            ImmersivePage(
                thread = thread,
                files = filesOf(thread),
                onScreen = page == pager.settledPage,
                host = host,
                onSettledFile = { settledFile[thread.id] = it },
                scrolling = { pager.isScrollInProgress },
            )
        }
    }
}

@Composable
private fun ImmersivePage(
    thread: SpikeThread,
    files: ImmutableList<SpikeMedia>,
    onScreen: Boolean,
    host: SpikeHost,
    onSettledFile: (Int) -> Unit,
    scrolling: () -> Boolean,
) {
    val pager: PagerState = rememberPagerState { files.size }
    LaunchedEffect(pager) { snapshotFlow { pager.settledPage }.collect(onSettledFile) }
    // Sideways swipes count toward the same scenario as vertical ones.
    RecordFrames(host.metrics.frames(SpikeScenario.IMMERSIVE), pager.isScrollInProgress && !scrolling())
    Box(modifier = Modifier.fillMaxSize()) {
        HorizontalPager(
            state = pager,
            // Only the thread on screen composes its neighbouring files and prepares video; the
            // threads around it show just a thumbnail, so few players and conversions exist.
            beyondViewportPageCount = if (onScreen) PREPARE_AHEAD else 0,
            key = { files[it].id },
            modifier = Modifier.fillMaxSize(),
        ) { file ->
            MediaPage(
                files[file],
                active = onScreen && file == pager.settledPage,
                host = host,
                prepareVideo = onScreen,
            )
        }
        Column(
            modifier =
                Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .background(Orbin.colors.scrim)
                    .padding(OrbinSpace.gutter),
        ) {
            SpikeText(thread.title, Orbin.type.rowTitle, maxLines = 2)
            SpikeText(
                "${pager.currentPage + 1} of ${files.size} · ${thread.replies} replies",
                Orbin.type.meta,
                muted = true,
            )
        }
    }
}

@Composable
internal fun MenuScreen(
    state: SpikeState,
    host: SpikeHost,
) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(OrbinSpace.gutter),
        verticalArrangement = Arrangement.spacedBy(OrbinSpace.tight),
    ) {
        SpikeText("Reading ${state.source.label}", Orbin.type.meta, muted = true)
        if (state.hasLive) {
            SpikeButton("Use the live board") { state.useLive(true) }
            SpikeButton("Use bundled fixtures") { state.useLive(false) }
        }
        SpikeButton("Immersive scroll") { state.open(SpikeScreen.Immersive) }
        SpikeButton("Results") { state.open(SpikeScreen.Report) }
        SpikeText(SPIKE_STEPS, Orbin.type.body, muted = true)
        SpikeText("Platform: ${host.platform}", Orbin.type.meta, muted = true)
    }
}

@Composable
internal fun ReportScreen(host: SpikeHost) {
    val hz = rememberRefreshHz()
    val text = remember(hz) { host.metrics.report(host.platform, hz).asText() }
    SelectionContainer {
        SpikeText(
            text = text,
            style = Orbin.type.body,
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(OrbinSpace.gutter),
        )
    }
}

@Composable
private fun <T> LoadView(
    load: Load<T>,
    content: @Composable (T) -> Unit,
) {
    when (load) {
        Load.Loading ->
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                SpikeText("Loading…", Orbin.type.body, muted = true)
            }
        is Load.Failed ->
            Box(Modifier.fillMaxSize().padding(OrbinSpace.gutter), contentAlignment = Alignment.Center) {
                SpikeText("Could not load: ${load.message}. Menu has the bundled fixtures.", Orbin.type.body)
            }
        is Load.Loaded -> content(load.value)
    }
}

/** The run a tester follows; the same steps are in the PR. */
internal const val SPIKE_STEPS =
    "1. Scroll the feed top to bottom and back, quickly, three times.\n" +
        "2. Open the longest thread you can find and scroll it end to end.\n" +
        "3. Open a video in it and swipe through every file.\n" +
        "4. Open Immersive scroll and swipe 100 times, up and sideways.\n" +
        "5. Open Results, select all of it and send it."

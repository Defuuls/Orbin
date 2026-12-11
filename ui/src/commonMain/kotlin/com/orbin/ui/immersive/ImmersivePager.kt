package com.orbin.ui.immersive

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import com.orbin.presentation.feed.FeedPost
import com.orbin.presentation.feed.immersiveFiles
import com.orbin.presentation.immersive.IMMERSIVE_MIN_SCALE
import com.orbin.presentation.immersive.ImmersiveContent
import com.orbin.presentation.immersive.ImmersiveIntent
import com.orbin.presentation.immersive.ImmersivePlayback
import com.orbin.ui.media.MediaRenderer
import com.orbin.ui.tokens.OrbinMotion

private const val NEIGHBOR_PAGES = 1

@Composable
internal fun ImmersivePager(
    content: ImmersiveContent,
    onIntent: (ImmersiveIntent) -> Unit,
    renderer: MediaRenderer,
    player: @Composable (ImmersivePlayback) -> Unit,
    modifier: Modifier = Modifier,
) {
    val vertical =
        rememberPagerState(initialPage = content.index.coerceIn(0, content.posts.lastIndex)) {
            content.posts.size
        }
    LaunchedEffect(content.index) {
        if (vertical.currentPage == content.index) return@LaunchedEffect
        if (content.reduceMotion) {
            vertical.scrollToPage(content.index)
        } else {
            vertical.animateScrollToPage(content.index)
        }
    }
    LaunchedEffect(vertical.settledPage) {
        if (vertical.settledPage != content.index) onIntent(ImmersiveIntent.ShowThread(vertical.settledPage))
    }
    VerticalPager(
        state = vertical,
        modifier = modifier,
        beyondViewportPageCount = NEIGHBOR_PAGES,
        userScrollEnabled = content.scale <= IMMERSIVE_MIN_SCALE && !content.menuOpen,
        flingBehavior = pagerFling(vertical, content.reduceMotion),
        key = { content.posts[it].id },
    ) { page ->
        val post = content.posts[page]
        ThreadFiles(post, content, onIntent, renderer, player, Modifier.fillMaxSize())
    }
}

@Composable
private fun ThreadFiles(
    post: FeedPost,
    content: ImmersiveContent,
    onIntent: (ImmersiveIntent) -> Unit,
    renderer: MediaRenderer,
    player: @Composable (ImmersivePlayback) -> Unit,
    modifier: Modifier,
) {
    val files = post.immersiveFiles()
    val current = post.id == content.post?.id
    if (files.isEmpty()) {
        ImmersivePage(post, null, content, onIntent, renderer, player, modifier)
        return
    }
    val start = if (current) content.fileIndex.coerceIn(0, files.lastIndex) else 0
    val horizontal = rememberPagerState(initialPage = start) { files.size }
    if (current) {
        LaunchedEffect(content.fileIndex) {
            if (horizontal.currentPage == content.fileIndex) return@LaunchedEffect
            if (content.reduceMotion) {
                horizontal.scrollToPage(content.fileIndex)
            } else {
                horizontal.animateScrollToPage(content.fileIndex)
            }
        }
        LaunchedEffect(horizontal.settledPage) {
            if (horizontal.settledPage != content.fileIndex) {
                onIntent(ImmersiveIntent.ShowFile(horizontal.settledPage))
            }
        }
    }
    HorizontalPager(
        state = horizontal,
        modifier = modifier,
        beyondViewportPageCount = NEIGHBOR_PAGES,
        userScrollEnabled = current && content.scale <= IMMERSIVE_MIN_SCALE && !content.menuOpen,
        flingBehavior = pagerFling(horizontal, content.reduceMotion),
        key = { files[it].id },
    ) { page ->
        Box(Modifier.fillMaxSize()) {
            ImmersivePage(post, files[page], content, onIntent, renderer, player, Modifier.fillMaxSize())
        }
    }
}

@Composable
private fun pagerFling(
    state: PagerState,
    reduceMotion: Boolean,
) = PagerDefaults.flingBehavior(
    state = state,
    snapAnimationSpec =
        if (reduceMotion) {
            tween(durationMillis = OrbinMotion.STANDARD, easing = LinearEasing)
        } else {
            spring()
        },
)

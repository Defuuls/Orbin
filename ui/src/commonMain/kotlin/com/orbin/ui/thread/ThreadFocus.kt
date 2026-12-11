package com.orbin.ui.thread

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.orbin.presentation.thread.ThreadContent
import com.orbin.presentation.thread.ThreadIntent
import com.orbin.presentation.thread.ThreadPane

/**
 * Scrolls to a post the host asked for, then to the post that owns a viewer page.
 * The post request wins until the host says it has been used.
 */
@Composable
internal fun ThreadFocus(
    content: ThreadContent,
    onIntent: (ThreadIntent) -> Unit,
    initialPostId: Long?,
    onInitialPostConsumed: () -> Unit,
    mediaScrollIndex: Int?,
    onMediaScrollConsumed: () -> Unit,
) {
    val loaded = content.posts.isNotEmpty() || content.files.isNotEmpty()
    LaunchedEffect(initialPostId, loaded, content.pane) {
        val id = initialPostId ?: return@LaunchedEffect
        if (!loaded) return@LaunchedEffect
        if (content.pane != ThreadPane.Posts) {
            onIntent(ThreadIntent.SetPane(ThreadPane.Posts))
            return@LaunchedEffect
        }
        onIntent(ThreadIntent.JumpTo(id))
        onInitialPostConsumed()
    }
    LaunchedEffect(mediaScrollIndex, initialPostId, loaded, content.pane) {
        val index = mediaScrollIndex ?: return@LaunchedEffect
        if (initialPostId != null || !loaded) return@LaunchedEffect
        val post = content.files.firstOrNull { it.viewerIndex == index }?.postId ?: return@LaunchedEffect
        if (content.pane != ThreadPane.Posts) {
            onIntent(ThreadIntent.SetPane(ThreadPane.Posts))
            return@LaunchedEffect
        }
        onIntent(ThreadIntent.JumpTo(post))
        onMediaScrollConsumed()
    }
}

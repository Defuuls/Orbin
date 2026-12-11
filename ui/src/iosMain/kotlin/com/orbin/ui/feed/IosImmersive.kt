package com.orbin.ui.feed

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.orbin.presentation.feed.FeedIntent
import com.orbin.presentation.feed.FeedMedia
import com.orbin.presentation.feed.FeedPost
import com.orbin.presentation.immersive.ImmersiveEffect
import com.orbin.presentation.immersive.ImmersiveIntent
import com.orbin.presentation.immersive.ImmersiveViewModel
import com.orbin.ui.immersive.ImmersiveScreen
import com.orbin.ui.theme.LocalReduceMotion
import com.orbin.ui.theme.OrbinTheme

/**
 * The shared immersive pager inside the posts tab. Video stays a still and a play badge.
 * Tapping the badge calls [onPlay], which opens the existing player.
 */
@Composable
internal fun IosImmersivePager(
    posts: List<FeedPost>,
    startId: String?,
    onClose: () -> Unit,
    onOpen: (String, String, String, String) -> Unit,
    onPlay: (String, String, String, String) -> Unit,
    onFeed: (FeedIntent) -> Unit,
    onShare: (String, String?) -> Unit,
    onSaveFile: (FeedPost, FeedMedia) -> Unit,
) {
    val reduceMotion = LocalReduceMotion.current
    val model =
        remember {
            ImmersiveViewModel(
                posts = posts,
                reduceMotion = reduceMotion,
                startId = startId,
            )
        }
    LaunchedEffect(posts) { model.onIntent(ImmersiveIntent.ReplacePosts(posts)) }
    LaunchedEffect(reduceMotion) { model.onIntent(ImmersiveIntent.SetReduceMotion(reduceMotion)) }
    LaunchedEffect(model) {
        model.effects.collect { effect ->
            effect.deliver(onOpen, onPlay, onFeed, onShare, onSaveFile, onClose)
        }
    }
    val state by model.state.collectAsState()
    OrbinTheme(immersive = true, reduceMotion = reduceMotion) {
        ImmersiveScreen(state = state, onIntent = model::onIntent)
    }
}

private fun ImmersiveEffect.deliver(
    onOpen: (String, String, String, String) -> Unit,
    onPlay: (String, String, String, String) -> Unit,
    onFeed: (FeedIntent) -> Unit,
    onShare: (String, String?) -> Unit,
    onSaveFile: (FeedPost, FeedMedia) -> Unit,
    onClose: () -> Unit,
) {
    when (this) {
        is ImmersiveEffect.OpenThread ->
            onOpen(
                post.key.provider.value,
                post.key.board.value,
                post.key.thread.value
                    .toString(),
                post.title,
            )
        is ImmersiveEffect.Play ->
            onPlay(
                post.key.provider.value,
                post.key.board.value,
                post.key.thread.value
                    .toString(),
                file.sourceUrl,
            )
        is ImmersiveEffect.Watch -> onFeed(FeedIntent.SetWatched(post.id, watched))
        is ImmersiveEffect.Save -> onFeed(FeedIntent.SetSaved(post.id, saved))
        is ImmersiveEffect.Hide -> onFeed(FeedIntent.HidePost(post.id))
        is ImmersiveEffect.Share -> onShare(text, url)
        is ImmersiveEffect.SaveFile -> onSaveFile(post, file)
        ImmersiveEffect.Close -> onClose()
    }
}

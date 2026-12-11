package com.orbin.app.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.orbin.core.model.CardAutoplayMode
import com.orbin.core.model.MediaAttachment
import com.orbin.presentation.feed.FeedIntent
import com.orbin.presentation.feed.FeedMedia
import com.orbin.presentation.feed.FeedPost
import com.orbin.presentation.feed.FeedReader
import com.orbin.presentation.immersive.ImmersiveEffect
import com.orbin.presentation.immersive.ImmersiveIntent
import com.orbin.presentation.immersive.ImmersiveViewModel
import com.orbin.ui.immersive.ImmersiveScreen
import com.orbin.ui.theme.LocalReduceMotion
import com.orbin.ui.theme.OrbinTheme

/**
 * The shared immersive pager. [com.orbin.presentation.flags.ScreenFlags.IMMERSIVE] stays off,
 * so [FeedDestination] does not call this until that flag is turned on.
 */
@Composable
internal fun ImmersiveDestination(
    posts: List<FeedPost>,
    startId: String?,
    reader: FeedReader,
    onClose: () -> Unit,
    onOpenThread: (provider: String, board: String, thread: Long, title: String) -> Unit,
    onPlay: (provider: String, board: String, thread: Long, attachment: MediaAttachment) -> Unit,
    onFeed: (FeedIntent) -> Unit,
    onShare: (text: String, url: String?) -> Unit = { _, _ -> },
    onSaveFile: (FeedPost, FeedMedia) -> Unit = { _, _ -> },
) {
    val reduceMotion = LocalReduceMotion.current
    val autoplay by reader.cardAutoplay.collectAsStateWithLifecycle(CardAutoplayMode.NEVER)
    val model =
        viewModel {
            ImmersiveViewModel(
                posts = posts,
                autoplay = autoplay,
                reduceMotion = reduceMotion,
                startId = startId,
            )
        }
    LaunchedEffect(posts) { model.onIntent(ImmersiveIntent.ReplacePosts(posts)) }
    LaunchedEffect(autoplay) { model.onIntent(ImmersiveIntent.SetAutoplay(autoplay)) }
    LaunchedEffect(reduceMotion) { model.onIntent(ImmersiveIntent.SetReduceMotion(reduceMotion)) }
    LaunchedEffect(model) {
        model.effects.collect { effect ->
            effect.deliver(onOpenThread, onPlay, onFeed, onShare, onSaveFile, onClose)
        }
    }
    val state by model.state.collectAsStateWithLifecycle()
    OrbinTheme(immersive = true, reduceMotion = reduceMotion) {
        ImmersiveScreen(state = state, onIntent = model::onIntent)
    }
}

private fun ImmersiveEffect.deliver(
    onOpenThread: (String, String, Long, String) -> Unit,
    onPlay: (String, String, Long, MediaAttachment) -> Unit,
    onFeed: (FeedIntent) -> Unit,
    onShare: (String, String?) -> Unit,
    onSaveFile: (FeedPost, FeedMedia) -> Unit,
    onClose: () -> Unit,
) {
    when (this) {
        is ImmersiveEffect.OpenThread ->
            onOpenThread(post.key.provider.value, post.key.board.value, post.key.thread.value, post.title)
        is ImmersiveEffect.Play ->
            onPlay(post.key.provider.value, post.key.board.value, post.key.thread.value, file.toAttachment())
        is ImmersiveEffect.Watch -> onFeed(FeedIntent.SetWatched(post.id, watched))
        is ImmersiveEffect.Save -> onFeed(FeedIntent.SetSaved(post.id, saved))
        is ImmersiveEffect.Hide -> onFeed(FeedIntent.HidePost(post.id))
        is ImmersiveEffect.Share -> onShare(text, url)
        is ImmersiveEffect.SaveFile -> onSaveFile(post, file)
        ImmersiveEffect.Close -> onClose()
    }
}

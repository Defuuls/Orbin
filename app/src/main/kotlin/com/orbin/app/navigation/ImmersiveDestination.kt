package com.orbin.app.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.orbin.core.model.AppSettings
import com.orbin.core.model.CardAutoplayMode
import com.orbin.core.model.MediaAttachment
import com.orbin.platform.SaveResult
import com.orbin.presentation.feed.FeedIntent
import com.orbin.presentation.feed.FeedPost
import com.orbin.presentation.feed.FeedReader
import com.orbin.presentation.immersive.ImmersiveEffect
import com.orbin.presentation.immersive.ImmersiveIntent
import com.orbin.presentation.immersive.ImmersiveViewModel
import com.orbin.ui.immersive.ImmersiveScreen
import com.orbin.ui.theme.LocalReduceMotion
import com.orbin.ui.theme.OrbinTheme
import kotlinx.coroutines.launch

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
    settings: AppSettings,
    saver: DisplayedFileSaver,
    onShare: (text: String, url: String?) -> Unit = { _, _ -> },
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
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val currentSettings by rememberUpdatedState(settings)
    var pendingSave by remember { mutableStateOf<DisplayedSave?>(null) }
    LaunchedEffect(posts) { model.onIntent(ImmersiveIntent.ReplacePosts(posts)) }
    LaunchedEffect(autoplay) { model.onIntent(ImmersiveIntent.SetAutoplay(autoplay)) }
    LaunchedEffect(reduceMotion) { model.onIntent(ImmersiveIntent.SetReduceMotion(reduceMotion)) }
    LaunchedEffect(model) {
        model.effects.collect { effect ->
            if (effect is ImmersiveEffect.SaveFile) {
                val request = effect.file.toDisplayedSave(currentSettings, consented = false)
                // Staging can download the file. Keep Close, Open, and Play moving while it runs.
                scope.launch {
                    when (val result = saver.save(request)) {
                        SaveResult.NeedsConsent -> pendingSave = request
                        else -> context.reportLibrarySave(result)
                    }
                }
            } else {
                effect.deliver(onOpenThread, onPlay, onFeed, onShare, onClose)
            }
        }
    }
    val state by model.state.collectAsStateWithLifecycle()
    OrbinTheme(immersive = true, reduceMotion = reduceMotion) {
        Box(Modifier.fillMaxSize()) {
            ImmersiveScreen(state = state, onIntent = model::onIntent)
            pendingSave?.let { request ->
                PhotosSavePrompt(
                    onConfirm = {
                        pendingSave = null
                        scope.launch {
                            context.reportLibrarySave(saver.save(request.copy(consented = true)))
                        }
                    },
                    onDismiss = { pendingSave = null },
                )
            }
        }
    }
}

private fun ImmersiveEffect.deliver(
    onOpenThread: (String, String, Long, String) -> Unit,
    onPlay: (String, String, Long, MediaAttachment) -> Unit,
    onFeed: (FeedIntent) -> Unit,
    onShare: (String, String?) -> Unit,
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
        is ImmersiveEffect.SaveFile -> error("SaveFile is placed by the immersive host")
        ImmersiveEffect.Close -> onClose()
    }
}

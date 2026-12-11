package com.orbin.app.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.orbin.core.model.AppSettings
import com.orbin.core.model.BoardId
import com.orbin.core.model.MediaAttachment
import com.orbin.core.model.MediaType
import com.orbin.core.model.ProviderId
import com.orbin.presentation.feed.FeedEffect
import com.orbin.presentation.feed.FeedMedia
import com.orbin.presentation.feed.FeedMediaKind
import com.orbin.presentation.feed.FeedReader
import com.orbin.presentation.feed.FeedTarget
import com.orbin.presentation.feed.FeedViewModel
import com.orbin.presentation.flags.ScreenFlags
import com.orbin.presentation.state.ScreenState
import com.orbin.provider.api.ProviderRegistry
import com.orbin.ui.feed.FeedScreen
import com.orbin.ui.theme.OrbinTheme
import kotlinx.coroutines.flow.Flow

/** The shared feed, used only when [com.orbin.presentation.flags.ScreenFlags.FEED] is on. */
@Composable
internal fun FeedDestination(
    target: FeedTarget,
    sites: ProviderRegistry,
    reader: FeedReader,
    onOpenThread: (provider: String, board: String, thread: Long, title: String) -> Unit,
    onPlay: (provider: String, board: String, thread: Long, attachment: MediaAttachment) -> Unit,
    onChooseBoards: () -> Unit,
    settings: Flow<AppSettings>,
    saver: DisplayedFileSaver,
) {
    var immersiveOpen by remember { mutableStateOf(false) }
    val model =
        viewModel(key = target.key()) {
            FeedViewModel(
                sites = sites,
                reader = reader,
                initialTarget = target,
                now = { System.currentTimeMillis() },
            )
        }
    LaunchedEffect(model) {
        model.effects.collect { effect ->
            when (effect) {
                is FeedEffect.Open ->
                    onOpenThread(
                        effect.post.key.provider.value,
                        effect.post.key.board.value,
                        effect.post.key.thread.value,
                        effect.post.title,
                    )
                is FeedEffect.Play ->
                    effect.post.media?.let { media ->
                        onPlay(
                            effect.post.key.provider.value,
                            effect.post.key.board.value,
                            effect.post.key.thread.value,
                            media.toAttachment(),
                        )
                    }
                FeedEffect.ChooseBoards -> onChooseBoards()
                FeedEffect.Immersive -> if (ScreenFlags.IMMERSIVE) immersiveOpen = true
            }
        }
    }
    val state = model.state.collectAsStateWithLifecycle()
    val currentSettings by settings.collectAsStateWithLifecycle(AppSettings.Default)
    OrbinTheme {
        val shown = (state.value as? ScreenState.Content)?.data
        if (ScreenFlags.IMMERSIVE && immersiveOpen && shown != null) {
            ImmersiveDestination(
                posts = shown.posts,
                startId = shown.focusId,
                reader = reader,
                onClose = { immersiveOpen = false },
                onOpenThread = onOpenThread,
                onPlay = onPlay,
                onFeed = model::onIntent,
                settings = currentSettings,
                saver = saver,
            )
        } else {
            FeedScreen(state = state.value, onIntent = model::onIntent)
        }
    }
}

internal fun homeFeedTarget(): FeedTarget = FeedTarget.Home

internal fun boardFeedTarget(
    provider: String,
    board: String,
): FeedTarget = FeedTarget.Board(ProviderId(provider), BoardId(board))

private fun FeedTarget.key(): String =
    when (this) {
        FeedTarget.Home -> "home"
        FeedTarget.Starred -> "starred"
        FeedTarget.All -> "all"
        is FeedTarget.Board -> "${providerId.value}/${boardId.value}"
    }

internal fun FeedMedia.toAttachment(): MediaAttachment =
    MediaAttachment(
        id = id,
        originalFileName = fileName,
        extension = extension,
        type =
            when (kind) {
                FeedMediaKind.Video -> MediaType.VIDEO
                FeedMediaKind.Gif -> MediaType.ANIMATED_IMAGE
                FeedMediaKind.Still -> MediaType.IMAGE
            },
        sourceUrl = sourceUrl,
        thumbnailUrl = thumbnailUrl,
        width = width,
        height = height,
        isSpoiler = spoiler,
        durationMs = durationMs,
    )

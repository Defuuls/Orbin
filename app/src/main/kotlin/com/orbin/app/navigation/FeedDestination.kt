package com.orbin.app.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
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
import com.orbin.provider.api.ProviderRegistry
import com.orbin.ui.feed.FeedScreen
import com.orbin.ui.theme.OrbinTheme

/** The shared feed, used only when [com.orbin.presentation.flags.DestinationFlags.FEED] is on. */
@Composable
internal fun FeedDestination(
    target: FeedTarget,
    sites: ProviderRegistry,
    reader: FeedReader,
    onOpenThread: (provider: String, board: String, thread: Long, title: String) -> Unit,
    onPlay: (provider: String, board: String, thread: Long, attachment: MediaAttachment) -> Unit,
    onChooseBoards: () -> Unit,
) {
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
                FeedEffect.Immersive -> Unit
            }
        }
    }
    val state = model.state.collectAsStateWithLifecycle()
    OrbinTheme {
        FeedScreen(state = state.value, onIntent = model::onIntent)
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

private fun FeedMedia.toAttachment(): MediaAttachment =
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

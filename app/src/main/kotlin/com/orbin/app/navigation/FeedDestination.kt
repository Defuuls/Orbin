package com.orbin.app.navigation

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.orbin.core.model.BoardId
import com.orbin.core.model.MediaAttachment
import com.orbin.core.model.MediaType
import com.orbin.core.model.ProviderId
import com.orbin.domain.repository.BoardPreferencesRepository
import com.orbin.domain.repository.BookmarkRepository
import com.orbin.domain.repository.HistoryRepository
import com.orbin.domain.repository.SavedThreadRepository
import com.orbin.domain.repository.SettingsRepository
import com.orbin.presentation.feed.FeedEffect
import com.orbin.presentation.feed.FeedMedia
import com.orbin.presentation.feed.FeedMediaKind
import com.orbin.presentation.feed.FeedTarget
import com.orbin.presentation.feed.FeedViewModel
import com.orbin.presentation.feed.RepositoryFeedReader
import com.orbin.provider.api.ProviderRegistry
import com.orbin.ui.feed.FeedScreen
import com.orbin.ui.theme.OrbinTheme
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent

/** The shared feed, used only when [com.orbin.presentation.flags.DestinationFlags.FEED] is on. */
@Composable
internal fun FeedDestination(
    target: FeedTarget,
    onOpenThread: (provider: String, board: String, thread: Long, title: String) -> Unit,
    onPlay: (provider: String, board: String, thread: Long, attachment: MediaAttachment) -> Unit,
    onChooseBoards: () -> Unit,
) {
    val graph = rememberFeedGraph()
    val model =
        viewModel(key = target.key()) {
            FeedViewModel(
                sites = graph.providerRegistry(),
                reader =
                    RepositoryFeedReader(
                        preferences = graph.boardPreferencesRepository(),
                        bookmarkRepository = graph.bookmarkRepository(),
                        savedThreads = graph.savedThreadRepository(),
                        settingsRepository = graph.settingsRepository(),
                        historyRepository = graph.historyRepository(),
                    ),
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

@EntryPoint
@InstallIn(SingletonComponent::class)
internal interface FeedDestinationGraph {
    fun providerRegistry(): ProviderRegistry

    fun boardPreferencesRepository(): BoardPreferencesRepository

    fun bookmarkRepository(): BookmarkRepository

    fun savedThreadRepository(): SavedThreadRepository

    fun settingsRepository(): SettingsRepository

    fun historyRepository(): HistoryRepository
}

@Composable
private fun rememberFeedGraph(): FeedDestinationGraph {
    val app = LocalContext.current.applicationContext
    return remember(app) { feedGraph(app) }
}

private fun feedGraph(app: Context): FeedDestinationGraph =
    EntryPointAccessors.fromApplication(app, FeedDestinationGraph::class.java)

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

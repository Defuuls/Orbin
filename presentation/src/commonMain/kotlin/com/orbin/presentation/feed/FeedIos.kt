package com.orbin.presentation.feed

import com.orbin.presentation.flags.ScreenFlags

/** Set by the posts-tab controller. Invoked only while the immersive flag is on. */
var iosImmersiveRequest: (() -> Unit)? = null

/**
 * What the iOS posts tab does with one feed effect.
 * [FeedEffect.Immersive] does not navigate. The posts-tab controller opens the pager itself
 * when [ScreenFlags.IMMERSIVE] is on, by reading [iosImmersiveRequest].
 * While that flag is off the host stays on this feed.
 */
sealed interface IosFeedNavigation {
    data class Open(
        val provider: String,
        val board: String,
        val thread: String,
        val title: String,
    ) : IosFeedNavigation

    data class Play(
        val provider: String,
        val board: String,
        val thread: String,
        val url: String,
    ) : IosFeedNavigation

    data object ChooseBoards : IosFeedNavigation
}

/** The call the iOS host makes for [this], or null when the effect does not navigate. */
fun FeedEffect.iosNavigation(): IosFeedNavigation? =
    when (this) {
        is FeedEffect.Open ->
            IosFeedNavigation.Open(
                provider = post.key.provider.value,
                board = post.key.board.value,
                thread =
                    post.key.thread.value
                        .toString(),
                title = post.title,
            )
        is FeedEffect.Play ->
            post.media?.let { media ->
                IosFeedNavigation.Play(
                    provider = post.key.provider.value,
                    board = post.key.board.value,
                    thread =
                        post.key.thread.value
                            .toString(),
                    url = media.sourceUrl,
                )
            }
        FeedEffect.ChooseBoards -> IosFeedNavigation.ChooseBoards
        FeedEffect.Immersive -> null
    }

/** Opens the shared pager only while its flag is on. The collector is the only reader of feed effects. */
internal fun FeedEffect.openImmersivePager() {
    if (this == FeedEffect.Immersive && ScreenFlags.IMMERSIVE) iosImmersiveRequest?.invoke()
}

/**
 * The only iOS collector. The posts-tab controller calls this, and the host test calls it too,
 * so the test cannot pass with a collector of its own after the controller call is deleted.
 */
suspend fun FeedViewModel.collectIosNavigation(
    onOpen: (String, String, String, String) -> Unit,
    onPlay: (String, String, String, String) -> Unit,
    onChooseBoards: () -> Unit,
) {
    effects.collect { effect ->
        effect.openImmersivePager()
        effect.iosNavigation()?.deliver(onOpen, onPlay, onChooseBoards)
    }
}

/** Invokes the Swift callback for this navigation. A no-op body fails the host test. */
fun IosFeedNavigation.deliver(
    onOpen: (String, String, String, String) -> Unit,
    onPlay: (String, String, String, String) -> Unit,
    onChooseBoards: () -> Unit,
) {
    when (this) {
        is IosFeedNavigation.Open -> onOpen(provider, board, thread, title)
        is IosFeedNavigation.Play -> onPlay(provider, board, thread, url)
        IosFeedNavigation.ChooseBoards -> onChooseBoards()
    }
}

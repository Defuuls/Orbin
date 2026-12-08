package com.orbin.presentation.feed

/**
 * What the iOS posts tab does with one feed effect.
 * [FeedEffect.Immersive] is omitted until the pager exists.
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

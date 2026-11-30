package com.orbin.ios

import com.orbin.core.model.BoardId
import com.orbin.core.model.Bookmark
import com.orbin.core.model.CatalogRequest
import com.orbin.core.model.MediaType
import com.orbin.core.model.ProviderId
import com.orbin.core.model.ThreadId
import com.orbin.core.model.ThreadKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

data class ApolloBoardRecord(
    val id: String,
    val providerId: String,
    val code: String,
    val title: String,
    val siteLabel: String,
    val isFavorite: Boolean,
)

data class ApolloFeedRecord(
    val id: String,
    val providerId: String,
    val boardCode: String,
    val threadId: Long,
    val siteLabel: String,
    val title: String,
    val excerpt: String,
    val timeLabel: String,
    val replyCount: Int,
    val fileCount: Int,
    val isWatched: Boolean,
    val isSaved: Boolean,
)

data class ApolloPostRecord(
    val id: Long,
    val author: String,
    val isOP: Boolean,
    val timeLabel: String,
    val body: String,
    val depth: Int,
    val isUnread: Boolean,
    val mediaUrl: String?,
    val isVideo: Boolean,
)

/**
 * Live iOS bridge connecting SwiftUI/UIKit Apollo views in `iosApp` to `AppGraph` repositories
 * and providers without Compose Multiplatform dependencies.
 */
object ApolloLiveController {
    private var cachedApolloEnabled: Boolean = false
    private var onApolloEnabledChanged: ((Boolean) -> Unit)? = null

    init {
        AppGraph.scope.launch {
            AppGraph.settingsStore.settings.collect { settings ->
                val enabled = settings.usePlatformNativeUi && settings.onboardingCompleted
                val changed = cachedApolloEnabled != enabled
                cachedApolloEnabled = enabled
                if (changed) {
                    onApolloEnabledChanged?.invoke(cachedApolloEnabled)
                }
                ApolloBridge.updateSwipeConfig(
                    shortRight = ApolloSwipeAction.fromCore(settings.apolloSwipeConfig.shortRight),
                    longRight = ApolloSwipeAction.fromCore(settings.apolloSwipeConfig.longRight),
                    shortLeft = ApolloSwipeAction.fromCore(settings.apolloSwipeConfig.shortLeft),
                    longLeft = ApolloSwipeAction.fromCore(settings.apolloSwipeConfig.longLeft),
                )
            }
        }
    }

    fun isApolloEnabled(): Boolean = cachedApolloEnabled

    fun observeApolloEnabled(listener: (Boolean) -> Unit) {
        onApolloEnabledChanged = listener
        listener(cachedApolloEnabled)
    }

    fun setApolloEnabled(enabled: Boolean) {
        val changed = cachedApolloEnabled != enabled
        cachedApolloEnabled = enabled
        if (changed) {
            onApolloEnabledChanged?.invoke(enabled)
        }
        AppGraph.scope.launch {
            AppGraph.settingsStore.setUsePlatformNativeUi(enabled)
        }
    }

    fun saveSwipeConfig(
        shortRight: ApolloSwipeAction,
        longRight: ApolloSwipeAction,
        shortLeft: ApolloSwipeAction,
        longLeft: ApolloSwipeAction,
    ): ApolloSwipeConfig {
        val updated = ApolloBridge.updateSwipeConfig(shortRight, longRight, shortLeft, longLeft)
        AppGraph.scope.launch {
            AppGraph.settingsStore.setApolloSwipeConfig(updated.toCore())
        }
        return updated
    }

    @Suppress("TooGenericExceptionCaught")
    fun loadBoards(onResult: (List<ApolloBoardRecord>) -> Unit) {
        AppGraph.scope.launch {
            val settings = AppGraph.settingsStore.settings.first()
            val result = mutableListOf<ApolloBoardRecord>()
            for (provider in AppGraph.providers) {
                val favorites = AppGraph.boardPreferences.observeFavoriteBoards(provider.metadata.id).first()
                val boards =
                    try {
                        provider.getBoards()
                    } catch (cancel: CancellationException) {
                        throw cancel
                    } catch (_: Exception) {
                        emptyList()
                    }
                boards.filter { apolloShowsBoard(it, settings) }.forEach { board ->
                    result +=
                        ApolloBoardRecord(
                            id = "${provider.metadata.id.value}/${board.id.value}",
                            providerId = provider.metadata.id.value,
                            code = board.id.value,
                            title = board.title,
                            siteLabel = provider.metadata.displayName,
                            isFavorite = board.id in favorites,
                        )
                }
            }
            onResult(result)
        }
    }

    @Suppress("TooGenericExceptionCaught")
    fun loadFeed(
        providerId: String?,
        boardCode: String?,
        onResult: (List<ApolloFeedRecord>) -> Unit,
    ) {
        AppGraph.scope.launch {
            val allBookmarks = AppGraph.bookmarks.observeBookmarks().first()
            val bookmarks = allBookmarks.associateBy { it.key }
            val settings = AppGraph.settingsStore.settings.first()
            val feed = mutableListOf<ApolloFeedRecord>()
            for (provider in AppGraph.providers) {
                val meta = provider.metadata
                if (providerId != null && meta.id.value != providerId) continue
                val followed =
                    if (boardCode != null) {
                        setOf(BoardId(boardCode))
                    } else {
                        AppGraph.boardPreferences.observeSubscribedBoards(meta.id).first()
                    }
                // The board list says which boards are NSFW or filtered; without it, the feed
                // treats every board as NSFW while NSFW content is hidden, as the thread reader does.
                val directory =
                    try {
                        provider.getBoards().associateBy { it.id }
                    } catch (cancel: CancellationException) {
                        throw cancel
                    } catch (_: Exception) {
                        emptyMap()
                    }
                for (boardId in followed.take(MAX_BOARDS_PER_REFRESH)) {
                    val board = directory[boardId]
                    if (settings.nsfwContentHidden && board?.isNsfw != false) continue
                    val threads =
                        try {
                            provider.getCatalog(CatalogRequest(provider = meta.id, board = boardId))
                        } catch (cancel: CancellationException) {
                            throw cancel
                        } catch (_: Exception) {
                            emptyList()
                        }
                    apolloFeedThreads(board, threads, settings).take(MAX_THREADS_PER_BOARD).forEach { thread ->
                        val key = thread.key
                        val bookmark = bookmarks[key]
                        val opPost = thread.originalPost
                        val plain = opPost.comment.plainText()
                        val fallbackTitle = plain.take(TITLE_FALLBACK_CHARS)
                        val excerpt = plain.take(EXCERPT_CHARS)
                        feed +=
                            ApolloFeedRecord(
                                id = "${key.provider.value}/${key.board.value}/${key.thread.value}",
                                providerId = key.provider.value,
                                boardCode = key.board.value,
                                threadId = key.thread.value,
                                siteLabel = meta.displayName,
                                title = opPost.subject ?: fallbackTitle,
                                excerpt = excerpt,
                                timeLabel = "",
                                replyCount = thread.stats.replyCount,
                                fileCount = thread.stats.imageCount,
                                isWatched = bookmark?.isWatched == true,
                                isSaved = bookmark != null,
                            )
                    }
                }
            }
            onResult(feed)
        }
    }

    @Suppress("TooGenericExceptionCaught")
    fun loadThread(
        providerId: String,
        boardCode: String,
        threadId: Long,
        onResult: (List<ApolloPostRecord>) -> Unit,
    ) {
        AppGraph.scope.launch {
            val provider = AppGraph.providers.firstOrNull { it.metadata.id.value == providerId }
            if (provider == null) {
                onResult(emptyList())
                return@launch
            }
            val thread =
                try {
                    provider.getThread(BoardId(boardCode), ThreadId(threadId))
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (_: Exception) {
                    null
                }
            if (thread == null) {
                onResult(emptyList())
                return@launch
            }
            NativeUiThreads.remember(thread)
            val mapped =
                thread.allPosts.mapIndexed { index, post ->
                    val media = post.attachments.firstOrNull()
                    ApolloPostRecord(
                        id = post.id.value,
                        author = post.poster.name ?: "Anonymous",
                        isOP = index == 0,
                        timeLabel = "",
                        body = post.comment.plainText(),
                        depth = if (index == 0) 0 else 1,
                        isUnread = false,
                        mediaUrl = media?.sourceUrl,
                        isVideo = media?.type == MediaType.VIDEO,
                    )
                }
            onResult(mapped)
        }
    }

    fun toggleWatch(
        providerId: String,
        boardCode: String,
        threadId: Long,
        title: String,
    ) {
        AppGraph.scope.launch {
            val key = ThreadKey(ProviderId(providerId), BoardId(boardCode), ThreadId(threadId))
            val existing = AppGraph.bookmarks.getBookmark(key)
            if (existing == null) {
                AppGraph.bookmarks.addBookmark(
                    Bookmark(
                        key = key,
                        title = title,
                        thumbnailUrl = null,
                        createdAtMillis = 0L,
                        isWatched = true,
                    ),
                )
            } else {
                AppGraph.bookmarks.setWatched(key, !existing.isWatched)
            }
        }
    }

    fun toggleBookmark(
        providerId: String,
        boardCode: String,
        threadId: Long,
        title: String,
    ) {
        AppGraph.scope.launch {
            val key = ThreadKey(ProviderId(providerId), BoardId(boardCode), ThreadId(threadId))
            val existing = AppGraph.bookmarks.getBookmark(key)
            if (existing == null) {
                AppGraph.bookmarks.addBookmark(
                    Bookmark(
                        key = key,
                        title = title,
                        thumbnailUrl = null,
                        createdAtMillis = 0L,
                        isWatched = false,
                    ),
                )
            } else if (!existing.isWatched) {
                AppGraph.bookmarks.removeBookmark(key)
            }
        }
    }

    private const val MAX_BOARDS_PER_REFRESH = 5
    private const val MAX_THREADS_PER_BOARD = 20
    private const val TITLE_FALLBACK_CHARS = 80
    private const val EXCERPT_CHARS = 180
}

package com.orbin.presentation.feed

import com.orbin.core.model.BoardId
import com.orbin.core.model.Bookmark
import com.orbin.core.model.CardAutoplayMode
import com.orbin.core.model.CatalogMode
import com.orbin.core.model.CatalogThread
import com.orbin.core.model.FeedThreadLimit
import com.orbin.core.model.ProviderId
import com.orbin.core.model.Thread
import com.orbin.core.model.ThreadKey
import com.orbin.domain.repository.BoardPreferencesRepository
import com.orbin.domain.repository.BookmarkRepository
import com.orbin.domain.repository.HistoryRepository
import com.orbin.domain.repository.SavedThreadRepository
import com.orbin.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** What the feed reads and writes. Screens never see the repositories. */
interface FeedReader {
    fun subscribed(provider: ProviderId): Flow<Set<BoardId>>

    fun starred(provider: ProviderId): Flow<Set<BoardId>>

    fun limits(
        provider: ProviderId,
        boards: Set<BoardId>,
    ): Flow<Map<BoardId, FeedThreadLimit>>

    val bookmarks: Flow<List<Bookmark>>
    val savedKeys: Flow<Set<ThreadKey>>
    val readKeys: Flow<Set<ThreadKey>>

    /** Global catalog mode. A surface uses this until it stores its own layout. */
    val catalogLayout: Flow<FeedLayout>

    /** Layouts a surface has chosen. The key is [FeedTarget.surfaceKey]. */
    val layoutOverrides: Flow<Map<String, FeedLayout>>
    val hidePatterns: Flow<List<String>>

    /** Card autoplay. The immersive pager uses the same Always / Wi-Fi only / Never choice. */
    val cardAutoplay: Flow<CardAutoplayMode>

    suspend fun setSurfaceLayout(
        surface: String,
        layout: FeedLayout,
    )

    suspend fun setWatched(
        key: ThreadKey,
        title: String,
        watched: Boolean,
        now: Long,
    )

    suspend fun setSaved(
        thread: CatalogThread,
        saved: Boolean,
    )
}

/**
 * Adapts the shared repositories. A surface with no stored layout reads [catalogLayout],
 * which is the existing catalog mode, so an upgrade does not change what is on screen.
 */
class RepositoryFeedReader(
    private val preferences: BoardPreferencesRepository,
    private val bookmarkRepository: BookmarkRepository,
    private val savedThreads: SavedThreadRepository,
    private val settingsRepository: SettingsRepository,
    private val historyRepository: HistoryRepository,
) : FeedReader {
    override fun subscribed(provider: ProviderId): Flow<Set<BoardId>> = preferences.observeSubscribedBoards(provider)

    override fun starred(provider: ProviderId): Flow<Set<BoardId>> = preferences.observeFavoriteBoards(provider)

    override fun limits(
        provider: ProviderId,
        boards: Set<BoardId>,
    ): Flow<Map<BoardId, FeedThreadLimit>> = preferences.observeFeedThreadLimits(provider, boards)

    override val bookmarks: Flow<List<Bookmark>> = bookmarkRepository.observeBookmarks()

    override val savedKeys: Flow<Set<ThreadKey>> =
        savedThreads.observeSaved().map { saved -> saved.map { it.key }.toSet() }

    override val readKeys: Flow<Set<ThreadKey>> =
        historyRepository.observeHistory().map { entries -> entries.map { it.key }.toSet() }

    override val catalogLayout: Flow<FeedLayout> = settingsRepository.settings.map { it.catalogMode.toFeedLayout() }

    override val layoutOverrides: Flow<Map<String, FeedLayout>> =
        settingsRepository.settings.map { settings ->
            settings.feedLayoutBySurface.mapValues { (_, mode) -> mode.toFeedLayout() }
        }

    override val hidePatterns: Flow<List<String>> = settingsRepository.settings.map { it.hiddenThreadPatterns }

    override val cardAutoplay: Flow<CardAutoplayMode> = settingsRepository.settings.map { it.cardAutoplay }

    override suspend fun setSurfaceLayout(
        surface: String,
        layout: FeedLayout,
    ) {
        settingsRepository.setFeedLayout(surface, layout.toCatalogMode())
    }

    override suspend fun setWatched(
        key: ThreadKey,
        title: String,
        watched: Boolean,
        now: Long,
    ) {
        val existing = bookmarkRepository.getBookmark(key)
        if (existing == null) {
            if (watched) {
                bookmarkRepository.addBookmark(
                    Bookmark(key = key, title = title, createdAtMillis = now, isWatched = true),
                )
            }
        } else {
            bookmarkRepository.setWatched(key, watched)
        }
    }

    override suspend fun setSaved(
        thread: CatalogThread,
        saved: Boolean,
    ) {
        if (saved) {
            savedThreads.save(Thread(key = thread.key, originalPost = thread.originalPost, stats = thread.stats))
        } else {
            savedThreads.forget(thread.key)
        }
    }
}

internal fun CatalogMode.toFeedLayout(): FeedLayout =
    when (this) {
        CatalogMode.LIST -> FeedLayout.Compact
        CatalogMode.GRID -> FeedLayout.Grid
        CatalogMode.CARD -> FeedLayout.Card
    }

internal fun FeedLayout.toCatalogMode(): CatalogMode =
    when (this) {
        FeedLayout.Compact -> CatalogMode.LIST
        FeedLayout.Grid -> CatalogMode.GRID
        FeedLayout.Card -> CatalogMode.CARD
    }

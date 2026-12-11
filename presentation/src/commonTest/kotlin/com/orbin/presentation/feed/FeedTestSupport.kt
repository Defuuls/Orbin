@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package com.orbin.presentation.feed

import com.orbin.core.model.Board
import com.orbin.core.model.BoardId
import com.orbin.core.model.Bookmark
import com.orbin.core.model.CardAutoplayMode
import com.orbin.core.model.CatalogRequest
import com.orbin.core.model.CatalogThread
import com.orbin.core.model.FeedThreadLimit
import com.orbin.core.model.MediaAttachment
import com.orbin.core.model.Post
import com.orbin.core.model.PostId
import com.orbin.core.model.ProviderId
import com.orbin.core.model.ThreadId
import com.orbin.core.model.ThreadKey
import com.orbin.core.model.ThreadStats
import com.orbin.presentation.FakeSiteRegistry
import com.orbin.presentation.runOnMain
import com.orbin.presentation.state.ScreenState
import com.orbin.provider.api.EngineKind
import com.orbin.provider.api.ImageBoardProvider
import com.orbin.provider.api.ProviderCapabilities
import com.orbin.provider.api.ProviderException
import com.orbin.provider.api.ProviderMetadata
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlin.test.assertIs

internal const val NOW = 1_700_000_000_000L

internal class FakeFeedReader : FeedReader {
    private val follows = mutableMapOf<String, MutableStateFlow<Set<BoardId>>>()
    private val stars = mutableMapOf<String, MutableStateFlow<Set<BoardId>>>()
    val limits = MutableStateFlow<Map<BoardId, FeedThreadLimit>>(emptyMap())
    val marks = MutableStateFlow<List<Bookmark>>(emptyList())
    val saved = MutableStateFlow<Set<ThreadKey>>(emptySet())
    val read = MutableStateFlow<Set<ThreadKey>>(emptySet())
    val layouts = MutableStateFlow(FeedLayout.Compact)
    val overrides = MutableStateFlow<Map<String, FeedLayout>>(emptyMap())
    val patterns = MutableStateFlow<List<String>>(emptyList())
    val autoplay = MutableStateFlow(CardAutoplayMode.NEVER)
    val watched = mutableListOf<Pair<ThreadKey, Boolean>>()
    val saves = mutableListOf<Boolean>()

    fun follow(
        site: String,
        vararg boards: String,
    ) {
        flow(follows, site).value = boards.map { BoardId(it) }.toSet()
    }

    fun star(
        site: String,
        vararg boards: String,
    ) {
        flow(stars, site).value = boards.map { BoardId(it) }.toSet()
    }

    override fun subscribed(provider: ProviderId): Flow<Set<BoardId>> = flow(follows, provider.value)

    override fun starred(provider: ProviderId): Flow<Set<BoardId>> = flow(stars, provider.value)

    override fun limits(
        provider: ProviderId,
        boards: Set<BoardId>,
    ): Flow<Map<BoardId, FeedThreadLimit>> = limits

    override val bookmarks: Flow<List<Bookmark>> = marks
    override val savedKeys: Flow<Set<ThreadKey>> = saved
    override val readKeys: Flow<Set<ThreadKey>> = read
    override val catalogLayout: Flow<FeedLayout> = layouts
    override val layoutOverrides: Flow<Map<String, FeedLayout>> = overrides
    override val hidePatterns: Flow<List<String>> = patterns
    override val cardAutoplay: Flow<CardAutoplayMode> = autoplay

    override suspend fun setSurfaceLayout(
        surface: String,
        layout: FeedLayout,
    ) {
        overrides.value = overrides.value + (surface to layout)
    }

    override suspend fun setWatched(
        key: ThreadKey,
        title: String,
        watched: Boolean,
        now: Long,
    ) {
        this.watched += key to watched
        val existing = marks.value.filterNot { it.key == key }
        marks.value =
            if (watched) {
                existing + Bookmark(key = key, title = title, createdAtMillis = now, isWatched = true)
            } else {
                existing
            }
    }

    override suspend fun setSaved(
        thread: CatalogThread,
        saved: Boolean,
    ) {
        saves += saved
        this.saved.value = if (saved) this.saved.value + thread.key else this.saved.value - thread.key
    }

    private fun flow(
        store: MutableMap<String, MutableStateFlow<Set<BoardId>>>,
        site: String,
    ): MutableStateFlow<Set<BoardId>> = store.getOrPut(site) { MutableStateFlow(emptySet()) }
}

internal class ScriptedSite(
    id: String,
    private val boards: List<Board>,
    private val threads: (BoardId) -> List<CatalogThread>,
) : ImageBoardProvider {
    var calls = 0
    var gate: CompletableDeferred<Unit>? = null
    var fail: Throwable? = null

    override val metadata = ProviderMetadata(ProviderId(id), id, "https://$id.example", engine = EngineKind.GENERIC)
    override val capabilities = ProviderCapabilities()

    override suspend fun getBoards(): List<Board> = boards

    override suspend fun getCatalog(request: CatalogRequest): List<CatalogThread> {
        calls += 1
        gate?.await()
        fail?.let { throw it }
        return threads(request.board)
    }

    override suspend fun getThread(
        board: BoardId,
        thread: ThreadId,
    ): com.orbin.core.model.Thread = throw ProviderException.Unsupported("thread")
}

internal fun board(
    code: String,
    title: String = code,
): Board = Board(BoardId(code), title)

internal fun thread(
    site: String,
    board: String,
    id: Long,
    subject: String? = "Subject $id",
    replies: Int = 1,
    images: Int = 0,
    bumped: Long = id * 60_000L,
    attachment: MediaAttachment? = null,
): CatalogThread {
    val boardId = BoardId(board)
    val post =
        Post(
            id = PostId(id),
            board = boardId,
            threadId = ThreadId(id),
            isOriginalPost = true,
            subject = subject,
            createdAtMillis = bumped,
            attachments = if (attachment == null) persistentListOf() else persistentListOf(attachment),
        )
    return CatalogThread(
        key = ThreadKey(ProviderId(site), boardId, ThreadId(id)),
        originalPost = post,
        stats = ThreadStats(replyCount = replies, imageCount = images, lastModifiedMillis = bumped),
    )
}

internal fun TestScope.feed(
    site: ScriptedSite,
    reader: FakeFeedReader = FakeFeedReader().apply { follow(site.metadata.id.value, "g") },
    target: FeedTarget = FeedTarget.Home,
): FeedViewModel {
    val model = FeedViewModel(FakeSiteRegistry(listOf(site)), reader, target) { NOW }
    advanceUntilIdle()
    return model
}

internal fun FeedViewModel.shown(): FeedContent {
    val value = state.value
    assertIs<ScreenState.Content<FeedContent>>(value)
    return value.data
}

internal fun homeSite(vararg threads: CatalogThread): ScriptedSite {
    val grouped = threads.groupBy { it.key.board }
    return ScriptedSite("alpha", grouped.keys.map { board(it.value) }) { id -> grouped[id].orEmpty() }
}

internal fun runFeed(test: suspend TestScope.() -> Unit) = runOnMain(test)

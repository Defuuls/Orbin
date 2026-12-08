package com.orbin.data.provider

import com.orbin.core.model.Board
import com.orbin.core.model.BoardId
import com.orbin.core.model.CatalogRequest
import com.orbin.core.model.CatalogThread
import com.orbin.core.model.MediaAttachment
import com.orbin.core.model.MediaType
import com.orbin.core.model.Post
import com.orbin.core.model.PostComment
import com.orbin.core.model.PostId
import com.orbin.core.model.PostNode
import com.orbin.core.model.PosterInfo
import com.orbin.core.model.ProviderId
import com.orbin.core.model.SearchQuery
import com.orbin.core.model.SearchResult
import com.orbin.core.model.SearchScope
import com.orbin.core.model.Thread
import com.orbin.core.model.ThreadId
import com.orbin.core.model.ThreadKey
import com.orbin.core.model.ThreadStats
import com.orbin.provider.api.ImageBoardProvider
import com.orbin.provider.api.ProviderCapabilities
import com.orbin.provider.api.ProviderException
import com.orbin.provider.api.ProviderMetadata
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** The built-in filter at the provider seam. "pedo" stands in for any permanently filtered term. */
class ContentPolicyProviderTest {
    private val site = ProviderId("site")
    private val board = BoardId("b")

    private fun post(
        id: Long,
        thread: Long = id,
        text: String = "hello",
        subject: String? = null,
        name: String? = null,
        fileName: String? = null,
    ) = Post(
        id = PostId(id),
        board = board,
        threadId = ThreadId(thread),
        isOriginalPost = id == thread,
        subject = subject,
        comment = PostComment(raw = text, nodes = persistentListOf(PostNode.Text(text))),
        poster = PosterInfo(name = name),
        attachments =
            listOfNotNull(
                fileName?.let {
                    MediaAttachment(
                        id = "f$id",
                        originalFileName = it,
                        extension = ".jpg",
                        type = MediaType.IMAGE,
                        sourceUrl = "https://site.example/f.jpg",
                        thumbnailUrl = "https://site.example/t.jpg",
                    )
                },
            ).toImmutableList(),
    )

    private fun catalogThread(op: Post) = CatalogThread(ThreadKey(site, board, op.threadId), op, ThreadStats())

    private class Source(
        val boards: List<Board> = emptyList(),
        val catalog: List<CatalogThread> = emptyList(),
        val thread: Thread? = null,
        val results: List<SearchResult> = emptyList(),
    ) : ImageBoardProvider {
        var threadRequests = 0
        var catalogRequests = 0
        override val metadata = ProviderMetadata(ProviderId("site"), "Site", "https://site.example")
        override val capabilities = ProviderCapabilities(supportsSearch = true)

        override suspend fun getBoards() = boards

        override suspend fun getCatalog(request: CatalogRequest): List<CatalogThread> {
            catalogRequests++
            return catalog
        }

        override suspend fun getThread(
            board: BoardId,
            thread: ThreadId,
        ): Thread {
            threadRequests++
            return this.thread ?: throw ProviderException.NotFound("gone")
        }

        override suspend fun search(query: SearchQuery) = results
    }

    @Test
    fun boardsCaughtByIdTitleOrDescriptionAreLeftOut() =
        runTest {
            val boards =
                listOf(
                    Board(BoardId("b"), "Random"),
                    Board(BoardId("pedo"), "x"),
                    Board(BoardId("c"), "pedo stuff"),
                    Board(BoardId("d"), "Fine", description = "for pedo content"),
                )
            val visible = ContentPolicyProvider(Source(boards = boards)).getBoards()
            assertEquals(listOf("b"), visible.map { it.id.value })
        }

    @Test
    fun catalogThreadsCaughtBySubjectTextNameOrFileAreLeftOut() =
        runTest {
            val catalog =
                listOf(
                    catalogThread(post(1)),
                    catalogThread(post(2, subject = "pedo")),
                    catalogThread(post(3, text = "a pedo post")),
                    catalogThread(post(4, name = "pedo")),
                    catalogThread(post(5, fileName = "pedo.jpg")),
                )
            val visible = ContentPolicyProvider(Source(catalog = catalog)).getCatalog(CatalogRequest(site, board))
            assertEquals(listOf(1L), visible.map { it.key.thread.value })
        }

    @Test
    fun aCaughtBoardHasAnEmptyCatalogWithoutAskingTheSite() =
        runTest {
            val source = Source(catalog = listOf(catalogThread(post(1))))
            val visible = ContentPolicyProvider(source).getCatalog(CatalogRequest(site, BoardId("pedo")))
            assertTrue(visible.isEmpty())
            assertEquals(0, source.catalogRequests)
        }

    @Test
    fun aThreadWhoseOpeningPostIsCaughtIsBlocked() =
        runTest {
            val source = Source(thread = Thread(ThreadKey(site, board, ThreadId(1)), post(1, text = "pedo")))
            assertFailsWith<ProviderException.Blocked> { ContentPolicyProvider(source).getThread(board, ThreadId(1)) }
        }

    @Test
    fun aThreadOnACaughtBoardIsBlockedWithoutAskingTheSite() =
        runTest {
            val source = Source(thread = Thread(ThreadKey(site, board, ThreadId(1)), post(1)))
            assertFailsWith<ProviderException.Blocked> {
                ContentPolicyProvider(
                    source,
                ).getThread(BoardId("pedo"), ThreadId(1))
            }
            assertEquals(0, source.threadRequests)
        }

    @Test
    fun caughtRepliesAreRemovedAndTheRestKept() =
        runTest {
            val replies =
                persistentListOf(post(2, thread = 1), post(3, thread = 1, fileName = "pedo.webm"), post(4, thread = 1))
            val source = Source(thread = Thread(ThreadKey(site, board, ThreadId(1)), post(1), replies))
            val thread = ContentPolicyProvider(source).getThread(board, ThreadId(1))
            assertEquals(listOf(2L, 4L), thread.replies.map { it.id.value })
            assertEquals(1L, thread.originalPost.id.value)
        }

    @Test
    fun caughtSearchHitsAreLeftOut() =
        runTest {
            val key = ThreadKey(site, board, ThreadId(1))
            val results =
                listOf(
                    SearchResult(key, "ok", "fine", PostId(1)),
                    SearchResult(key, "pedo", "x", PostId(2)),
                    SearchResult(key, "x", "a pedo snippet", PostId(3)),
                )
            val visible =
                ContentPolicyProvider(
                    Source(results = results),
                ).search(SearchQuery(site, "x", SearchScope.CURRENT_THREAD))
            assertEquals(listOf(1L), visible.map { it.matchedPost.value })
        }

    @Test
    fun siteFailuresPassThroughUnchanged() =
        runTest {
            assertFailsWith<ProviderException.NotFound> {
                ContentPolicyProvider(
                    Source(),
                ).getThread(board, ThreadId(9))
            }
        }

    @Test
    fun metadataAndCapabilitiesAreTheSite() {
        val source = Source()
        val wrapped = ContentPolicyProvider(source)
        assertEquals(source.metadata, wrapped.metadata)
        assertEquals(source.capabilities, wrapped.capabilities)
    }

    @Test
    fun theBlockedErrorCarriesTheFilterMessage() {
        assertEquals("This thread is caught by the built-in content filter.", ProviderException.Blocked().message)
    }
}

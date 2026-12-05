package com.orbin.provider.api

import com.google.common.truth.Truth.assertThat
import com.orbin.core.model.Board
import com.orbin.core.model.BoardId
import com.orbin.core.model.CatalogRequest
import com.orbin.core.model.CatalogThread
import com.orbin.core.model.PostId
import com.orbin.core.model.ProviderId
import com.orbin.core.model.SearchQuery
import com.orbin.core.model.SearchResult
import com.orbin.core.model.SearchScope
import com.orbin.core.model.Thread
import com.orbin.core.model.ThreadId
import com.orbin.core.model.ThreadKey
import kotlinx.coroutines.test.runTest
import org.junit.Test

class ViolentMediaCoverProviderTest {
    private val query = SearchQuery(ProviderId("test"), "anything", SearchScope.entries.first())

    private fun result(
        id: Long,
        title: String,
        snippet: String = "",
    ) = SearchResult(
        key = ThreadKey(ProviderId("test"), BoardId("a"), ThreadId(id)),
        title = title,
        snippet = snippet,
        matchedPost = PostId(id),
        thumbnailUrl = "https://i.example.test/$id.jpg",
    )

    private val results =
        listOf(
            result(1, "Street fight compilation"),
            result(2, "Keyboards", snippet = "cop kills suspect, warning graphic"),
            result(3, "Keyboards", snippet = "post your desk"),
        )

    @Test
    fun `a labelled search result loses its thumbnail and keeps its text`() =
        runTest {
            val covered = ViolentMediaCoverProvider(FakeProvider(results)) { true }.search(query)

            assertThat(covered.map { it.thumbnailUrl })
                .containsExactly(null, null, "https://i.example.test/3.jpg")
                .inOrder()
            assertThat(covered.map { it.title }).isEqualTo(results.map { it.title })
        }

    @Test
    fun `with the cover turned off search results are unchanged`() =
        runTest {
            assertThat(ViolentMediaCoverProvider(FakeProvider(results)) { false }.search(query)).isEqualTo(results)
        }

    private class FakeProvider(
        private val results: List<SearchResult>,
    ) : ImageBoardProvider {
        override val metadata = ProviderMetadata(ProviderId("test"), "Test", "https://example.test")
        override val capabilities = ProviderCapabilities()

        override suspend fun getBoards(): List<Board> = emptyList()

        override suspend fun getCatalog(request: CatalogRequest): List<CatalogThread> = emptyList()

        override suspend fun getThread(
            board: BoardId,
            thread: ThreadId,
        ): Thread = error("not used")

        override suspend fun search(query: SearchQuery): List<SearchResult> = results
    }
}

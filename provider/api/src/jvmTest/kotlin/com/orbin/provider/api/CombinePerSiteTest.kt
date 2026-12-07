package com.orbin.provider.api

import com.google.common.truth.Truth.assertThat
import com.orbin.core.model.Board
import com.orbin.core.model.BoardId
import com.orbin.core.model.CatalogRequest
import com.orbin.core.model.CatalogThread
import com.orbin.core.model.ProviderId
import com.orbin.core.model.Thread
import com.orbin.core.model.ThreadId
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CombinePerSiteTest {
    private class Site(
        id: String,
    ) : ImageBoardProvider {
        override val metadata = ProviderMetadata(ProviderId(id), id, "https://$id.example")
        override val capabilities = ProviderCapabilities()

        override suspend fun getBoards(): List<Board> = emptyList()

        override suspend fun getCatalog(request: CatalogRequest): List<CatalogThread> = emptyList()

        override suspend fun getThread(
            board: BoardId,
            thread: ThreadId,
        ): Thread = error("not needed")
    }

    private class Registry(
        initial: List<ImageBoardProvider>,
    ) : ProviderRegistry {
        val sites = MutableStateFlow(initial)
        override val providers: StateFlow<List<ImageBoardProvider>> = sites

        override fun all() = sites.value

        override fun get(id: ProviderId) = sites.value.firstOrNull { it.metadata.id == id }

        override fun default() = sites.value.first()
    }

    @Test
    fun `follows sites being added and removed, in site order`() =
        runTest(UnconfinedTestDispatcher()) {
            val a = Site("a")
            val b = Site("b")
            val registry = Registry(listOf(a))
            val seen = mutableListOf<List<String>>()
            val job =
                registry
                    .combinePerSite { site -> flowOf(site.metadata.id.value) }
                    .onEach { seen += it }
                    .launchIn(this)

            registry.sites.value = listOf(a, b)
            registry.sites.value = listOf(b)
            job.cancel()

            assertThat(seen).containsExactly(listOf("a"), listOf("a", "b"), listOf("b")).inOrder()
        }

    @Test
    fun `no sites emits an empty list rather than nothing`() =
        runTest(UnconfinedTestDispatcher()) {
            val registry = Registry(emptyList())
            val seen = mutableListOf<List<String>>()
            val job =
                registry
                    .combinePerSite { site -> flowOf(site.metadata.id.value) }
                    .onEach { seen += it }
                    .launchIn(this)
            job.cancel()

            assertThat(seen).containsExactly(emptyList<String>())
        }
}

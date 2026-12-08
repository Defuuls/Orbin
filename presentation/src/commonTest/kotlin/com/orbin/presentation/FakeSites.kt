package com.orbin.presentation

import com.orbin.core.model.Board
import com.orbin.core.model.BoardId
import com.orbin.core.model.CatalogRequest
import com.orbin.core.model.CatalogThread
import com.orbin.core.model.ProviderId
import com.orbin.core.model.Thread
import com.orbin.core.model.ThreadId
import com.orbin.provider.api.EngineKind
import com.orbin.provider.api.ImageBoardProvider
import com.orbin.provider.api.ProviderCapabilities
import com.orbin.provider.api.ProviderException
import com.orbin.provider.api.ProviderMetadata
import com.orbin.provider.api.ProviderRegistry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * A [ProviderRegistry] whose [providers] flow is the live list, the same shape as
 * `FakeProviderRegistry` in `:core:testing`. That module is an Android library, so common tests
 * that also run on the iOS simulator cannot depend on it.
 */
class FakeSiteRegistry(
    initial: List<ImageBoardProvider>,
) : ProviderRegistry {
    private val state = MutableStateFlow(initial)
    override val providers: StateFlow<List<ImageBoardProvider>> = state.asStateFlow()

    fun setSites(sites: List<ImageBoardProvider>) {
        state.value = sites
    }

    override fun all(): List<ImageBoardProvider> = state.value

    override fun get(id: ProviderId): ImageBoardProvider? = state.value.firstOrNull { it.metadata.id == id }

    override fun default(): ImageBoardProvider = state.value.first()
}

class FakeSite(
    id: String,
    name: String = id,
    url: String = "https://$id",
    engine: EngineKind = EngineKind.GENERIC,
) : ImageBoardProvider {
    override val metadata = ProviderMetadata(ProviderId(id), name, url, engine = engine)
    override val capabilities = ProviderCapabilities()

    override suspend fun getBoards(): List<Board> = emptyList()

    override suspend fun getCatalog(request: CatalogRequest): List<CatalogThread> = emptyList()

    override suspend fun getThread(
        board: BoardId,
        thread: ThreadId,
    ): Thread = throw ProviderException.Unsupported("thread")
}

fun fourchanSite(): FakeSite =
    FakeSite(
        id = "fourchan",
        name = "4chan",
        url = "https://boards.4chan.org",
        engine = EngineKind.FOURCHAN,
    )

fun addedSite(host: String = "example.org"): FakeSite =
    FakeSite(
        id = "site:$host",
        name = host,
        url = "https://$host",
        engine = EngineKind.VICHAN,
    )

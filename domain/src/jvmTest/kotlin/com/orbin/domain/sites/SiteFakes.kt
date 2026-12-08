package com.orbin.domain.sites

import com.orbin.core.model.Board
import com.orbin.core.model.BoardId
import com.orbin.core.model.CatalogRequest
import com.orbin.core.model.CatalogThread
import com.orbin.core.model.ProviderId
import com.orbin.core.model.Thread
import com.orbin.core.model.ThreadId
import com.orbin.domain.repository.UserSiteRepository
import com.orbin.provider.api.ImageBoardProvider
import com.orbin.provider.api.ProviderCapabilities
import com.orbin.provider.api.ProviderMetadata
import com.orbin.provider.api.ProviderRegistry
import com.orbin.provider.api.SiteAddress
import com.orbin.provider.api.UserSite
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

internal class FakeSite(
    id: String,
    baseUrl: String = "https://$id.example",
    apiHosts: Set<String> = emptySet(),
) : ImageBoardProvider {
    override val metadata = ProviderMetadata(ProviderId(id), id, baseUrl, apiHosts = apiHosts)
    override val capabilities = ProviderCapabilities()

    override suspend fun getBoards(): List<Board> = emptyList()

    override suspend fun getCatalog(request: CatalogRequest): List<CatalogThread> = emptyList()

    override suspend fun getThread(
        board: BoardId,
        thread: ThreadId,
    ): Thread = error("not needed")
}

internal class FakeRegistry(
    initial: List<ImageBoardProvider>,
) : ProviderRegistry {
    val sites = MutableStateFlow(initial)
    override val providers: StateFlow<List<ImageBoardProvider>> = sites

    override fun all() = sites.value

    override fun get(id: ProviderId) = sites.value.firstOrNull { it.metadata.id == id }

    override fun default() = sites.value.first()
}

internal class FakeUserSites : UserSiteRepository {
    override val sites = MutableStateFlow<List<UserSite>>(emptyList())
    var failWrites = false

    override suspend fun add(site: UserSite): Boolean {
        check(!failWrites) { "disk full" }
        if (sites.value.any { it.id == site.id }) return false
        sites.value += site
        return true
    }

    override suspend fun remove(id: ProviderId) {
        check(!failWrites) { "disk full" }
        sites.value = sites.value.filterNot { it.id == id }
    }
}

internal fun address(host: String) = (SiteAddress.parse(host) as SiteAddress.Parsed.Valid).address

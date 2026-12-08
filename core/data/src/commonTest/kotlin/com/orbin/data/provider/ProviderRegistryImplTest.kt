package com.orbin.data.provider

import com.orbin.core.model.Board
import com.orbin.core.model.BoardId
import com.orbin.core.model.CatalogRequest
import com.orbin.core.model.CatalogThread
import com.orbin.core.model.ProviderId
import com.orbin.core.model.Thread
import com.orbin.core.model.ThreadId
import com.orbin.provider.api.EngineKind
import com.orbin.provider.api.ImageBoardProvider
import com.orbin.provider.api.InMemoryProviderDiagnostics
import com.orbin.provider.api.ProviderCapabilities
import com.orbin.provider.api.ProviderException
import com.orbin.provider.api.ProviderMetadata
import com.orbin.provider.api.SiteAddress
import com.orbin.provider.api.UserSite
import com.orbin.provider.api.require
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertSame

class ProviderRegistryImplTest {
    private class Site(
        id: String,
        name: String,
        url: String,
        private val boards: List<Board> = emptyList(),
    ) : ImageBoardProvider {
        override val metadata = ProviderMetadata(ProviderId(id), name, url)
        override val capabilities = ProviderCapabilities()

        override suspend fun getBoards() = boards

        override suspend fun getCatalog(request: CatalogRequest) = emptyList<CatalogThread>()

        override suspend fun getThread(
            board: BoardId,
            thread: ThreadId,
        ): Thread = throw ProviderException.NotFound("none")
    }

    private val fourchan = Site("fourchan", "4chan", "https://boards.4chan.org")
    private val bbwchan = Site("bbwchan", "BBWChan", "https://bbw-chan.link")

    private fun userSite(
        host: String,
        engine: EngineKind = EngineKind.LYNXCHAN,
    ) = UserSite((SiteAddress.parse(host) as SiteAddress.Parsed.Valid).address, engine)

    /** Builds a reader-added site the way the graph does, for the engines this test can read. */
    private var builds = 0

    private fun build(site: UserSite): ImageBoardProvider? {
        if (site.engine != EngineKind.LYNXCHAN) return null
        builds++
        return Site(
            site.id.value,
            site.displayName,
            site.address.url,
            boards = listOf(Board(BoardId("b"), "B"), Board(BoardId("pedo"), "x")),
        )
    }

    private fun registry(): ProviderRegistryImpl =
        ProviderRegistryImpl(setOf(bbwchan, fourchan), InMemoryProviderDiagnostics(), buildUserSite = ::build)

    private fun ProviderRegistryImpl.ids() = all().map { it.metadata.id.value }

    @Test
    fun builtInSitesComeFirstThenAddedSitesEachByName() {
        val registry = registry()
        registry.update(listOf(userSite("zeta.example"), userSite("alpha.example")))
        assertEquals(listOf("fourchan", "bbwchan", "site:alpha.example", "site:zeta.example"), registry.ids())
        assertEquals(
            "fourchan",
            registry
                .default()
                .metadata.id.value,
        )
    }

    @Test
    fun addedSitesAppearAndRemovedOnesDisappear() {
        val registry = registry()
        registry.update(listOf(userSite("a.example")))
        assertEquals(
            "site:a.example",
            registry
                .get(ProviderId("site:a.example"))
                ?.metadata
                ?.id
                ?.value,
        )
        assertEquals(registry.all(), registry.providers.value)

        registry.update(emptyList())
        assertNull(registry.get(ProviderId("site:a.example")))
        assertEquals(listOf("fourchan", "bbwchan"), registry.ids())
    }

    @Test
    fun aRemovedSiteIsAnUnknownSiteNotACrash() {
        val registry = registry()
        val error = assertFailsWith<ProviderException.UnknownSite> { registry.require(ProviderId("site:gone.example")) }
        assertEquals(ProviderId("site:gone.example"), error.id)
    }

    @Test
    fun aSiteStayingInTheListKeepsItsProvider() {
        val registry = registry()
        registry.update(listOf(userSite("a.example")))
        val first = registry.get(ProviderId("site:a.example"))
        registry.update(listOf(userSite("a.example"), userSite("b.example")))
        assertSame(first, registry.get(ProviderId("site:a.example")))
        assertEquals(2, builds)
    }

    @Test
    fun sitesOnABuiltInHostOrForAnUnreadableEngineAreLeftOut() {
        val registry = registry()
        registry.update(
            listOf(
                userSite("bbw-chan.link"),
                userSite("BOARDS.4chan.org"),
                userSite("vichan.example", EngineKind.VICHAN),
                userSite("ok.example"),
                userSite("OK.example"),
            ),
        )
        assertEquals(listOf("fourchan", "bbwchan", "site:ok.example"), registry.ids())
    }

    @Test
    fun addedSitesGetTheBuiltInContentFilter() =
        runTest {
            val registry = registry()
            registry.update(listOf(userSite("a.example")))
            val boards = registry.get(ProviderId("site:a.example"))!!.getBoards()
            assertEquals(listOf("b"), boards.map { it.id.value })
        }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun theRegistryFollowsTheSavedList() =
        runTest(UnconfinedTestDispatcher()) {
            val saved = MutableStateFlow(listOf(userSite("a.example")))
            val registry =
                ProviderRegistryImpl(setOf(fourchan), InMemoryProviderDiagnostics(), saved, backgroundScope, ::build)
            assertEquals(listOf("fourchan", "site:a.example"), registry.ids())

            saved.value = listOf(userSite("b.example"))
            assertEquals(listOf("fourchan", "site:b.example"), registry.providers.first().map { it.metadata.id.value })
        }

    @Test
    fun withoutBuiltInSitesThereIsNoDefault() {
        val registry = ProviderRegistryImpl(emptySet(), InMemoryProviderDiagnostics())
        assertFailsWith<IllegalStateException> { registry.default() }
    }
}

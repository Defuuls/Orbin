package com.orbin.domain.sites

import com.google.common.truth.Truth.assertThat
import com.orbin.core.model.Board
import com.orbin.core.model.BoardId
import com.orbin.core.model.CatalogRequest
import com.orbin.core.model.CatalogThread
import com.orbin.core.model.ProviderId
import com.orbin.core.model.Thread
import com.orbin.core.model.ThreadId
import com.orbin.domain.repository.UserSiteRepository
import com.orbin.provider.api.EngineKind
import com.orbin.provider.api.ImageBoardProvider
import com.orbin.provider.api.ProviderCapabilities
import com.orbin.provider.api.ProviderMetadata
import com.orbin.provider.api.ProviderRegistry
import com.orbin.provider.api.SiteAddress
import com.orbin.provider.api.SiteDetection
import com.orbin.provider.api.SiteDetector
import com.orbin.provider.api.UserSite
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Test

class AddSiteUseCaseTest {
    private class Site(
        id: String,
        baseUrl: String,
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

    private class Registry(
        val sites: List<ImageBoardProvider>,
    ) : ProviderRegistry {
        override fun all() = sites

        override fun get(id: ProviderId) = sites.firstOrNull { it.metadata.id == id }

        override fun default() = sites.first()
    }

    private class Store : UserSiteRepository {
        override val sites = MutableStateFlow<List<UserSite>>(emptyList())

        override suspend fun add(site: UserSite): Boolean {
            if (sites.value.any { it.id == site.id }) return false
            sites.value += site
            return true
        }

        override suspend fun remove(id: ProviderId) {
            sites.value = sites.value.filterNot { it.id == id }
        }
    }

    private val builtIn = Site("fourchan", "https://boards.4chan.org", apiHosts = setOf("a.4cdn.org"))
    private val store = Store()
    private val detected = mutableListOf<String>()

    private fun useCase(
        detection: SiteDetection,
        registry: ProviderRegistry = Registry(listOf(builtIn)),
    ) = AddSiteUseCase(
        registry,
        store,
        SiteDetector { address ->
            detected += address.host
            detection
        },
    )

    private fun address(host: String) = (SiteAddress.parse(host) as SiteAddress.Parsed.Valid).address

    @Test
    fun `a site with one engine is saved with it`() =
        runTest {
            val result = useCase(SiteDetection.Found(EngineKind.LYNXCHAN))("https://Example.org/b/")

            val site = UserSite(address("example.org"), EngineKind.LYNXCHAN)
            assertThat(result).isEqualTo(AddSiteResult.Added(site))
            assertThat(store.sites.value).containsExactly(site)
            assertThat(detected).containsExactly("example.org")
        }

    @Test
    fun `two engines answering lets the reader pick, then saves the pick`() =
        runTest {
            val engines = listOf(EngineKind.VICHAN, EngineKind.LYNXCHAN)
            val addSite = useCase(SiteDetection.Ambiguous(engines))

            val result = addSite("example.org")
            assertThat(result).isEqualTo(AddSiteResult.ChooseEngine(address("example.org"), engines))
            assertThat(store.sites.value).isEmpty()

            val picked = addSite.addWithEngine(address("example.org"), EngineKind.VICHAN)
            assertThat(picked).isEqualTo(AddSiteResult.Added(UserSite(address("example.org"), EngineKind.VICHAN)))
        }

    @Test
    fun `a site that can't be read is not saved, and says what was found`() =
        runTest {
            val outcomes =
                listOf(
                    SiteDetection.Blocked,
                    SiteDetection.Redirected("elsewhere.org"),
                    SiteDetection.NotAnImageboard,
                    SiteDetection.Unreachable,
                )
            outcomes.forEach { detection ->
                assertThat(useCase(detection)("example.org")).isEqualTo(AddSiteResult.NotReadable(detection))
            }
            assertThat(store.sites.value).isEmpty()
        }

    @Test
    fun `an invalid address is refused without contacting anything`() =
        runTest {
            val addSite = useCase(SiteDetection.Found(EngineKind.VICHAN))

            assertThat(addSite("http://example.org"))
                .isEqualTo(AddSiteResult.InvalidAddress(SiteAddress.Problem.NOT_HTTPS))
            assertThat(addSite("192.168.1.10")).isEqualTo(AddSiteResult.InvalidAddress(SiteAddress.Problem.IP_ADDRESS))
            assertThat(addSite("")).isEqualTo(AddSiteResult.InvalidAddress(SiteAddress.Problem.EMPTY))
            assertThat(detected).isEmpty()
        }

    @Test
    fun `a built-in site's hosts are refused without contacting anything`() =
        runTest {
            val addSite = useCase(SiteDetection.Found(EngineKind.VICHAN))

            assertThat(addSite("boards.4chan.org")).isEqualTo(AddSiteResult.BuiltIn)
            assertThat(addSite("https://a.4cdn.org/")).isEqualTo(AddSiteResult.BuiltIn)
            assertThat(addSite.addWithEngine(address("a.4cdn.org"), EngineKind.VICHAN)).isEqualTo(AddSiteResult.BuiltIn)
            assertThat(detected).isEmpty()
            assertThat(store.sites.value).isEmpty()
        }

    @Test
    fun `a site already in the list is refused without contacting it again`() =
        runTest {
            val existing = Site("site:example.org", "https://example.org")
            val addSite = useCase(SiteDetection.Found(EngineKind.VICHAN), Registry(listOf(builtIn, existing)))

            assertThat(addSite("example.org")).isEqualTo(AddSiteResult.AlreadyAdded)
            assertThat(detected).isEmpty()
        }

    @Test
    fun `a site saved but not yet listed is reported as already added`() =
        runTest {
            store.add(UserSite(address("example.org"), EngineKind.VICHAN))

            assertThat(useCase(SiteDetection.Found(EngineKind.VICHAN))("example.org"))
                .isEqualTo(AddSiteResult.AlreadyAdded)
        }

    @Test
    fun `a reader-added site's host does not count as built in`() =
        runTest {
            val existing = Site("site:other.org", "https://other.org")
            val addSite = useCase(SiteDetection.Found(EngineKind.VICHAN), Registry(listOf(builtIn, existing)))

            assertThat(addSite("example.org")).isInstanceOf(AddSiteResult.Added::class.java)
        }
}

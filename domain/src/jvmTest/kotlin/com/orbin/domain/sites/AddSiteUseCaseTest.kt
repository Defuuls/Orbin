package com.orbin.domain.sites

import com.google.common.truth.Truth.assertThat
import com.orbin.provider.api.EngineKind
import com.orbin.provider.api.ProviderRegistry
import com.orbin.provider.api.SiteAddress
import com.orbin.provider.api.SiteDetection
import com.orbin.provider.api.SiteDetector
import com.orbin.provider.api.UserSite
import kotlinx.coroutines.test.runTest
import org.junit.Test

class AddSiteUseCaseTest {
    private val builtIn = FakeSite("fourchan", "https://boards.4chan.org", apiHosts = setOf("a.4cdn.org"))
    private val store = FakeUserSites()
    private val detected = mutableListOf<String>()

    private fun useCase(
        detection: SiteDetection,
        registry: ProviderRegistry = FakeRegistry(listOf(builtIn)),
    ) = AddSiteUseCase(
        registry,
        store,
        SiteDetector { address ->
            detected += address.host
            detection
        },
    )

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
            val existing = FakeSite("site:example.org", "https://example.org")
            val addSite = useCase(SiteDetection.Found(EngineKind.VICHAN), FakeRegistry(listOf(builtIn, existing)))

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
            val existing = FakeSite("site:other.org", "https://other.org")
            val addSite = useCase(SiteDetection.Found(EngineKind.VICHAN), FakeRegistry(listOf(builtIn, existing)))

            assertThat(addSite("example.org")).isInstanceOf(AddSiteResult.Added::class.java)
        }
}

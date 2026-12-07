package com.orbin.domain.sites

import com.google.common.truth.Truth.assertThat
import com.orbin.core.model.BoardId
import com.orbin.core.model.ProviderId
import com.orbin.core.model.ThreadId
import com.orbin.core.model.ThreadKey
import com.orbin.provider.api.EngineKind
import com.orbin.provider.api.SiteDetection
import com.orbin.provider.api.SiteDetector
import com.orbin.provider.api.UserSite
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SiteListModelTest {
    private val builtIn = FakeSite("fourchan", "https://boards.4chan.org")
    private val registry = FakeRegistry(listOf(builtIn))
    private val store = FakeUserSites()
    private val kept = MutableStateFlow<Set<ThreadKey>>(emptySet())
    private var detection: suspend () -> SiteDetection = { SiteDetection.Found(EngineKind.VICHAN) }

    private fun TestScope.model(): SiteListModel {
        val detector = SiteDetector { detection() }
        // Stands in for the real registry, which lists a saved site once it builds a provider for it.
        backgroundScope.launch {
            store.sites.collect { saved ->
                registry.sites.value =
                    listOf(builtIn) +
                    saved.filter { it.engine != EngineKind.WAKABA }.map { FakeSite(it.id.value) }
            }
        }
        return SiteListModel(
            store,
            registry,
            AddSiteUseCase(registry, store, detector),
            kept,
            backgroundScope,
        )
    }

    @Test
    fun `adding a site lists it and says so`() =
        runTest(UnconfinedTestDispatcher()) {
            val model = model()

            model.add("https://Example.org")

            val state = model.state.value
            assertThat(state.sites)
                .containsExactly(SiteListEntry(ProviderId("site:example.org"), "example.org", EngineKind.VICHAN, true))
            assertThat(state.message).isEqualTo("Added example.org (vichan).")
            assertThat(state.adding).isFalse()
            model.clearMessage()
            assertThat(model.state.value.message).isNull()
        }

    @Test
    fun `sites are listed by host, and one this build can't read is still listed`() =
        runTest(UnconfinedTestDispatcher()) {
            val model = model()
            store.add(UserSite(address("zeta.org"), EngineKind.LYNXCHAN))
            store.add(UserSite(address("alpha.org"), EngineKind.WAKABA))

            assertThat(
                model.state.value.sites
                    .map { it.host to it.readable },
            ).containsExactly("alpha.org" to false, "zeta.org" to true)
                .inOrder()
        }

    @Test
    fun `while a site is being looked at, another add waits`() =
        runTest(UnconfinedTestDispatcher()) {
            val answer = CompletableDeferred<SiteDetection>()
            var looks = 0
            detection = {
                looks++
                answer.await()
            }
            val model = model()

            model.add("example.org")
            assertThat(model.state.value.adding).isTrue()
            model.add("other.org")
            assertThat(looks).isEqualTo(1)

            answer.complete(SiteDetection.Unreachable)
            assertThat(model.state.value.adding).isFalse()
            assertThat(model.state.value.message)
                .isEqualTo("Couldn't reach this site. Check the address and your connection.")
            assertThat(model.state.value.sites).isEmpty()
        }

    @Test
    fun `two engines answering asks the reader to pick, and the pick is added`() =
        runTest(UnconfinedTestDispatcher()) {
            detection = { SiteDetection.Ambiguous(listOf(EngineKind.VICHAN, EngineKind.LYNXCHAN)) }
            val model = model()

            model.add("example.org")
            val choice = model.state.value.choice
            assertThat(choice?.engines).containsExactly(EngineKind.VICHAN, EngineKind.LYNXCHAN)
            assertThat(model.state.value.message).isNull()

            // Only an engine that answered can be picked.
            model.pick(EngineKind.WAKABA)
            assertThat(store.sites.value).isEmpty()

            model.pick(EngineKind.LYNXCHAN)
            assertThat(store.sites.value).containsExactly(UserSite(address("example.org"), EngineKind.LYNXCHAN))
            assertThat(model.state.value.choice).isNull()
        }

    @Test
    fun `cancelling the pick adds nothing`() =
        runTest(UnconfinedTestDispatcher()) {
            detection = { SiteDetection.Ambiguous(listOf(EngineKind.VICHAN, EngineKind.LYNXCHAN)) }
            val model = model()

            model.add("example.org")
            model.cancelChoice()
            model.pick(EngineKind.VICHAN)

            assertThat(model.state.value.choice).isNull()
            assertThat(store.sites.value).isEmpty()
        }

    @Test
    fun `refusals are explained`() =
        runTest(UnconfinedTestDispatcher()) {
            val model = model()
            val cases =
                mapOf(
                    "http://example.org" to "Only https:// addresses can be added.",
                    "10.0.0.1" to "Use the site's name, not an IP address.",
                    "printer.local" to "Sites on your own network can't be added.",
                    "abc.onion" to ".onion sites can't be added.",
                    "boards.4chan.org" to "This site is already built in.",
                )
            cases.forEach { (input, message) ->
                model.add(input)
                assertThat(model.state.value.message).isEqualTo(message)
            }
        }

    @Test
    fun `every way a look can fail has its own message`() =
        runTest(UnconfinedTestDispatcher()) {
            val model = model()
            val cases =
                mapOf(
                    SiteDetection.Blocked to "This site asks for a browser check, so Orbin can't read it.",
                    SiteDetection.Redirected("elsewhere.org") to
                        "This address sends you to elsewhere.org. Add that address instead.",
                    SiteDetection.NotAnImageboard to "This site doesn't look like an image board Orbin can read.",
                )
            cases.forEach { (found, message) ->
                detection = { found }
                model.add("example.org")
                assertThat(model.state.value.message).isEqualTo(message)
            }
        }

    @Test
    fun `a failure to save is reported, not thrown`() =
        runTest(UnconfinedTestDispatcher()) {
            val model = model()
            store.failWrites = true

            model.add("example.org")
            assertThat(model.state.value.message).isEqualTo(SiteListMessages.SAVE_FAILED)
            assertThat(model.state.value.adding).isFalse()
        }

    @Test
    fun `removing a site keeps its threads, which offer adding it again`() =
        runTest(UnconfinedTestDispatcher()) {
            val model = model()
            model.add("example.org")
            kept.value =
                setOf(
                    ThreadKey(ProviderId("site:example.org"), BoardId("b"), ThreadId(1)),
                    ThreadKey(ProviderId("site:example.org"), BoardId("b"), ThreadId(2)),
                    ThreadKey(ProviderId("fourchan"), BoardId("g"), ThreadId(3)),
                )
            assertThat(model.state.value.removedHosts).isEmpty()

            model.remove(ProviderId("site:example.org"))
            assertThat(model.state.value.sites).isEmpty()
            assertThat(model.state.value.removedHosts).containsExactly("example.org")

            model.add(
                model.state.value.removedHosts
                    .single(),
            )
            assertThat(model.state.value.removedHosts).isEmpty()
            assertThat(
                model.state.value.sites
                    .map { it.host },
            ).containsExactly("example.org")
        }

    @Test
    fun `a failure to remove is reported`() =
        runTest(UnconfinedTestDispatcher()) {
            val model = model()
            model.add("example.org")
            store.failWrites = true

            model.remove(ProviderId("site:example.org"))

            assertThat(model.state.value.message).isEqualTo(SiteListMessages.SAVE_FAILED)
            assertThat(model.state.value.sites).hasSize(1)
        }
}

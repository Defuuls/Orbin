@file:OptIn(ExperimentalCoroutinesApi::class)

package com.orbin.presentation

import androidx.lifecycle.viewModelScope
import com.orbin.core.common.concurrent.FanOut
import com.orbin.core.common.result.DataError
import com.orbin.presentation.copy.MessageKey
import com.orbin.presentation.state.ScreenState
import com.orbin.presentation.state.toUiError
import com.orbin.provider.api.ImageBoardProvider
import com.orbin.provider.api.ProviderException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.test.advanceUntilIdle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

class ScreenViewModelTest {
    @Test
    fun followsTheLiveSiteListAndReloadsWhenItChanges() =
        runOnMain {
            val registry = FakeSiteRegistry(listOf(FakeSite("a", name = "Alpha")))
            var calls = 0
            val model =
                ProbeViewModel(registry) { site ->
                    calls += 1
                    site.metadata.displayName
                }
            advanceUntilIdle()
            assertEquals(listOf("Alpha"), model.content().data)
            assertEquals(1, calls)

            registry.setSites(listOf(FakeSite("a", name = "Alpha"), FakeSite("b", name = "Beta")))
            advanceUntilIdle()
            assertEquals(listOf("Alpha", "Beta"), model.content().data)
            assertEquals(3, calls)
        }

    @Test
    fun partialFailuresKeepEveryFailedSite() =
        runOnMain {
            val registry = FakeSiteRegistry(listOf(FakeSite("ok", name = "Ok"), FakeSite("bad", name = "Bad")))
            val model =
                ProbeViewModel(registry) { site ->
                    if (site.metadata.id.value == "bad") throw ProviderException.Blocked()
                    site.metadata.displayName
                }
            advanceUntilIdle()
            val content = model.content()
            assertEquals(listOf("Ok"), content.data)
            assertEquals(1, content.partialFailures.size)
            assertEquals(
                MessageKey.ERROR_BLOCKED_DETAIL,
                content.partialFailures
                    .single()
                    .error.detail,
            )
            assertEquals("Bad", content.partialFailures.single().siteName)
        }

    @Test
    fun everySiteFailingStillListsEachFailure() =
        runOnMain {
            val registry =
                FakeSiteRegistry(
                    listOf(
                        FakeSite("one", name = "One"),
                        FakeSite("two", name = "Two"),
                    ),
                )
            val model =
                ProbeViewModel(registry) { site ->
                    if (site.metadata.id.value == "one") {
                        throw ProviderException.UnknownSite(site.metadata.id)
                    }
                    throw ProviderException.Network("offline")
                }
            advanceUntilIdle()
            val content = model.content()
            assertTrue(content.data.isEmpty())
            assertEquals(2, content.partialFailures.size)
            assertEquals(MessageKey.ERROR_UNKNOWN_SITE_DETAIL, content.partialFailures[0].error.detail)
            assertEquals(MessageKey.ERROR_NETWORK_DNS_HINT, content.partialFailures[1].error.hint)
        }

    @Test
    fun noSitesIsEmpty() =
        runOnMain {
            val model = ProbeViewModel(FakeSiteRegistry(emptyList())) { it.metadata.displayName }
            advanceUntilIdle()
            val empty = assertIs<ScreenState.Empty>(model.state.value)
            assertEquals(MessageKey.EMPTY_NO_SITES, empty.reason)
            assertTrue(empty.reason.text().isNotBlank())
        }

    @Test
    fun aSiteThatRunsOutOfTimeIsAPartialFailureOnTheTestClock() =
        runOnMain {
            val model =
                ProbeViewModel(FakeSiteRegistry(listOf(FakeSite("slow", name = "Slow")))) {
                    delay(FanOut.PER_SITE_TIMEOUT + 5.seconds)
                    "late"
                }
            advanceUntilIdle()
            val failure = model.content().partialFailures.single()
            assertEquals("Slow", failure.siteName)
            assertEquals(MessageKey.ERROR_TIMEOUT_TITLE, failure.error.title)
            assertEquals(MessageKey.ERROR_NETWORK_DNS_HINT, failure.error.hint)
        }

    @Test
    fun refreshKeepsContentAndThenReplacesIt() =
        runOnMain {
            val first = CompletableDeferred<String>()
            val second = CompletableDeferred<String>()
            var calls = 0
            val model =
                ProbeViewModel(FakeSiteRegistry(listOf(FakeSite("a")))) {
                    calls += 1
                    if (calls == 1) first.await() else second.await()
                }
            first.complete("one")
            advanceUntilIdle()
            assertEquals(listOf("one"), model.content().data)

            model.onIntent(ProbeIntent.Refresh)
            assertTrue(model.content().refreshing)
            second.complete("two")
            advanceUntilIdle()
            val done = model.content()
            assertEquals(listOf("two"), done.data)
            assertTrue(!done.refreshing)
        }

    @Test
    fun failIntentMovesToFailed() =
        runOnMain {
            val model =
                ProbeViewModel(FakeSiteRegistry(listOf(FakeSite("a", name = "Alpha")))) {
                    it.metadata.displayName
                }
            advanceUntilIdle()
            model.onIntent(ProbeIntent.Fail)
            advanceUntilIdle()
            val failed = assertIs<ScreenState.Failed>(model.state.value)
            assertEquals(MessageKey.ERROR_OFFLINE_TITLE, failed.error.title)
            assertEquals(MessageKey.ERROR_NETWORK_DNS_HINT, failed.error.hint)
        }
}

private sealed interface ProbeIntent {
    data object Refresh : ProbeIntent

    data object Fail : ProbeIntent
}

private class ProbeViewModel(
    registry: FakeSiteRegistry,
    load: suspend (ImageBoardProvider) -> String,
) : ScreenViewModel<List<String>, ProbeIntent>(registry) {
    private val fanOut = followSites(MessageKey.EMPTY_NO_SITES, load)
    private val forced = MutableStateFlow<ScreenState<List<String>>?>(null)

    override val state: StateFlow<ScreenState<List<String>>> =
        combine(fanOut.state, forced) { loaded, override -> override ?: loaded }
            .stateIn(viewModelScope, SharingStarted.Eagerly, ScreenState.Loading)

    override fun onIntent(intent: ProbeIntent) {
        when (intent) {
            ProbeIntent.Refresh -> {
                forced.value = null
                fanOut.refresh()
            }
            ProbeIntent.Fail ->
                forced.value = ScreenState.Failed(DataError.Offline().toUiError())
        }
    }
}

private fun ProbeViewModel.content(): ScreenState.Content<List<String>> =
    assertIs<ScreenState.Content<List<String>>>(state.value)

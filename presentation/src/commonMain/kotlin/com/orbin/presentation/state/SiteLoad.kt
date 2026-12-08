package com.orbin.presentation.state

import com.orbin.core.common.concurrent.FanOut
import com.orbin.core.common.concurrent.FanOutOutcome
import com.orbin.presentation.copy.MessageKey
import com.orbin.provider.api.ImageBoardProvider
import com.orbin.provider.api.ProviderRegistry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Loads every current site through [FanOut], following [ProviderRegistry.providers] rather than a
 * fixed list. Each [FanOutOutcome.Failed] becomes a [PartialFailure] on the content state, in site
 * order, including when every site fails. [ScreenState.Empty] is only for a reader with no sites.
 * [ScreenState.Failed] is for a load that is not a fan-out.
 */
class SiteFanOut<T>(
    private val sites: ProviderRegistry,
    scope: CoroutineScope,
    private val emptyReason: MessageKey,
    private val load: suspend (ImageBoardProvider) -> T,
) {
    private val stateFlow = MutableStateFlow<ScreenState<List<T>>>(ScreenState.Loading)
    val state: StateFlow<ScreenState<List<T>>> = stateFlow.asStateFlow()
    private val generation = MutableStateFlow(0)

    init {
        scope.launch {
            combine(sites.providers, generation) { listed, _ -> listed }
                .collectLatest { listed -> reload(listed) }
        }
    }

    /** Asks the current sites again. Content stays on screen with [ScreenState.Content.refreshing]. */
    fun refresh() {
        generation.value += 1
    }

    private suspend fun reload(listed: List<ImageBoardProvider>) {
        val shown = stateFlow.value
        if (shown is ScreenState.Content) {
            stateFlow.value = shown.copy(refreshing = true)
        }
        stateFlow.value =
            if (listed.isEmpty()) {
                ScreenState.Empty(emptyReason)
            } else {
                FanOut.run(listed) { site -> load(site) }.toScreenState()
            }
    }
}

/** Folds one [FanOut] result. Failures stay in order and are not dropped when nothing succeeded. */
fun <T> List<FanOutOutcome<ImageBoardProvider, T>>.toScreenState(): ScreenState<List<T>> {
    val data = mapNotNull { (it as? FanOutOutcome.Done)?.value }
    val failures = filterIsInstance<FanOutOutcome.Failed<ImageBoardProvider>>().map { it.toPartialFailure() }
    return ScreenState.Content(data = data, partialFailures = failures)
}

private fun FanOutOutcome.Failed<ImageBoardProvider>.toPartialFailure(): PartialFailure =
    PartialFailure(
        siteId = site.metadata.id,
        siteName = site.metadata.displayName,
        error = error.toUiError(),
    )

package com.orbin.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.orbin.presentation.copy.MessageKey
import com.orbin.presentation.state.ScreenState
import com.orbin.presentation.state.SiteFanOut
import com.orbin.provider.api.ImageBoardProvider
import com.orbin.provider.api.ProviderRegistry
import kotlinx.coroutines.flow.StateFlow

/**
 * Base for a screen ViewModel. [state] is the only place screen state lives, and [onIntent] is the
 * only way in. [followSites] reads [ProviderRegistry.providers] and loads through [SiteFanOut].
 */
abstract class ScreenViewModel<S, I>(
    protected val sites: ProviderRegistry,
) : ViewModel() {
    abstract val state: StateFlow<ScreenState<S>>

    abstract fun onIntent(intent: I)

    protected fun <T> followSites(
        emptyReason: MessageKey,
        load: suspend (ImageBoardProvider) -> T,
    ): SiteFanOut<T> = SiteFanOut(sites, viewModelScope, emptyReason, load)
}

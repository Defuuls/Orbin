package com.orbin.ios

import com.orbin.core.model.ProviderId
import com.orbin.domain.sites.SiteListModel
import com.orbin.domain.sites.keptThreadKeys
import com.orbin.provider.api.EngineKind
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach

/**
 * The iOS "Your Sites" page's bridge to the shared [SiteListModel], so it behaves exactly as Android's:
 * SwiftUI draws [NativeSitesState] and forwards taps here.
 */
object NativeSitesController {
    private val model by lazy {
        SiteListModel(
            AppGraph.userSites,
            AppGraph.providerRegistry,
            AppGraph.addSite,
            keptThreadKeys(AppGraph.bookmarks, AppGraph.history),
            AppGraph.scope,
        ).also { model ->
            model.state.onEach { state -> listener?.invoke(state.toNative()) }.launchIn(AppGraph.scope)
        }
    }

    @kotlin.concurrent.Volatile
    private var listener: ((NativeSitesState) -> Unit)? = null

    /** Calls [onChange] with the page's state now and after every change, on a background thread. */
    fun observe(onChange: (NativeSitesState) -> Unit) {
        listener = onChange
        onChange(model.state.value.toNative())
    }

    fun add(input: String) = model.add(input)

    fun pick(engineId: String) {
        EngineKind.entries.firstOrNull { it.name == engineId }?.let(model::pick)
    }

    fun cancelChoice() = model.cancelChoice()

    fun remove(id: String) = model.remove(ProviderId(id))

    fun clearMessage() = model.clearMessage()
}

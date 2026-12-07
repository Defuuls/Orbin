package com.orbin.data.provider

import com.orbin.core.model.ProviderId
import com.orbin.provider.api.ImageBoardProvider
import com.orbin.provider.api.InstrumentedImageBoardProvider
import com.orbin.provider.api.ProviderDiagnostics
import com.orbin.provider.api.ProviderRegistry

/**
 * [ProviderRegistry] backed by a set of providers.
 *
 * Every provider is wrapped once at this seam with contract validation and privacy-safe timing
 * diagnostics, so features and repositories get the same behavior without engine-specific
 * instrumentation code. Media is passed through as the site serves it: the app adds no covers.
 */
class ProviderRegistryImpl(
    providers: Set<ImageBoardProvider>,
    diagnostics: ProviderDiagnostics,
) : ProviderRegistry {
    private val providers: List<ImageBoardProvider> =
        providers
            .map { InstrumentedImageBoardProvider(it, diagnostics) }
            .sortedBy { it.metadata.displayName }

    private val byId: Map<ProviderId, ImageBoardProvider> =
        this.providers.associateBy { it.metadata.id }

    override fun all(): List<ImageBoardProvider> = providers

    override fun get(id: ProviderId): ImageBoardProvider? = byId[id]

    override fun default(): ImageBoardProvider =
        providers.firstOrNull() ?: error("No image board providers are registered")
}

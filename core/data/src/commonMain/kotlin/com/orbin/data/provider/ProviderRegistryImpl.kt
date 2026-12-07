package com.orbin.data.provider

import com.orbin.core.model.ProviderId
import com.orbin.provider.api.ImageBoardProvider
import com.orbin.provider.api.InstrumentedImageBoardProvider
import com.orbin.provider.api.ProviderDiagnostics
import com.orbin.provider.api.ProviderRegistry
import com.orbin.provider.api.UriParts
import com.orbin.provider.api.UserSite
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach

/**
 * The live list of sites: the built-in ones, then those the reader added ([userSites]), each in
 * display order.
 *
 * Every provider is wrapped once with contract validation and privacy-safe timing diagnostics, then
 * with the built-in content filter ([ContentPolicyProvider]), so features and repositories get the
 * same behavior for every engine. A reader-added site's provider is built by [buildUserSite] when it
 * first appears and kept while it stays in the list, so its wrappers are not rebuilt on every
 * change. A reader-added site on a built-in site's host, or on an engine no provider can read, is
 * left out. Media is otherwise passed through as the site serves it: the app adds no covers.
 */
class ProviderRegistryImpl(
    builtIns: Set<ImageBoardProvider>,
    private val diagnostics: ProviderDiagnostics,
    userSites: Flow<List<UserSite>>? = null,
    scope: CoroutineScope? = null,
    private val buildUserSite: (UserSite) -> ImageBoardProvider? = { null },
) : ProviderRegistry {
    private val builtIn: List<ImageBoardProvider> = builtIns.map(::wrap).sortedBy { it.metadata.displayName }

    private val builtInIds: Set<ProviderId> = builtIn.map { it.metadata.id }.toSet()

    private val builtInHosts: Set<String> =
        builtIn
            .mapNotNull {
                UriParts.parse(it.metadata.baseUrl)?.host?.lowercase()
            }.toSet()

    private var built: Map<UserSite, ImageBoardProvider> = emptyMap()

    private val current = MutableStateFlow(builtIn)

    override val providers: StateFlow<List<ImageBoardProvider>> = current.asStateFlow()

    init {
        if (userSites != null) {
            requireNotNull(scope) { "A scope is needed to follow the reader's sites" }
            userSites.onEach(::update).launchIn(scope)
        }
    }

    /** Rebuilds the list for [sites], reusing the providers of sites that were already there. */
    internal fun update(sites: List<UserSite>) {
        val accepted = sites.distinctBy { it.id }.filter { it.id !in builtInIds && it.address.host !in builtInHosts }
        val next =
            accepted
                .mapNotNull { site ->
                    (built[site] ?: buildUserSite(site)?.let(::wrap))?.let { site to it }
                }.toMap()
        built = next
        current.value = builtIn + next.values.sortedBy { it.metadata.displayName }
    }

    override fun all(): List<ImageBoardProvider> = current.value

    override fun get(id: ProviderId): ImageBoardProvider? = current.value.firstOrNull { it.metadata.id == id }

    override fun default(): ImageBoardProvider =
        builtIn.firstOrNull() ?: error("No image board providers are registered")

    private fun wrap(provider: ImageBoardProvider): ImageBoardProvider =
        ContentPolicyProvider(InstrumentedImageBoardProvider(provider, diagnostics))
}

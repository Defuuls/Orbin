package com.orbin.provider.api

import com.orbin.core.model.ProviderId
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf

/**
 * The sites the app can read right now: the built-in ones, then those the reader added. Sites can
 * be added and removed while the app runs, so code that lists sites follows [providers]; a lookup
 * by id ([get]) reads the current list and returns null for a site that has been removed.
 */
interface ProviderRegistry {
    /**
     * The current sites, in display order, updated when the reader adds or removes one. The default
     * suits a registry whose sites never change, such as a test fake.
     */
    val providers: StateFlow<List<ImageBoardProvider>> get() = MutableStateFlow(all()).asStateFlow()

    /** All sites right now, in display order. */
    fun all(): List<ImageBoardProvider>

    /** The site with [id], or null if there is none (any more). */
    fun get(id: ProviderId): ImageBoardProvider?

    /** The app's default site: the first built-in one. */
    fun default(): ImageBoardProvider
}

/**
 * The site with [id], or [ProviderException.UnknownSite] if it is not in the list (for example a
 * site the reader removed, whose bookmarks and history are kept).
 */
fun ProviderRegistry.require(id: ProviderId): ImageBoardProvider = get(id) ?: throw ProviderException.UnknownSite(id)

/**
 * Follows [perSite] for every current site and emits the values together, in site order. When the
 * reader adds or removes a site, the per-site flows are rebuilt over the new list; with no sites it
 * emits an empty list (a plain `combine` over no flows would never emit).
 */
@OptIn(ExperimentalCoroutinesApi::class)
inline fun <reified T> ProviderRegistry.combinePerSite(
    crossinline perSite: (ImageBoardProvider) -> Flow<T>,
): Flow<List<T>> =
    providers.flatMapLatest { sites ->
        if (sites.isEmpty()) flowOf(emptyList()) else combine(sites.map { perSite(it) }) { it.toList() }
    }

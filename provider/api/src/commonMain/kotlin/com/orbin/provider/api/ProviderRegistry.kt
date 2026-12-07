package com.orbin.provider.api

import com.orbin.core.model.ProviderId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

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

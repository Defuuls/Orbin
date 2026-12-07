package com.orbin.feature.home

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.orbin.core.model.ProviderId
import com.orbin.provider.api.ImageBoardProvider
import com.orbin.provider.api.ProviderRegistry
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

internal data class FeedSiteOption(
    val id: String,
    val label: String,
)

/** Filtering Home never changes the independently selected site in the Boards directory. */
@HiltViewModel
internal class FeedSiteSwitcherViewModel
    @Inject
    constructor(
        private val registry: ProviderRegistry,
        private val savedStateHandle: SavedStateHandle,
    ) : ViewModel() {
        /** The sites to filter by, following the reader adding and removing sites. */
        val sites: StateFlow<ImmutableList<FeedSiteOption>> =
            registry.providers
                .map { providers -> providers.toOptions() }
                .stateIn(viewModelScope, SharingStarted.Eagerly, registry.all().toOptions())

        /** Null selects the combined feed; the selected source survives process recreation. */
        val activeProviderId: StateFlow<String?> =
            combine(savedStateHandle.getStateFlow<String?>(SITE_FILTER_KEY, null), sites) { id, current ->
                // A site the reader removed falls back to the combined feed.
                id?.takeIf { selected -> current.any { it.id == selected } }
            }.stateIn(viewModelScope, SharingStarted.Eagerly, savedStateHandle[SITE_FILTER_KEY])

        val favoritesOnly: StateFlow<Boolean> = savedStateHandle.getStateFlow(FAVORITES_FILTER_KEY, false)

        fun selectFavorites() {
            savedStateHandle[SITE_FILTER_KEY] = null
            savedStateHandle[FAVORITES_FILTER_KEY] = true
        }

        fun selectSite(id: String?) {
            if (id != null && registry.get(ProviderId(id)) == null) return
            savedStateHandle[FAVORITES_FILTER_KEY] = false
            savedStateHandle[SITE_FILTER_KEY] = id
        }

        private fun List<ImageBoardProvider>.toOptions(): ImmutableList<FeedSiteOption> =
            map { provider ->
                FeedSiteOption(id = provider.metadata.id.value, label = provider.metadata.displayName)
            }.toImmutableList()

        private companion object {
            const val FAVORITES_FILTER_KEY = "homeFavoritesFilter"
            const val SITE_FILTER_KEY = "homeSiteFilter"
        }
    }

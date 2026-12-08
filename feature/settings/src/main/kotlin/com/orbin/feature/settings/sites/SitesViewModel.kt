package com.orbin.feature.settings.sites

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.orbin.core.model.ProviderId
import com.orbin.domain.repository.BookmarkRepository
import com.orbin.domain.repository.HistoryRepository
import com.orbin.domain.repository.UserSiteRepository
import com.orbin.domain.sites.AddSiteUseCase
import com.orbin.domain.sites.SiteListModel
import com.orbin.domain.sites.SiteListState
import com.orbin.domain.sites.keptThreadKeys
import com.orbin.provider.api.EngineKind
import com.orbin.provider.api.ProviderRegistry
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

/** The "Your sites" page: the shared [SiteListModel], kept for the page's lifetime. */
@HiltViewModel
class SitesViewModel
    @Inject
    constructor(
        sites: UserSiteRepository,
        registry: ProviderRegistry,
        addSite: AddSiteUseCase,
        bookmarks: BookmarkRepository,
        history: HistoryRepository,
    ) : ViewModel() {
        private val model =
            SiteListModel(sites, registry, addSite, keptThreadKeys(bookmarks, history), viewModelScope)

        val state: StateFlow<SiteListState> = model.state

        fun add(input: String) = model.add(input)

        fun pick(engine: EngineKind) = model.pick(engine)

        fun cancelChoice() = model.cancelChoice()

        fun remove(id: ProviderId) = model.remove(id)

        fun clearMessage() = model.clearMessage()
    }

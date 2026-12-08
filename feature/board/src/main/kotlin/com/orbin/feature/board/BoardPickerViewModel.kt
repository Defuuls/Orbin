package com.orbin.feature.board

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.orbin.core.common.concurrent.FanOut
import com.orbin.core.model.Board
import com.orbin.core.model.ProviderId
import com.orbin.core.model.matchesFilterTokens
import com.orbin.domain.repository.BoardRepository
import com.orbin.domain.repository.SettingsRepository
import com.orbin.provider.api.ProviderMetadata
import com.orbin.provider.api.ProviderRegistry
import com.orbin.provider.api.combinePerSite
import com.orbin.uinext.components.ReaderBoardOption
import com.orbin.uinext.components.sourceLabel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Cached board choices retain provider identity when board paths are shared by several sites. */
@HiltViewModel
class BoardPickerViewModel
    @Inject
    constructor(
        private val boards: BoardRepository,
        private val registry: ProviderRegistry,
        settings: SettingsRepository,
    ) : ViewModel() {
        /** Every current site's cached boards, following the reader adding and removing sites. */
        private val cachedBoards =
            registry
                .combinePerSite { site ->
                    boards.observeBoards(site.metadata.id).map { entries ->
                        entries.map { SiteBoard(site.metadata, it) }
                    }
                }.map { entries -> entries.flatten() }

        val options =
            cachedBoards
                .combine(settings.settings) { entries, _ ->
                    entries
                        .filterNot { it.board.matchesFilterTokens(emptySet()) }
                        .map { entry ->
                            ReaderBoardOption(
                                entry.provider.id.value,
                                sourceLabel(entry.provider.displayName),
                                entry.board.id.value,
                                entry.board.title,
                            )
                        }
                }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

        fun refresh() {
            val sites = registry.all()
            viewModelScope.launch { FanOut.run(sites) { site -> boards.refreshBoards(site.metadata.id) } }
        }

        fun boardWebUrl(
            providerId: String,
            boardId: String,
        ): String? {
            val site = registry.get(ProviderId(providerId)) ?: return null
            val root = if (providerId == "fourchan") "https://boards.4chan.org" else site.metadata.baseUrl.trimEnd('/')
            return "$root/$boardId/"
        }
    }

private data class SiteBoard(
    val provider: ProviderMetadata,
    val board: Board,
)

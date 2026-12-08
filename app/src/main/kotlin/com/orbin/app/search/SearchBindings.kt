package com.orbin.app.search

import androidx.compose.runtime.staticCompositionLocalOf
import com.orbin.domain.repository.BoardPreferencesRepository
import com.orbin.domain.repository.BoardRepository
import com.orbin.domain.repository.SearchRepository
import com.orbin.domain.repository.SettingsRepository
import com.orbin.provider.api.ProviderRegistry

/** What the shared search screen reads. The host supplies it; the screen does not build it. */
data class SearchBindings(
    val search: SearchRepository,
    val boards: BoardRepository,
    val preferences: BoardPreferencesRepository,
    val settings: SettingsRepository,
    val sites: ProviderRegistry,
)

val LocalSearchBindings =
    staticCompositionLocalOf<SearchBindings> {
        error("Search bindings were not provided")
    }

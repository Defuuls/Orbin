package com.orbin.presentation.catalog

import com.orbin.core.model.AppSettings
import com.orbin.core.model.BoardId
import com.orbin.core.model.CatalogMode
import com.orbin.core.model.CatalogRequest
import com.orbin.core.model.CatalogSort
import com.orbin.core.model.CatalogThread
import com.orbin.core.model.ProviderId
import com.orbin.domain.repository.SettingsRepository
import com.orbin.provider.api.ProviderException
import com.orbin.provider.api.ProviderRegistry
import kotlinx.coroutines.flow.Flow

/** The threads of one board. The host supplies this; tests supply a list. */
fun interface CatalogLoader {
    suspend fun load(
        provider: ProviderId,
        board: BoardId,
        sort: CatalogSort,
    ): List<CatalogThread>
}

/** Reads the live registry, so a removed site fails as an unknown site rather than a blank page. */
class RegistryCatalogLoader(
    private val registry: ProviderRegistry,
) : CatalogLoader {
    override suspend fun load(
        provider: ProviderId,
        board: BoardId,
        sort: CatalogSort,
    ): List<CatalogThread> {
        val site = registry.get(provider) ?: throw ProviderException.UnknownSite(provider)
        return site.getCatalog(CatalogRequest(provider, board, sort = sort))
    }
}

/** The settings the catalog reads and the one it writes. */
interface CatalogPreferences {
    val settings: Flow<AppSettings>

    suspend fun setCatalogMode(mode: CatalogMode)
}

class RepositoryCatalogPreferences(
    private val repository: SettingsRepository,
) : CatalogPreferences {
    override val settings: Flow<AppSettings> = repository.settings

    override suspend fun setCatalogMode(mode: CatalogMode) {
        repository.setCatalogMode(mode)
    }
}

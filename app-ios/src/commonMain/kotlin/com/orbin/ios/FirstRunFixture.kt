package com.orbin.ios

import com.orbin.core.common.result.DataError
import com.orbin.core.common.result.OrbinResult
import com.orbin.core.model.Board
import com.orbin.core.model.ProviderId
import com.orbin.domain.repository.BoardRepository
import com.orbin.provider.api.ImageBoardProvider
import com.orbin.provider.api.ProviderRegistry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/**
 * The sites and board list first run reads. A UI-test launch with the bundled directory uses the
 * fixture, so the board list does not touch the network. Every other launch keeps the live ones.
 */
internal fun firstRunRegistry(
    bundledDirectory: Boolean,
    live: ProviderRegistry,
    fixtureSites: List<ImageBoardProvider>,
): ProviderRegistry = if (bundledDirectory) FixtureRegistry(fixtureSites) else live

internal fun firstRunBoardRepository(
    bundledDirectory: Boolean,
    live: BoardRepository,
    fixtureSites: List<ImageBoardProvider>,
): BoardRepository = if (bundledDirectory) FixtureBoardRepository(fixtureSites) else live

private class FixtureRegistry(
    private val sites: List<ImageBoardProvider>,
) : ProviderRegistry {
    override fun all(): List<ImageBoardProvider> = sites

    override fun get(id: ProviderId): ImageBoardProvider? = sites.firstOrNull { it.metadata.id == id }

    override fun default(): ImageBoardProvider = sites.first()
}

private class FixtureBoardRepository(
    private val sites: List<ImageBoardProvider>,
) : BoardRepository {
    override fun observeBoards(provider: ProviderId): Flow<List<Board>> = flow { emit(load(provider)) }

    @Suppress("TooGenericExceptionCaught")
    override suspend fun refreshBoards(provider: ProviderId): OrbinResult<List<Board>> =
        try {
            OrbinResult.Success(load(provider))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            OrbinResult.Failure(DataError.Unknown())
        }

    private suspend fun load(provider: ProviderId): List<Board> {
        val site = sites.firstOrNull { it.metadata.id == provider } ?: return emptyList()
        return site.getBoards()
    }
}

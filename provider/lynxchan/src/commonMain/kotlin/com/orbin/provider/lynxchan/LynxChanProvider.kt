package com.orbin.provider.lynxchan

import com.orbin.core.model.Board
import com.orbin.core.model.BoardId
import com.orbin.core.model.CatalogRequest
import com.orbin.core.model.CatalogSort
import com.orbin.core.model.CatalogThread
import com.orbin.core.model.Thread
import com.orbin.core.model.ThreadId
import com.orbin.core.model.comparator
import com.orbin.provider.api.EngineKind
import com.orbin.provider.api.ImageBoardProvider
import com.orbin.provider.api.ProviderCapabilities
import com.orbin.provider.api.ProviderException
import com.orbin.provider.api.ProviderMetadata
import com.orbin.provider.common.providerCall
import com.orbin.provider.lynxchan.api.LynxChanApi
import kotlinx.coroutines.CoroutineDispatcher

/**
 * [ImageBoardProvider] for LynxChan engines. A single instance targets one [LynxChanSite];
 * multiple sites = multiple registered providers. The provider talks to the engine
 * through [LynxChanApi] and maps all transport failures to the [ProviderException] contract,
 * so callers never see Ktor types.
 */
class LynxChanProvider(
    private val site: LynxChanSite,
    private val api: LynxChanApi,
    private val ioDispatcher: CoroutineDispatcher,
) : ImageBoardProvider {
    private val mapper = LynxChanMapper(site)

    override val metadata: ProviderMetadata =
        ProviderMetadata(
            id = site.providerId,
            displayName = site.displayName,
            baseUrl = site.siteUrl,
            engine = EngineKind.LYNXCHAN,
            isNsfwByDefault = site.nsfwByDefault,
            mediaHosts = site.allowedMediaHosts,
        )

    override val capabilities: ProviderCapabilities =
        ProviderCapabilities(
            supportsBoardList = true,
            supportsCatalog = true,
            supportsThreads = true,
            supportsSearch = false,
            // catalog.json returns every active thread on the board at once; app-side paging slices it.
            supportsCatalogPaging = true,
            supportedSortOptions =
                setOf(
                    CatalogSort.BUMP_ORDER,
                    CatalogSort.OLDEST,
                    CatalogSort.CREATION_DATE,
                    CatalogSort.REPLY_COUNT,
                    CatalogSort.IMAGE_COUNT,
                    CatalogSort.LAST_REPLY,
                    CatalogSort.SUBJECT,
                ),
        )

    override suspend fun getBoards(): List<Board> = call { mapper.mapBoards(api.boards()) }

    override suspend fun getCatalog(request: CatalogRequest): List<CatalogThread> =
        call {
            val threads = mapper.mapCatalog(request.board, api.catalog(request.board.value))
            threads.sortedWith(request.sort.comparator())
        }

    override suspend fun getThread(
        board: BoardId,
        thread: ThreadId,
    ): Thread =
        call {
            mapper.mapThread(board, api.thread(board.value, thread.value))
        }

    private suspend fun <T> call(block: suspend () -> T): T = providerCall(ioDispatcher, block)
}

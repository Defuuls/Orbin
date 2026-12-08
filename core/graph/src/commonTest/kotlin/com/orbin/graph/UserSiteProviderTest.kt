package com.orbin.graph

import com.orbin.core.model.BoardId
import com.orbin.core.model.CatalogRequest
import com.orbin.core.model.ThreadId
import com.orbin.provider.api.EngineKind
import com.orbin.provider.api.SiteAddress
import com.orbin.provider.api.UserSite
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class UserSiteProviderTest {
    private val requested = mutableListOf<String>()
    private val client =
        HttpClient(
            MockEngine { request ->
                requested += request.url.toString()
                // Every request fails; only the address asked for matters here.
                respond("", HttpStatusCode.NotFound)
            },
        )
    private val address = (SiteAddress.parse("example.org") as SiteAddress.Parsed.Valid).address

    private fun provider(engine: EngineKind) =
        userSiteProvider(UserSite(address, engine), client, dispatcher = Dispatchers.Unconfined)

    private suspend fun attempt(block: suspend () -> Unit) {
        runCatching { block() }
    }

    @Test
    fun aVichanSiteIsReadFromItsOwnRootWithVichanThreadPaths() =
        runTest {
            val vichan = assertNotNull(provider(EngineKind.VICHAN))
            assertEquals("site:example.org", vichan.metadata.id.value)
            assertEquals("example.org", vichan.metadata.displayName)

            attempt { vichan.getBoards() }
            attempt { vichan.getCatalog(CatalogRequest(vichan.metadata.id, BoardId("b"))) }
            attempt { vichan.getThread(BoardId("b"), ThreadId(7)) }

            assertEquals(
                listOf(
                    "https://example.org/boards.json",
                    "https://example.org/b/catalog.json",
                    "https://example.org/b/res/7.json",
                ),
                requested,
            )
        }

    @Test
    fun aLynxChanSiteIsReadFromItsOwnRoot() =
        runTest {
            val lynxChan = assertNotNull(provider(EngineKind.LYNXCHAN))
            assertEquals("site:example.org", lynxChan.metadata.id.value)

            attempt { lynxChan.getBoards() }
            attempt { lynxChan.getThread(BoardId("b"), ThreadId(7)) }

            assertEquals(listOf("https://example.org/boards.js?json=1", "https://example.org/b/res/7.json"), requested)
        }

    @Test
    fun engineThatCantBeReadHasNoProvider() {
        listOf(EngineKind.GENERIC, EngineKind.TINYIB, EngineKind.FOURCHAN, EngineKind.WAKABA).forEach { engine ->
            assertNull(provider(engine), "$engine")
        }
    }

    @Test
    fun everyEngineDetectionCanFindHasAProvider() {
        assertEquals(listOf(EngineKind.VICHAN, EngineKind.LYNXCHAN), userSiteSignatures.map { it.engine })
        userSiteSignatures.forEach { signature -> assertNotNull(provider(signature.engine), "${signature.engine}") }
    }
}

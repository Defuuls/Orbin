package com.orbin.provider.lynxchan

import com.orbin.provider.api.ImageBoardProvider
import com.orbin.provider.lynxchan.api.KtorLynxChanApi
import com.orbin.provider.testing.EngineFixture
import com.orbin.provider.testing.ProviderConformanceSuite
import io.ktor.client.HttpClient
import kotlinx.coroutines.Dispatchers
import kotlinx.serialization.json.Json

/** LynxChan against the shared conformance suite. */
class LynxChanConformanceTest : ProviderConformanceSuite() {
    private val site = LynxChanSite.BbwChan

    override fun provider(client: HttpClient): ImageBoardProvider =
        LynxChanProvider(
            site,
            KtorLynxChanApi(
                client,
                site.apiBaseUrl,
                Json {
                    ignoreUnknownKeys = true
                },
            ),
            Dispatchers.Unconfined,
        )

    private val files =
        """[{"originalName":"cat.jpg","path":"/.media/abc.jpg","thumb":"/.media/t_abc",""" +
            """"mime":"image/jpeg","size":100,"width":10,"height":10}]"""

    override val fixture =
        EngineFixture(
            board = "b",
            thread = 5,
            responses =
                mapOf(
                    "/boards.js?json=1" to
                        """{"status":"ok","data":{"boards":[{"boardUri":"b","boardName":"Random"}]}}""",
                    "/b/catalog.json" to """[{"threadId":5,"subject":"Hi","markdown":"Hello","files":$files}]""",
                    "/b/res/5.json" to
                        """{"threadId":5,"subject":"Hi","markdown":"Hello","files":$files,"posts":[{"postId":6,"markdown":"Reply"}]}""",
                ),
        )
}

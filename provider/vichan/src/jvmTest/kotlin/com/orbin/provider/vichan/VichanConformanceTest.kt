package com.orbin.provider.vichan

import com.orbin.provider.api.ImageBoardProvider
import com.orbin.provider.api.UriParts
import com.orbin.provider.testing.EngineFixture
import com.orbin.provider.testing.ProviderConformanceSuite
import com.orbin.provider.vichan.api.KtorVichanApi
import io.ktor.client.HttpClient
import kotlinx.coroutines.Dispatchers
import kotlinx.serialization.json.Json

/** vichan (as configured for 4chan) against the shared conformance suite. */
class VichanConformanceTest : ProviderConformanceSuite() {
    private val site = VichanSite.Example

    override fun provider(client: HttpClient): ImageBoardProvider =
        VichanProvider(
            site,
            KtorVichanApi(client, site.apiBaseUrl, Json { ignoreUnknownKeys = true }, site.threadPath),
            Dispatchers.Unconfined,
        )

    override fun requestHosts(provider: ImageBoardProvider): Set<String> =
        setOfNotNull(UriParts.parse(site.apiBaseUrl)?.host)

    private val post =
        """{"no":7,"resto":0,"time":1,"sub":"Hi","com":"Hello",""" +
            """"tim":1700000000000,"filename":"cat","ext":".jpg","w":10,"h":10}"""

    override val fixture =
        EngineFixture(
            board = "g",
            thread = 7,
            responses =
                mapOf(
                    "/boards.json" to """{"boards":[{"board":"g","title":"Technology"}]}""",
                    "/g/catalog.json" to """[{"page":1,"threads":[$post]}]""",
                    "/g/thread/7.json" to """{"posts":[$post,{"no":8,"resto":7,"time":2,"com":"Reply"}]}""",
                ),
        )
}

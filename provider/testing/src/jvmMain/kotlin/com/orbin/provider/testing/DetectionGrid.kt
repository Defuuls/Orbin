package com.orbin.provider.testing

import com.google.common.truth.Truth.assertWithMessage
import com.orbin.provider.api.EngineKind
import com.orbin.provider.api.EngineSignature
import com.orbin.provider.api.Probe

/**
 * How kinds of site answer the paths engines are recognised by, as `"/path?query"` to body. Paths a
 * site doesn't answer are absent. Every engine's [EngineSignature] is run against every site here
 * (see [assertRecognisesOnly]), so an engine that starts matching another's answers fails at once.
 *
 * The bodies are trimmed to the fields that matter; each engine adds recorded responses from real
 * sites as it lands.
 */
object DetectionGrid {
    private const val HTML_PAGE = "<!doctype html><html><head><title>Welcome</title></head><body>Hi</body></html>"

    val sites: Map<String, Map<String, String>> =
        mapOf(
            "vichan" to
                mapOf(
                    "/boards.json" to
                        """{"boards":[{"board":"b","title":"Random","ws_board":1,"per_page":10},""" +
                        """{"board":"tech","title":"Technology","ws_board":1}]}""",
                ),
            "lynxchan" to
                mapOf(
                    "/boards.js?json=1" to
                        """{"status":"ok","data":{"pageCount":1,"boards":[{"boardUri":"b",""" +
                        """"boardName":"Random","postsPerHour":3,"uniqueIps":12}]}}""",
                ),
            "lynxchan with no boards yet" to
                mapOf("/boards.js?json=1" to """{"status":"ok","data":{"pageCount":0,"boards":[]}}"""),
            // Answers every path with the same page, as many sites and parked domains do.
            "html catch-all" to mapOf("/boards.json" to HTML_PAGE, "/boards.js?json=1" to HTML_PAGE),
            "empty json" to mapOf("/boards.json" to "{}", "/boards.js?json=1" to "{}"),
            "json with no boards" to mapOf("/boards.json" to """{"boards":[]}"""),
            "boards of the wrong shape" to
                mapOf(
                    "/boards.json" to """{"boards":["b","tech"]}""",
                    "/boards.js?json=1" to """{"status":"ok","data":{"boards":[{"board":"b"}]}}""",
                ),
            "lynxchan error envelope" to
                mapOf("/boards.js?json=1" to """{"status":"error","data":"Board not found"}"""),
            "truncated json" to mapOf("/boards.json" to """{"boards":[{"board":"b","""),
            "json array" to mapOf("/boards.json" to """[{"board":"b"}]"""),
        )

    /** The site kinds each engine is expected to recognise; every other kind must not match. */
    val recognisedBy: Map<EngineKind, Set<String>> =
        mapOf(
            EngineKind.VICHAN to setOf("vichan"),
            EngineKind.LYNXCHAN to setOf("lynxchan", "lynxchan with no boards yet"),
        )

    /** `"/a/b?k=v"`: how [sites] names a probe. */
    fun key(probe: Probe): String {
        val path = "/" + probe.path.joinToString("/")
        val query = probe.query.entries.joinToString("&") { (name, value) -> "$name=$value" }
        return if (query.isEmpty()) path else "$path?$query"
    }

    /** The bodies [signature] would get from [site]. */
    fun bodiesFor(
        signature: EngineSignature,
        site: Map<String, String>,
    ): Map<Probe, String> = signature.probes.mapNotNull { probe -> site[key(probe)]?.let { probe to it } }.toMap()

    /** Runs [signature] against every site kind: it matches its own kinds and nothing else. */
    fun assertRecognisesOnly(signature: EngineSignature) {
        val own = recognisedBy.getValue(signature.engine)
        sites.forEach { (kind, site) ->
            assertWithMessage("${signature.engine} on a $kind site")
                .that(signature.matches(bodiesFor(signature, site)))
                .isEqualTo(kind in own)
        }
    }
}

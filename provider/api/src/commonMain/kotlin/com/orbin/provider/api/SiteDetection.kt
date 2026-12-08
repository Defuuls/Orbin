package com.orbin.provider.api

/** One request an engine is recognised by: a path under the site's root, and its query. */
data class Probe(
    val path: List<String>,
    val query: Map<String, String> = emptyMap(),
)

/**
 * How one engine recognises a site: the [probes] it answers, and whether the answers look like it.
 * [matches] gets the body of every probe that came back with a success status, by probe, and must
 * check the shape of the answer, not just that it exists: many sites answer any path with a page.
 */
interface EngineSignature {
    val engine: EngineKind
    val probes: List<Probe>

    fun matches(bodies: Map<Probe, String>): Boolean
}

/** What looking at a site found. */
sealed interface SiteDetection {
    /** One engine answers: the site can be added with it. */
    data class Found(
        val engine: EngineKind,
    ) : SiteDetection

    /** More than one engine answers; the reader picks. */
    data class Ambiguous(
        val engines: List<EngineKind>,
    ) : SiteDetection

    /** A bot check (such as a browser challenge) stood in the way, so the engine couldn't be seen. */
    data object Blocked : SiteDetection

    /** The address sends readers to another site, which has to be added by its own address. */
    data class Redirected(
        val host: String,
    ) : SiteDetection

    /** The site answered, but not as any engine this build can read. */
    data object NotAnImageboard : SiteDetection

    /** The site didn't answer (no connection, or it took too long). */
    data object Unreachable : SiteDetection
}

/** Looks at a site to find which engine serves it. */
fun interface SiteDetector {
    suspend fun detect(address: SiteAddress): SiteDetection
}

package com.orbin.network.archive

/**
 * Hosts a deleted-thread archive is contacted on, including the media hosts its own API returns.
 *
 * Requests to these hosts must not carry or keep cookies. The archives that need a clearance
 * cookie are answered as if they had no thread, rather than by storing the cookie and retrying.
 * The names are the shipped archives; the board lists name the same hosts, and a test fails if
 * the two drift.
 */
object DeletedThreadArchiveHosts {
    val names: Set<String> =
        setOf(
            "archive.4plebs.org",
            "i.4pcdn.org",
            "desuarchive.org",
            "desu-usergeneratedcontent.xyz",
            "archived.moe",
        )

    /** True for [host] and its `www` form, compared case-insensitively. */
    fun excludes(host: String): Boolean {
        val bare = host.trim().lowercase().removePrefix("www.")
        return bare in names
    }
}

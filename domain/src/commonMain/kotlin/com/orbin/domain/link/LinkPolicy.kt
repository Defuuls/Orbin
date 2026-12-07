package com.orbin.domain.link

import com.orbin.provider.api.UriParts

/**
 * The one HTTPS link rule. Comment links, file sources and "open in browser" actions all pass
 * through [sanitize] before the system browser is handed anything, on Android and iOS alike.
 */
object LinkPolicy {
    /**
     * The trimmed link when it is a well-formed `https://` URL with a host, otherwise null.
     * Cleartext http, `javascript:`, `data:`, `intent:`, `file:` and every other scheme are
     * rejected, as are URLs [UriParts] cannot parse (spaces, backslashes, a missing host).
     */
    fun sanitize(url: String): String? {
        val trimmed = url.trim()
        if (!trimmed.startsWith("https://", ignoreCase = true)) return null
        val parts = UriParts.parse(trimmed) ?: return null
        return trimmed.takeIf { parts.scheme.equals("https", ignoreCase = true) && !parts.host.isNullOrBlank() }
    }
}

package com.orbin.presentation.nav

import com.orbin.core.model.BoardId
import com.orbin.core.model.PostId
import com.orbin.core.model.ProviderId
import com.orbin.core.model.ThreadId
import com.orbin.core.model.ThreadKey
import com.orbin.provider.api.ProviderMetadata
import com.orbin.provider.api.SiteAddress
import com.orbin.provider.api.UriParts
import com.orbin.provider.api.parseThreadLink

private val APP_THREAD = Regex("^orbin://thread/([^/]+)/([^/]+)/([0-9]+)(?:/([0-9]+))?$")
private const val PROVIDER_GROUP = 1
private const val BOARD_GROUP = 2
private const val THREAD_GROUP = 3
private const val POST_GROUP = 4

/**
 * Resolves a link against the sites the reader has right now.
 * A `site:<host>` id, or a thread URL whose host is not in that list, becomes [Destination.Unavailable]
 * instead of throwing. Anything else that is not a thread becomes [Destination.Unrecognized].
 */
fun resolveDeepLink(
    link: String,
    sites: List<ProviderMetadata>,
): Destination {
    val text = link.trim()
    val thread = parseThreadLink(text, sites)
    val siteId = explicitSiteId(text)
    val appThread = if (thread == null && siteId == null) appThread(text, sites) else null
    val host = if (thread == null && siteId == null && appThread == null) webHost(text) else null
    return when {
        thread != null -> Destination.Thread(thread.key, thread.post)
        siteId != null -> siteOrMissing(siteId, sites)
        appThread != null -> appThread
        host != null && sites.none { it.owns(host) } ->
            Destination.Unavailable(ProviderId(SiteAddress.USER_SITE_PREFIX + host))
        else -> Destination.Unrecognized
    }
}

private fun siteOrMissing(
    id: ProviderId,
    sites: List<ProviderMetadata>,
): Destination = if (sites.any { it.id == id }) Destination.Site(id) else Destination.Unavailable(id)

private fun explicitSiteId(text: String): ProviderId? {
    val raw =
        when {
            text.startsWith("orbin://site/") ->
                SiteAddress.USER_SITE_PREFIX + text.removePrefix("orbin://site/").substringBefore('/')
            text.startsWith(SiteAddress.USER_SITE_PREFIX) -> text.substringBefore('/').substringBefore('?')
            else -> return null
        }
    return ProviderId(raw)
}

private fun appThread(
    text: String,
    sites: List<ProviderMetadata>,
): Destination? {
    val match = APP_THREAD.matchEntire(text) ?: return null
    val provider = ProviderId(match.groupValues[PROVIDER_GROUP])
    val number = match.groupValues[THREAD_GROUP].toLongOrNull()?.takeIf { it > 0L } ?: return null
    if (sites.none { it.id == provider }) return Destination.Unavailable(provider)
    val post =
        match.groupValues[POST_GROUP]
            .toLongOrNull()
            ?.takeIf { it > 0L }
            ?.let(::PostId)
    val key = ThreadKey(provider, BoardId(match.groupValues[BOARD_GROUP]), ThreadId(number))
    return Destination.Thread(key, post)
}

private fun webHost(text: String): String? {
    val parts = UriParts.parse(text) ?: return null
    val web = parts.scheme.equals("https", ignoreCase = true) || parts.scheme.equals("http", ignoreCase = true)
    return parts.host?.lowercase()?.takeIf { web && it.isNotEmpty() }
}

private fun ProviderMetadata.owns(host: String): Boolean =
    id == ProviderId(SiteAddress.USER_SITE_PREFIX + host) || host in hosts

package com.orbin.ios

import com.orbin.domain.sites.SiteListMessages
import com.orbin.domain.sites.SiteListState

/** One added site, as the iOS "Your Sites" page lists it. */
data class NativeSiteRecord(
    val id: String,
    val host: String,
    /** The engine's name, or why the site can't be read. */
    val detail: String,
    val readable: Boolean,
)

/** An engine the reader can pick when more than one answered. [id] goes back to [NativeSitesController.pick]. */
data class NativeEngineChoice(
    val id: String,
    val label: String,
)

data class NativeSitesState(
    val sites: List<NativeSiteRecord>,
    val removedHosts: List<String>,
    val adding: Boolean,
    val choices: List<NativeEngineChoice>,
    val message: String?,
)

internal fun SiteListState.toNative(): NativeSitesState =
    NativeSitesState(
        sites =
            sites.map { site ->
                NativeSiteRecord(
                    id = site.id.value,
                    host = site.host,
                    detail = if (site.readable) SiteListMessages.engineName(site.engine) else UNREADABLE_SITE,
                    readable = site.readable,
                )
            },
        removedHosts = removedHosts,
        adding = adding,
        choices = choice?.engines.orEmpty().map { NativeEngineChoice(it.name, SiteListMessages.engineName(it)) },
        message = message,
    )

internal const val UNREADABLE_SITE = "This version of Orbin can't read this site"

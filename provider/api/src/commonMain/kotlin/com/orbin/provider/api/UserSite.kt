package com.orbin.provider.api

import com.orbin.core.model.ProviderId

/**
 * A site the reader added: where it is and which engine serves it. Kept on the device only; it
 * travels in no backup and no sync.
 */
data class UserSite(
    val address: SiteAddress,
    val engine: EngineKind,
) {
    val id: ProviderId get() = address.providerId

    /** Shown wherever the site is named. The host, until a site can be renamed. */
    val displayName: String get() = address.host
}

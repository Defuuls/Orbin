package com.orbin.domain.repository

import com.orbin.core.model.ProviderId
import com.orbin.provider.api.UserSite
import kotlinx.coroutines.flow.Flow

/** The sites the reader added, kept on this device only. */
interface UserSiteRepository {
    /** The saved sites, in no particular order. Entries that can no longer be read are skipped. */
    val sites: Flow<List<UserSite>>

    /** Saves [site]. Returns false, changing nothing, when a site with its address is already saved. */
    suspend fun add(site: UserSite): Boolean

    /** Forgets the site with [id]. Its bookmarks and history are kept. */
    suspend fun remove(id: ProviderId)
}

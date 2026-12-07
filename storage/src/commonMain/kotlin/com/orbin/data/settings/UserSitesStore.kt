package com.orbin.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.orbin.core.model.ProviderId
import com.orbin.domain.repository.UserSiteRepository
import com.orbin.provider.api.EngineKind
import com.orbin.provider.api.SiteAddress
import com.orbin.provider.api.UserSite
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * The reader's added sites in a Preferences [DataStore], one `ENGINE host` entry each (for example
 * `LYNXCHAN example.org`). The key is not part of the portable settings export or iCloud sync, so
 * the list stays on this device. An entry that no longer parses (an engine this build lacks, an
 * address the rules now refuse) is skipped, never fatal.
 */
class UserSitesStore(
    private val dataStore: DataStore<Preferences>,
) : UserSiteRepository {
    override val sites: Flow<List<UserSite>> =
        dataStore.data.map { preferences -> preferences[KEY].orEmpty().mapNotNull(::decode).distinctBy { it.id } }

    override suspend fun add(site: UserSite): Boolean {
        var added = false
        dataStore.edit { preferences ->
            val entries = preferences[KEY].orEmpty()
            if (entries.none { decode(it)?.id == site.id }) {
                preferences[KEY] = entries + encode(site)
                added = true
            }
        }
        return added
    }

    override suspend fun remove(id: ProviderId) {
        dataStore.edit { preferences ->
            val entries = preferences[KEY].orEmpty()
            preferences[KEY] = entries.filterNot { decode(it)?.id == id }.toSet()
        }
    }

    internal companion object {
        val KEY = stringSetPreferencesKey("user_sites")

        fun encode(site: UserSite): String = "${site.engine.name} ${site.address.host}"

        fun decode(entry: String): UserSite? {
            val engine = EngineKind.entries.firstOrNull { it.name == entry.substringBefore(' ') } ?: return null
            val address =
                (SiteAddress.parse(entry.substringAfter(' ', "")) as? SiteAddress.Parsed.Valid)?.address ?: return null
            return UserSite(address, engine)
        }
    }
}

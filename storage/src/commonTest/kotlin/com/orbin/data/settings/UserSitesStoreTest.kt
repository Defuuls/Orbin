package com.orbin.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.core.okio.OkioStorage
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.PreferencesSerializer
import androidx.datastore.preferences.core.edit
import com.orbin.core.model.ProviderId
import com.orbin.provider.api.EngineKind
import com.orbin.provider.api.SiteAddress
import com.orbin.provider.api.UserSite
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import okio.FileSystem
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The reader's added sites over a real DataStore file, on the Android host and on iOS. */
class UserSitesStoreTest {
    private fun CoroutineScope.dataStore(): DataStore<Preferences> =
        PreferenceDataStoreFactory.create(
            storage =
                OkioStorage(
                    fileSystem = FileSystem.SYSTEM,
                    serializer = PreferencesSerializer,
                    producePath = {
                        FileSystem.SYSTEM_TEMPORARY_DIRECTORY /
                            "user-sites-${Random.nextLong()}.preferences_pb"
                    },
                ),
            scope = this,
        )

    private fun site(
        address: String,
        engine: EngineKind = EngineKind.LYNXCHAN,
    ) = UserSite((SiteAddress.parse(address) as SiteAddress.Parsed.Valid).address, engine)

    @Test
    fun addedSitesAreListedWithTheirEngine() =
        runTest {
            val store = UserSitesStore(backgroundScope.dataStore())
            assertTrue(store.add(site("a.example")))
            assertTrue(store.add(site("b.example", EngineKind.VICHAN)))
            assertEquals(
                setOf(site("a.example"), site("b.example", EngineKind.VICHAN)),
                store.sites.first().toSet(),
            )
        }

    @Test
    fun aSiteCanBeAddedOnlyOnceWhateverItsEngine() =
        runTest {
            val store = UserSitesStore(backgroundScope.dataStore())
            assertTrue(store.add(site("a.example")))
            assertFalse(store.add(site("https://A.example/b/", EngineKind.VICHAN)))
            assertEquals(listOf(site("a.example")), store.sites.first())
        }

    @Test
    fun removingForgetsOnlyThatSite() =
        runTest {
            val store = UserSitesStore(backgroundScope.dataStore())
            store.add(site("a.example"))
            store.add(site("b.example"))
            store.remove(ProviderId("site:a.example"))
            store.remove(ProviderId("site:not-there.example"))
            assertEquals(listOf(site("b.example")), store.sites.first())
        }

    @Test
    fun entriesThatNoLongerParseAreSkipped() =
        runTest {
            val dataStore = backgroundScope.dataStore()
            dataStore.edit {
                it[UserSitesStore.KEY] =
                    setOf(
                        "LYNXCHAN ok.example",
                        "NOT_AN_ENGINE x.example",
                        "VICHAN localhost",
                        "VICHAN",
                        "",
                        "LYNXCHAN OK.example",
                    )
            }
            assertEquals(listOf(site("ok.example")), UserSitesStore(dataStore).sites.first())
        }

    @Test
    fun entriesRoundTrip() {
        val site = site("bücher.example", EngineKind.VICHAN)
        assertEquals("VICHAN xn--bcher-kva.example", UserSitesStore.encode(site))
        assertEquals(site, UserSitesStore.decode(UserSitesStore.encode(site)))
    }
}

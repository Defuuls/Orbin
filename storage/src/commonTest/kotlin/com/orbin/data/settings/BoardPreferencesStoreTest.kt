package com.orbin.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.core.okio.OkioStorage
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.PreferencesSerializer
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.orbin.core.model.BackupBoardOverride
import com.orbin.core.model.BoardId
import com.orbin.core.model.BoardOverrideSettings
import com.orbin.core.model.CardAutoplayMode
import com.orbin.core.model.CatalogSort
import com.orbin.core.model.FeedThreadLimit
import com.orbin.core.model.NsfwMode
import com.orbin.core.model.ProviderId
import com.orbin.core.model.SyncViewMode
import com.orbin.domain.repository.restoreBoardOverrides
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import okio.FileSystem
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The shared board preferences over a real DataStore file, on the Android host and on iOS. */
class BoardPreferencesStoreTest {
    private val site = ProviderId("site")
    private val other = ProviderId("other")

    private fun CoroutineScope.dataStore(): DataStore<Preferences> =
        PreferenceDataStoreFactory.create(
            storage =
                OkioStorage(
                    fileSystem = FileSystem.SYSTEM,
                    serializer = PreferencesSerializer,
                    producePath = {
                        FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "board-prefs-${Random.nextLong()}.preferences_pb"
                    },
                ),
            scope = this,
        )

    @Test
    fun followingABoardIsKeptPerSite() =
        runTest {
            val store = BoardPreferencesStore(backgroundScope.dataStore())

            store.setSubscribedBoard(site, BoardId("g"), subscribed = true)
            store.setSubscribedBoard(site, BoardId("b"), subscribed = true)
            store.setSubscribedBoard(site, BoardId("b"), subscribed = false)

            assertEquals(setOf(BoardId("g")), store.observeSubscribedBoards(site).first())
            assertEquals(emptySet(), store.observeSubscribedBoards(other).first(), "another site's /g/")
            assertEquals(emptySet(), store.observeFavoriteBoards(site).first(), "following is not favouriting")
        }

    @Test
    fun favoritesRemainIndependentFromSubscriptionsOnEachSite() =
        runTest {
            val store = BoardPreferencesStore(backgroundScope.dataStore())
            val board = BoardId("g")
            store.setFavoriteBoard(site, board, favorite = true)

            assertEquals(setOf(board), store.observeFavoriteBoards(site).first())
            assertEquals(emptySet(), store.observeSubscribedBoards(site).first())
            store.setSubscribedBoard(site, board, subscribed = true)
            store.setSubscribedBoard(other, board, subscribed = true)
            store.setSubscribedBoard(site, board, subscribed = false)

            assertEquals(emptySet(), store.observeSubscribedBoards(site).first())
            assertEquals(setOf(board), store.observeFavoriteBoards(site).first())
            assertEquals(setOf(board), store.observeSubscribedBoards(other).first())
            assertEquals(emptySet(), store.observeFavoriteBoards(other).first())
        }

    @Test
    fun feedLimitsAreSetClearedAndIgnoredWhenUnreadable() =
        runTest {
            val dataStore = backgroundScope.dataStore()
            val store = BoardPreferencesStore(dataStore)

            store.setFeedThreadLimit(site, BoardId("g"), FeedThreadLimit.SIX)
            assertEquals(FeedThreadLimit.SIX, store.observeFeedThreadLimit(site, BoardId("g")).first())
            assertEquals(
                mapOf(BoardId("g") to FeedThreadLimit.SIX),
                store.observeFeedThreadLimits(site, setOf(BoardId("g"), BoardId("b"))).first(),
            )

            store.setFeedThreadLimit(site, BoardId("g"), null)
            assertNull(store.observeFeedThreadLimit(site, BoardId("g")).first())

            // A name from a future or past version reads as "no override", as it always has.
            dataStore.edit { it[stringPreferencesKey("feed_thread_limit_site_g")] = "SEVEN" }
            assertNull(store.observeFeedThreadLimit(site, BoardId("g")).first())
        }

    @Test
    fun boardOverridesPersistPerBoardAndClearWithUseGlobal() =
        runTest {
            val store = BoardPreferencesStore(backgroundScope.dataStore())
            val boardG = BoardId("g")
            val boardA = BoardId("a")

            assertNull(store.observeBoardOverride(site, boardG).first())

            val overrideG =
                BoardOverrideSettings(
                    enabled = true,
                    cardLayout = SyncViewMode.COMPACT,
                    defaultSort = CatalogSort.REPLY_COUNT,
                    nsfwMode = NsfwMode.HIDE,
                    cardAutoplay = CardAutoplayMode.WIFI_ONLY,
                    autoCollapseDepth = 3,
                )
            val overrideOtherG = BoardOverrideSettings(enabled = true, cardLayout = SyncViewMode.LIST)

            store.setBoardOverride(site, boardG, overrideG)
            store.setBoardOverride(other, boardG, overrideOtherG)

            assertEquals(overrideG, store.observeBoardOverride(site, boardG).first())
            assertEquals(overrideOtherG, store.observeBoardOverride(other, boardG).first())
            assertNull(store.observeBoardOverride(site, boardA).first())
            assertEquals(
                mapOf(
                    (site to boardG) to overrideG,
                    (other to boardG) to overrideOtherG,
                ),
                store.observeAllBoardOverrides().first(),
            )

            store.useGlobal(site, boardG)
            assertNull(store.observeBoardOverride(site, boardG).first())
            assertEquals(overrideOtherG, store.observeBoardOverride(other, boardG).first())

            store.restoreBoardOverrides(
                listOf(
                    BackupBoardOverride(site.value, boardA.value, overrideG),
                ),
            )
            assertNull(store.observeBoardOverride(other, boardG).first())
            assertEquals(overrideG, store.observeBoardOverride(site, boardA).first())
        }
}

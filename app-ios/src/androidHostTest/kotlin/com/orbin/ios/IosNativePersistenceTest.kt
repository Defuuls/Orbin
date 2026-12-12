package com.orbin.ios

import androidx.datastore.core.DataStore
import androidx.datastore.core.okio.OkioStorage
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.PreferencesSerializer
import androidx.datastore.preferences.core.edit
import com.orbin.data.settings.IosNativeLegacy
import com.orbin.data.settings.IosNativePersistenceKeys
import com.orbin.data.settings.IosNativePersistenceMigration
import com.orbin.data.settings.iosHiddenThreadsFilePath
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import okio.FileSystem
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The iOS launch copy, driven through the same entry the host calls with a stand-in snapshot. */
class IosNativePersistenceTest {
    private fun CoroutineScope.dataStore(): DataStore<Preferences> =
        PreferenceDataStoreFactory.create(
            storage =
                OkioStorage(
                    fileSystem = FileSystem.SYSTEM,
                    serializer = PreferencesSerializer,
                    producePath = {
                        FileSystem.SYSTEM_TEMPORARY_DIRECTORY /
                            "ios-host-native-${Random.nextLong()}.preferences_pb"
                    },
                ),
            scope = this,
        )

    @Test
    fun theHiddenThreadFileSitsBesideTheOtherApplicationSupportFiles() {
        assertEquals(
            "/Library/Application Support/Orbin/hidden_threads.txt",
            iosHiddenThreadsFilePath("/Library/Application Support"),
        )
    }

    @Test
    fun aFreshInstallFinishesWithoutWritingReaderKeys() =
        runTest {
            val store = backgroundScope.dataStore()
            val legacy = IosNativeLegacy.from(emptyMap(), emptyMap(), hiddenThreadsFile = null)

            assertTrue(migrateIosNativePersistence(store, legacy))

            val prefs = store.data.first()
            assertEquals(setOf(IosNativePersistenceKeys.migrated), prefs.asMap().keys)
        }

    @Test
    fun everyReaderKeyAndTheHiddenThreadFileAreCopied() =
        runTest {
            val store = backgroundScope.dataStore()
            val strings =
                mapOf(
                    IosNativeLegacy.COMMENT_THEME to "forest",
                    IosNativeLegacy.TEXT_SIZE to "Small",
                    IosNativeLegacy.FEED_DISPLAY_MODE to "Grid",
                    IosNativeLegacy.APP_ICON to "Dark",
                    IosNativeLegacy.HIDDEN_THREADS to "",
                )
            val bools =
                mapOf(
                    IosNativeLegacy.COMPACT_MODE to false,
                    IosNativeLegacy.LARGE_CARDS to false,
                )
            val legacy =
                IosNativeLegacy.from(
                    strings,
                    bools,
                    hiddenThreadsFile = "\nfourchan/g/1\nfourchan/g/1\nbad\nfourchan/g/2\n",
                )

            assertTrue(migrateIosNativePersistence(store, legacy))

            val prefs = store.data.first()
            assertEquals("forest", prefs[IosNativePersistenceKeys.commentTheme])
            assertEquals("Small", prefs[IosNativePersistenceKeys.textSize])
            assertEquals("Grid", prefs[IosNativePersistenceKeys.feedDisplayMode])
            assertEquals("Dark", prefs[IosNativePersistenceKeys.appIcon])
            assertEquals(false, prefs[IosNativePersistenceKeys.compactPosts])
            assertEquals(listOf("fourchan/g/1", "fourchan/g/2"), IosNativePersistenceMigration.hiddenThreadIds(prefs))
            assertEquals("forest", strings[IosNativeLegacy.COMMENT_THEME])
        }

    @Test
    fun aSecondCopyKeepsANewerChoiceAndDoesNotRepeatHiddenThreads() =
        runTest {
            val store = backgroundScope.dataStore()
            val legacy =
                IosNativeLegacy.from(
                    mapOf(IosNativeLegacy.COMMENT_THEME to "ocean", IosNativeLegacy.HIDDEN_THREADS to "fourchan/g/1"),
                    emptyMap(),
                    hiddenThreadsFile = "fourchan/g/9",
                )
            assertTrue(migrateIosNativePersistence(store, legacy))
            store.edit {
                it[IosNativePersistenceKeys.commentTheme] = "monochrome"
                it.remove(IosNativePersistenceKeys.hiddenThreads)
            }
            val newer = store.data.first().asMap()

            assertTrue(migrateIosNativePersistence(store, legacy))

            assertEquals(newer, store.data.first().asMap())
            assertEquals("monochrome", store.data.first()[IosNativePersistenceKeys.commentTheme])
            assertNull(store.data.first()[IosNativePersistenceKeys.hiddenThreads])
        }

    @Test
    fun partialAndMalformedValuesDoNotBlockTheCopy() =
        runTest {
            val store = backgroundScope.dataStore()
            val legacy =
                IosNativeLegacy.from(
                    strings =
                        mapOf(
                            IosNativeLegacy.COMMENT_THEME to "nope",
                            IosNativeLegacy.TEXT_SIZE to "Extra Large",
                            IosNativeLegacy.FEED_DISPLAY_MODE to "",
                        ),
                    bools = mapOf(IosNativeLegacy.COMPACT_MODE to true),
                    hiddenThreadsFile = " \nnot-an-id\n\n",
                )

            assertTrue(migrateIosNativePersistence(store, legacy))

            val prefs = store.data.first()
            assertNull(prefs[IosNativePersistenceKeys.commentTheme])
            assertEquals("Extra Large", prefs[IosNativePersistenceKeys.textSize])
            assertEquals(true, prefs[IosNativePersistenceKeys.compactPosts])
            assertNull(prefs[IosNativePersistenceKeys.feedDisplayMode])
            assertEquals(emptyList(), IosNativePersistenceMigration.hiddenThreadIds(prefs))
            assertEquals("[]", prefs[IosNativePersistenceKeys.hiddenThreads])
        }

    @Test
    fun anUnreadableHiddenThreadFileDoesNotFinishOrDropTheOtherKeys() =
        runTest {
            val store = backgroundScope.dataStore()
            val legacy = IosNativeLegacy.from(mapOf(IosNativeLegacy.APP_ICON to "Dark"), emptyMap(), "fourchan/g/1")

            assertFalse(migrateIosNativePersistence(store, legacy, fileUnreadable = true))

            val prefs = store.data.first()
            assertEquals("Dark", prefs[IosNativePersistenceKeys.appIcon])
            assertNull(prefs[IosNativePersistenceKeys.migrated])
            assertNull(prefs[IosNativePersistenceKeys.hiddenThreads])
        }
}

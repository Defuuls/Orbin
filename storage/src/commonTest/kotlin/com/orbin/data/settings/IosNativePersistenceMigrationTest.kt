package com.orbin.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.core.okio.OkioStorage
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.PreferencesSerializer
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.orbin.core.model.AppThemeMode
import com.orbin.core.model.CatalogMode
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

/**
 * The SwiftUI reader's defaults and hidden-thread file move into the shared preferences once.
 * A later launch must not copy them again.
 */
class IosNativePersistenceMigrationTest {
    private fun CoroutineScope.dataStore(): DataStore<Preferences> =
        PreferenceDataStoreFactory.create(
            storage =
                OkioStorage(
                    fileSystem = FileSystem.SYSTEM,
                    serializer = PreferencesSerializer,
                    producePath = {
                        FileSystem.SYSTEM_TEMPORARY_DIRECTORY /
                            "ios-native-${Random.nextLong()}.preferences_pb"
                    },
                ),
            scope = this,
        )

    @Test
    fun freshInstallWritesOnlyTheMarker() =
        runTest {
            val store = backgroundScope.dataStore()

            assertTrue(IosNativePersistenceMigration.migrate(store, IosNativeLegacy()))

            val prefs = store.data.first()
            assertEquals(setOf(IosNativePersistenceKeys.migrated), prefs.asMap().keys)
            assertEquals("", IosNativePersistenceMigration.feedDisplayMode(prefs))
            assertEquals("Default", IosNativePersistenceMigration.appIcon(prefs))
            assertEquals(emptyList(), IosNativePersistenceMigration.hiddenThreadIds(prefs))
            assertTrue(IosNativePersistenceMigration.migrate(store, fullLegacy()))
            assertEquals(prefs.asMap(), store.data.first().asMap())
        }

    @Test
    fun everyLegacyValueLandsInTheSharedStore() =
        runTest {
            val store = backgroundScope.dataStore()
            val legacy =
                fullLegacy().copy(
                    hiddenThreadsFile = "fourchan/b/2\nvichan/tech/3\n",
                )

            assertTrue(IosNativePersistenceMigration.migrate(store, legacy))

            val prefs = store.data.first()
            assertEquals("ocean", prefs[IosNativePersistenceKeys.commentTheme])
            assertEquals(false, prefs[IosNativePersistenceKeys.compactPosts])
            assertEquals(true, prefs[IosNativePersistenceKeys.largeCards])
            assertEquals("Large", prefs[IosNativePersistenceKeys.textSize])
            assertEquals(CatalogMode.CARD.name, prefs[IosNativePersistenceKeys.catalogMode])
            assertEquals("Full Card", IosNativePersistenceMigration.feedDisplayMode(prefs))
            assertEquals("Dark", IosNativePersistenceMigration.appIcon(prefs))
            assertEquals(listOf("fourchan/g/9"), IosNativePersistenceMigration.hiddenThreadIds(prefs))
            val settings = SettingsStore(store).settings.first()
            assertEquals("ocean", settings.iosCommentTheme)
            assertFalse(settings.iosCompactPosts)
            assertTrue(settings.iosLargeCards)
            assertEquals("Large", settings.iosTextSize)
            assertEquals(CatalogMode.CARD, settings.catalogMode)
        }

    @Test
    fun aSecondRunKeepsNewerSharedState() =
        runTest {
            val store = backgroundScope.dataStore()
            assertTrue(IosNativePersistenceMigration.migrate(store, fullLegacy()))
            store.edit {
                it[IosNativePersistenceKeys.commentTheme] = "forest"
                it[IosNativePersistenceKeys.compactPosts] = true
                it[IosNativePersistenceKeys.largeCards] = false
                it[IosNativePersistenceKeys.textSize] = "Small"
                it[IosNativePersistenceKeys.catalogMode] = CatalogMode.LIST.name
                it[IosNativePersistenceKeys.feedDisplayMode] = "Detail"
                it[IosNativePersistenceKeys.appIcon] = "Default"
                it[IosNativePersistenceKeys.hiddenThreads] = "[]"
            }
            val newer = store.data.first().asMap()

            assertTrue(IosNativePersistenceMigration.migrate(store, fullLegacy()))

            assertEquals(newer, store.data.first().asMap())
            assertEquals(emptyList(), IosNativePersistenceMigration.hiddenThreadIds(store.data.first()))
        }

    @Test
    fun presentSharedKeysAreNotReplacedOnTheFirstRun() =
        runTest {
            val store = backgroundScope.dataStore()
            store.edit {
                it[IosNativePersistenceKeys.commentTheme] = "ocean"
                it[IosNativePersistenceKeys.catalogMode] = CatalogMode.LIST.name
                it[stringPreferencesKey("theme_mode")] = AppThemeMode.DARK.name
            }

            assertTrue(
                IosNativePersistenceMigration.migrate(
                    store,
                    IosNativeLegacy(
                        commentTheme = "forest",
                        textSize = "Large",
                        feedDisplayMode = "Grid",
                        compactMode = true,
                    ),
                ),
            )

            val prefs = store.data.first()
            assertEquals("ocean", prefs[IosNativePersistenceKeys.commentTheme])
            assertEquals(CatalogMode.LIST.name, prefs[IosNativePersistenceKeys.catalogMode])
            assertEquals("Large", prefs[IosNativePersistenceKeys.textSize])
            assertEquals("Grid", prefs[IosNativePersistenceKeys.feedDisplayMode])
            assertEquals(false, prefs[IosNativePersistenceKeys.compactPosts])
            assertEquals(false, prefs[IosNativePersistenceKeys.largeCards])
            assertEquals(AppThemeMode.DARK.name, prefs[stringPreferencesKey("theme_mode")])
        }

    @Test
    fun partialDefaultsLeaveTheOtherKeysAbsent() =
        runTest {
            val store = backgroundScope.dataStore()

            assertTrue(
                IosNativePersistenceMigration.migrate(
                    store,
                    IosNativeLegacy(textSize = "Large", largeCards = false),
                ),
            )

            val prefs = store.data.first()
            assertEquals("Large", prefs[IosNativePersistenceKeys.textSize])
            assertEquals(false, prefs[IosNativePersistenceKeys.largeCards])
            assertNull(prefs[IosNativePersistenceKeys.compactPosts])
            assertNull(prefs[IosNativePersistenceKeys.commentTheme])
            assertNull(prefs[IosNativePersistenceKeys.catalogMode])
            assertNull(prefs[IosNativePersistenceKeys.feedDisplayMode])
            assertNull(prefs[IosNativePersistenceKeys.appIcon])
            assertNull(prefs[IosNativePersistenceKeys.hiddenThreads])
        }

    @Test
    fun unknownValuesAreSkippedAndAKnownDisplayModeWinsOverTheFlags() =
        runTest {
            val store = backgroundScope.dataStore()

            assertTrue(
                IosNativePersistenceMigration.migrate(
                    store,
                    IosNativeLegacy(
                        commentTheme = "Rainbow",
                        textSize = "normal",
                        feedDisplayMode = " Detail ",
                        compactMode = false,
                        largeCards = true,
                        appIcon = " ../Dark ",
                    ),
                ),
            )

            val prefs = store.data.first()
            assertNull(prefs[IosNativePersistenceKeys.commentTheme])
            assertNull(prefs[IosNativePersistenceKeys.textSize])
            assertNull(prefs[IosNativePersistenceKeys.appIcon])
            assertEquals("Detail", prefs[IosNativePersistenceKeys.feedDisplayMode])
            assertEquals(CatalogMode.LIST.name, prefs[IosNativePersistenceKeys.catalogMode])
            assertEquals(true, prefs[IosNativePersistenceKeys.compactPosts])
            assertEquals(false, prefs[IosNativePersistenceKeys.largeCards])
        }

    @Test
    fun anUnknownDisplayModeFallsBackToTheStoredFlags() =
        runTest {
            val store = backgroundScope.dataStore()

            assertTrue(
                IosNativePersistenceMigration.migrate(
                    store,
                    IosNativeLegacy(feedDisplayMode = "slides", compactMode = true),
                ),
            )

            val prefs = store.data.first()
            assertNull(prefs[IosNativePersistenceKeys.feedDisplayMode])
            assertNull(prefs[IosNativePersistenceKeys.catalogMode])
            assertEquals(true, prefs[IosNativePersistenceKeys.compactPosts])
        }

    @Test
    fun hiddenThreadLinesDropBlanksDuplicatesAndGarbageAndKeepTheNewest() =
        runTest {
            val raw =
                """
                
                fourchan/g/1
                not a thread
                fourchan/g/2
                fourchan/g/1
                vichan/tech/3
                
                """.trimIndent()

            assertEquals(listOf("fourchan/g/2", "fourchan/g/1", "vichan/tech/3"), parseHiddenThreadIds(raw))
            val capped = (1..501).joinToString("\n") { "fourchan/g/$it" }
            val kept = parseHiddenThreadIds(capped)
            assertEquals(500, kept.size)
            assertEquals("fourchan/g/2", kept.first())
            assertEquals("fourchan/g/501", kept.last())
            assertEquals(
                listOf("fourchan/g/2", "fourchan/g/1"),
                parseHiddenThreadIds("fourchan/g/1\r\nfourchan/g/2\r\nfourchan/g/1\r\n"),
            )
        }

    @Test
    fun aNonEmptyDefaultsListWinsAndAnEmptyOneReadsTheFile() =
        runTest {
            val store = backgroundScope.dataStore()
            assertTrue(
                IosNativePersistenceMigration.migrate(
                    store,
                    IosNativeLegacy(
                        hiddenThreadsDefaults = "fourchan/a/1\n\ngarbage\n",
                        hiddenThreadsFile = "fourchan/b/2",
                    ),
                ),
            )
            assertEquals(listOf("fourchan/a/1"), IosNativePersistenceMigration.hiddenThreadIds(store.data.first()))

            val fromFile = backgroundScope.dataStore()
            assertTrue(
                IosNativePersistenceMigration.migrate(
                    fromFile,
                    IosNativeLegacy(hiddenThreadsDefaults = "", hiddenThreadsFile = " \nfourchan/b/2\n "),
                ),
            )
            assertEquals(listOf("fourchan/b/2"), IosNativePersistenceMigration.hiddenThreadIds(fromFile.data.first()))

            val garbage = backgroundScope.dataStore()
            assertTrue(
                IosNativePersistenceMigration.migrate(
                    garbage,
                    IosNativeLegacy(hiddenThreadsDefaults = "nope", hiddenThreadsFile = "fourchan/b/2"),
                ),
            )
            assertEquals(emptyList(), IosNativePersistenceMigration.hiddenThreadIds(garbage.data.first()))
            assertEquals("[]", garbage.data.first()[IosNativePersistenceKeys.hiddenThreads])
        }

    @Test
    fun anUnreadableFileWaitsButStillCopiesTheOtherKeys() =
        runTest {
            val store = backgroundScope.dataStore()
            val legacy = IosNativeLegacy(commentTheme = "ocean", hiddenThreadsFile = "fourchan/g/1")

            assertFalse(IosNativePersistenceMigration.migrate(store, legacy, fileUnreadable = true))

            val waiting = store.data.first()
            assertEquals("ocean", waiting[IosNativePersistenceKeys.commentTheme])
            assertNull(waiting[IosNativePersistenceKeys.hiddenThreads])
            assertNull(waiting[IosNativePersistenceKeys.migrated])

            assertTrue(
                IosNativePersistenceMigration.migrate(
                    store,
                    legacy.copy(hiddenThreadsDefaults = null),
                    fileUnreadable = false,
                ),
            )
            val done = store.data.first()
            assertEquals(true, done[IosNativePersistenceKeys.migrated])
            assertEquals("ocean", done[IosNativePersistenceKeys.commentTheme])
            assertEquals(listOf("fourchan/g/1"), IosNativePersistenceMigration.hiddenThreadIds(done))
        }

    @Test
    fun anUnreadableFileIsIgnoredWhenTheDefaultsListIsAlreadyThere() =
        runTest {
            val store = backgroundScope.dataStore()

            assertTrue(
                IosNativePersistenceMigration.migrate(
                    store,
                    IosNativeLegacy(hiddenThreadsDefaults = "fourchan/g/4", hiddenThreadsFile = "fourchan/g/5"),
                    fileUnreadable = true,
                ),
            )

            val prefs = store.data.first()
            assertEquals(true, prefs[IosNativePersistenceKeys.migrated])
            assertEquals(listOf("fourchan/g/4"), IosNativePersistenceMigration.hiddenThreadIds(prefs))
        }

    @Test
    fun clearingHiddenThreadsDoesNotBringThemBack() =
        runTest {
            val store = backgroundScope.dataStore()
            assertTrue(IosNativePersistenceMigration.migrate(store, fullLegacy()))
            IosNativePersistenceMigration.clearHiddenThreads(store)

            assertTrue(IosNativePersistenceMigration.migrate(store, fullLegacy()))

            val prefs = store.data.first()
            assertNull(prefs[IosNativePersistenceKeys.hiddenThreads])
            assertEquals(true, prefs[IosNativePersistenceKeys.migrated])
            assertEquals("ocean", prefs[IosNativePersistenceKeys.commentTheme])
            assertEquals(emptyList(), IosNativePersistenceMigration.hiddenThreadIds(prefs))
        }

    @Test
    fun legacyKeysAndTheFilePathStayTheReaders() =
        runTest {
            assertEquals(
                listOf(
                    "orbin.native.commentTheme",
                    "orbin.native.compactMode",
                    "orbin.native.largeCards",
                    "orbin.native.textSize",
                    "orbin.native.feedDisplayMode",
                    "orbin.native.appIcon",
                    "orbin.native.hiddenThreads",
                ),
                listOf(
                    IosNativeLegacy.COMMENT_THEME,
                    IosNativeLegacy.COMPACT_MODE,
                    IosNativeLegacy.LARGE_CARDS,
                    IosNativeLegacy.TEXT_SIZE,
                    IosNativeLegacy.FEED_DISPLAY_MODE,
                    IosNativeLegacy.APP_ICON,
                    IosNativeLegacy.HIDDEN_THREADS,
                ),
            )
            val strings = mutableMapOf(IosNativeLegacy.TEXT_SIZE to "Small", IosNativeLegacy.APP_ICON to " Default ")
            val bools = mutableMapOf(IosNativeLegacy.COMPACT_MODE to false, IosNativeLegacy.LARGE_CARDS to null)
            val legacy = IosNativeLegacy.from(strings, bools, hiddenThreadsFile = null)
            assertEquals("Small", legacy.textSize)
            assertEquals(" Default ", legacy.appIcon)
            assertEquals(false, legacy.compactMode)
            assertNull(legacy.largeCards)
            assertNull(legacy.hiddenThreadsFile)
            assertEquals("Small", strings[IosNativeLegacy.TEXT_SIZE])
            assertEquals(" Default ", strings[IosNativeLegacy.APP_ICON])
            assertEquals(
                "/Library/Application Support/Orbin/hidden_threads.txt",
                iosHiddenThreadsFilePath("/Library/Application Support/"),
            )
            assertEquals("Dark", acceptedAppIcon(" Dark "))
            assertNull(acceptedAppIcon("a".repeat(65)))
            assertEquals("a".repeat(64), acceptedAppIcon("a".repeat(64)))
        }

    @Test
    fun aStoredHiddenListThatCannotBeReadComesBackEmpty() =
        runTest {
            val store = backgroundScope.dataStore()
            store.edit { it[IosNativePersistenceKeys.hiddenThreads] = "not-json" }

            assertEquals(emptyList(), IosNativePersistenceMigration.hiddenThreadIds(store.data.first()))
        }

    private fun fullLegacy(): IosNativeLegacy =
        IosNativeLegacy(
            commentTheme = "ocean",
            compactMode = true,
            largeCards = false,
            textSize = "Large",
            feedDisplayMode = "Full Card",
            appIcon = "Dark",
            hiddenThreadsDefaults = "fourchan/g/9\n",
            hiddenThreadsFile = "fourchan/b/2",
        )
}

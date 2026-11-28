package com.orbin.data.di

import android.content.Context
import androidx.room.Room
import com.orbin.data.crypto.DatabasePassphrase
import com.orbin.data.crypto.prepareDatabase
import com.orbin.data.database.DatabaseKeyRepair
import com.orbin.data.database.MIGRATION_2_3
import com.orbin.data.database.MIGRATION_3_4
import com.orbin.data.database.MIGRATION_4_5
import com.orbin.data.database.MIGRATION_5_6
import com.orbin.data.database.MIGRATION_6_7
import com.orbin.data.database.MIGRATION_7_8
import com.orbin.data.database.MIGRATION_8_9
import com.orbin.data.database.MIGRATION_9_10
import com.orbin.data.database.OrbinDatabase
import com.orbin.data.database.SelfHealingOpenHelperFactory
import com.orbin.data.database.dao.BoardDao
import com.orbin.data.database.dao.BookmarkDao
import com.orbin.data.database.dao.DownloadDao
import com.orbin.data.database.dao.HistoryDao
import com.orbin.data.database.dao.RecentSearchDao
import com.orbin.data.database.dao.SavedSearchDao
import com.orbin.data.database.dao.SavedThreadDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import javax.inject.Singleton

/**
 * Provides the Room database (encrypted at rest via SQLCipher) and its DAOs. The schema lives in
 * `:storage`; how Android opens it lives here. The repositories built on it come from the shared
 * graph (`SharedGraphModule` in :app), as they do on iOS.
 */
@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun providesDatabase(
        @ApplicationContext context: Context,
    ): OrbinDatabase = openDatabase(context)

    /** The same encrypted provider path with a caller-owned file name, used by isolated fixtures. */
    fun openDatabase(
        context: Context,
        name: String = OrbinDatabase.NAME,
    ): OrbinDatabase = createDatabase(context, DatabasePassphrase(context).resolve(), name)

    internal fun createDatabase(
        context: Context,
        resolved: DatabasePassphrase.Resolved,
        name: String = OrbinDatabase.NAME,
    ): OrbinDatabase {
        // sqlcipher-android requires loading its native library before the first lazy Room open.
        System.loadLibrary("sqlcipher")
        val passphrase = resolved.passphrase
        if (!resolved.persisted) {
            // The Keystore would not save a key. Opening orbin.db with one that will not exist next
            // launch would fail and the repair below would delete it, so this session runs in
            // memory and leaves the file for the next start to open. The reader is told.
            return Room
                .inMemoryDatabaseBuilder(context, OrbinDatabase::class.java)
                .build()
        }
        // A cached key-loss verdict must never unlink a database another graph already opened.
        resolved.prepareDatabase(context, name)
        return Room
            .databaseBuilder(context, OrbinDatabase::class.java, name)
            // The passphrase array must stay intact for as long as the database is open: Room opens
            // lazily (on whichever thread first touches a DAO, long after this function returns) and
            // SQLCipher keeps the array by reference, re-reading it every time the connection pool
            // opens another connection. Zeroing it here to keep key material off the heap is what
            // shipped in 82-Alioth — it keyed every open with 32 zero bytes and crash-looped the app
            // with "file is not a database". [DatabaseKeyRepair] recovers the databases that created.
            .openHelperFactory(
                SelfHealingOpenHelperFactory(
                    delegate = SupportOpenHelperFactory(passphrase),
                    repair = DatabaseKeyRepair(context, passphrase, name)::repair,
                ),
            ).addMigrations(
                MIGRATION_2_3,
                MIGRATION_3_4,
                MIGRATION_4_5,
                MIGRATION_5_6,
                MIGRATION_6_7,
                MIGRATION_7_8,
                MIGRATION_8_9,
                MIGRATION_9_10,
            )
            // Only v1 predates exported schemas, so it cannot be migrated faithfully and is
            // recreated. Every version from 2 on migrates: a missing migration now fails loudly
            // at open time instead of silently dropping the user's bookmarks and history.
            .fallbackToDestructiveMigrationFrom(dropAllTables = true, 1)
            .build()
    }

    @Provides
    fun providesBoardDao(database: OrbinDatabase): BoardDao = database.boardDao()

    @Provides
    fun providesSavedThreadDao(database: OrbinDatabase): SavedThreadDao = database.savedThreadDao()

    @Provides
    fun providesBookmarkDao(database: OrbinDatabase): BookmarkDao = database.bookmarkDao()

    @Provides
    fun providesHistoryDao(database: OrbinDatabase): HistoryDao = database.historyDao()

    @Provides
    fun providesRecentSearchDao(database: OrbinDatabase): RecentSearchDao = database.recentSearchDao()

    @Provides
    fun providesDownloadDao(database: OrbinDatabase): DownloadDao = database.downloadDao()

    @Provides
    fun providesSavedSearchDao(database: OrbinDatabase): SavedSearchDao = database.savedSearchDao()
}

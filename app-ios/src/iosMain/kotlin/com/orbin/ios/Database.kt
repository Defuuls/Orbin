package com.orbin.ios

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import com.orbin.data.database.OrbinDatabase
import com.orbin.data.database.OrbinSchemaMigrations
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import okio.Path.Companion.toPath
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileProtectionCompleteUntilFirstUserAuthentication
import platform.Foundation.NSFileProtectionKey
import platform.Foundation.NSURLIsExcludedFromBackupKey
import platform.Foundation.NSUserDomainMask

/**
 * The shared database (`:storage`), opened the iOS way: SQLite bundled into the app through Room's
 * driver, in Application Support, excluded from iCloud backup. iOS Data Protection encrypts it at
 * rest; Android, which has no equivalent guarantee, encrypts its copy with SQLCipher.
 *
 * Migrations use the same SQL statements as Android, adapted to Room's multiplatform
 * `SQLiteConnection` callback.
 */
internal fun openDatabase(): OrbinDatabase {
    val migrations =
        OrbinSchemaMigrations.all.map { schemaMigration ->
            object : Migration(schemaMigration.startVersion, schemaMigration.endVersion) {
                override fun migrate(connection: SQLiteConnection) {
                    schemaMigration.statements.forEach(connection::execSQL)
                }
            }
        }
    val builder = Room.databaseBuilder<OrbinDatabase>(name = applicationSupportPath(OrbinDatabase.NAME))
    migrations.forEach { builder.addMigrations(it) }
    builder.setDriver(BundledSQLiteDriver())
    builder.setQueryCoroutineContext(Dispatchers.IO)
    return builder.build()
}

/**
 * Board preferences (followed and favourite boards, feed limits) in a DataStore file beside the
 * database, read and written by the same `BoardPreferencesStore` Android uses.
 */
internal fun openPreferences(): DataStore<Preferences> =
    PreferenceDataStoreFactory.createWithPath { applicationSupportPath(PREFERENCES_FILE).toPath() }

private const val PREFERENCES_FILE = "orbin.preferences_pb"

@OptIn(ExperimentalForeignApi::class)
private val applicationSupportDirectory: String by lazy {
    val manager = NSFileManager.defaultManager
    val directory =
        manager.URLForDirectory(
            directory = NSApplicationSupportDirectory,
            inDomain = NSUserDomainMask,
            appropriateForURL = null,
            create = true,
            error = null,
        )
    // Exclude application support data (history, bookmarks, followed boards) from iCloud backup.
    directory?.setResourceValue(value = true, forKey = NSURLIsExcludedFromBackupKey, error = null)
    val dirPath = requireNotNull(directory?.path) { "No Application Support directory" }
    // Encrypt at rest on iOS using NSFileProtectionCompleteUntilFirstUserAuthentication instead of SQLCipher.
    manager.setAttributes(
        attributes = mapOf(NSFileProtectionKey to NSFileProtectionCompleteUntilFirstUserAuthentication),
        ofItemAtPath = dirPath,
        error = null,
    )
    dirPath
}

@OptIn(ExperimentalForeignApi::class)
private fun applicationSupportPath(file: String): String {
    val manager = NSFileManager.defaultManager
    val filePath = "$applicationSupportDirectory/$file"
    listOf(filePath, "$filePath-wal", "$filePath-shm").forEach { path ->
        if (manager.fileExistsAtPath(path)) {
            manager.setAttributes(
                attributes = mapOf(NSFileProtectionKey to NSFileProtectionCompleteUntilFirstUserAuthentication),
                ofItemAtPath = path,
                error = null,
            )
        }
    }
    return filePath
}

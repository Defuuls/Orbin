package com.orbin.ios

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import com.orbin.data.settings.IosNativeLegacy
import com.orbin.data.settings.IosNativePersistenceMigration

/**
 * Copies one snapshot of the previous iOS reader into the shared store.
 * [fileUnreadable] postpones the finished marker when the hidden-thread file still has to be read.
 * Returns true once the copy has finished, including when an earlier launch finished it.
 */
internal suspend fun migrateIosNativePersistence(
    preferences: DataStore<Preferences>,
    legacy: IosNativeLegacy,
    fileUnreadable: Boolean = false,
): Boolean = IosNativePersistenceMigration.migrate(preferences, legacy, fileUnreadable)

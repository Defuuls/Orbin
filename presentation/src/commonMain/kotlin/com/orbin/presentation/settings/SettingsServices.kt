package com.orbin.presentation.settings

import com.orbin.core.model.UpdateStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/** Counts an import restored, so the screen can phrase them. */
data class BackupImportCounts(
    val boards: Int = 0,
    val bookmarks: Int = 0,
    val searches: Int = 0,
)

/**
 * Work settings ask for that is not a field on [com.orbin.domain.repository.SettingsRepository]:
 * caches, backup, update checks, encrypted-DNS fallback, and device sync.
 * Defaults do nothing, so a host wires only what that platform has.
 */
interface SettingsServices {
    val dnsFallback: Flow<Boolean>
        get() = IDLE_FLAG

    val strictMonitor: Flow<Boolean>
        get() = IDLE_FLAG

    val checkOnLaunch: Flow<Boolean>
        get() = CHECK_ON

    val deviceSync: Flow<DeviceSyncState>
        get() = IDLE_SYNC

    fun setStrictMode(enabled: Boolean) = Unit

    fun setCheckOnLaunch(enabled: Boolean) = Unit

    fun setDeviceSyncEnabled(enabled: Boolean) = Unit

    fun syncDeviceNow() = Unit

    fun deleteDeviceSync() = Unit

    suspend fun imageCacheBytes(): Long = 0

    suspend fun videoCacheBytes(): Long = 0

    suspend fun clearImageCache() = Unit

    suspend fun clearVideoCache() = Unit

    suspend fun clearWebSearchData() = Unit

    /** Reader state only this device keeps, outside the shared stores. Part of clearing activity. */
    suspend fun clearDeviceActivity() = Unit

    suspend fun exportBackup(versionName: String) = Unit

    suspend fun importBackup(text: String): BackupImportCounts = BackupImportCounts()

    fun offerAvailable(status: UpdateStatus.Available) = Unit

    private companion object {
        val IDLE_FLAG = MutableStateFlow(false)
        val CHECK_ON = MutableStateFlow(true)
        val IDLE_SYNC = MutableStateFlow(DeviceSyncState())
    }
}

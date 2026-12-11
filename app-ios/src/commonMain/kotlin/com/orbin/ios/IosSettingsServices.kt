package com.orbin.ios

import com.orbin.presentation.settings.BackupImportCounts
import com.orbin.presentation.settings.DeviceSyncState
import com.orbin.presentation.settings.SettingsServices
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Reader clean-up that lives outside the shared stores. The old and the redesigned settings both
 * run it when activity is cleared, so the two screens clear exactly the same things.
 */
internal interface ReaderCleanup {
    /** Empties the reader's in-memory image caches. */
    suspend fun clearImageCaches()

    /** Empties cached video frames, upcoming clips and web data. */
    suspend fun clearVideoCache()

    /** Forgets hidden threads, the selected thread and recently loaded threads. */
    suspend fun clearReaderState()
}

/**
 * What the redesigned settings need from iOS. Members left to the [SettingsServices] defaults are
 * ones no row visible on iOS reaches, or that iOS has nothing behind (no update checks, no cache
 * sizes); `SettingsViewModelTest.iosRowsReachOnlyTheServicesIosProvides` pins that list.
 */
internal class IosSettingsServices(
    private val backup: IosBackup,
    private val cloud: CloudSyncController,
    private val reader: ReaderCleanup,
) : SettingsServices {
    override val deviceSync: Flow<DeviceSyncState> =
        cloud.state.map { state ->
            DeviceSyncState(enabled = state.enabled, available = state.available, detail = state.detail)
        }

    override fun setDeviceSyncEnabled(enabled: Boolean) = cloud.setEnabled(enabled)

    override fun syncDeviceNow() = cloud.syncNow()

    override fun deleteDeviceSync() = cloud.deleteCloudData()

    override suspend fun clearImageCache() = reader.clearImageCaches()

    override suspend fun clearVideoCache() = reader.clearVideoCache()

    override suspend fun clearDeviceActivity() = reader.clearReaderState()

    override suspend fun exportBackup(versionName: String) {
        backup.exportToJson()
    }

    override suspend fun importBackup(text: String): BackupImportCounts {
        val (boards, bookmarks) = backup.importFromJson(text).getOrThrow()
        return BackupImportCounts(boards = boards, bookmarks = bookmarks, searches = 0)
    }
}

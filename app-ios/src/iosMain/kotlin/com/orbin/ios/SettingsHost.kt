package com.orbin.ios

import com.orbin.core.model.DownloadMediaContext
import com.orbin.core.model.DownloadRecord
import com.orbin.domain.repository.DownloadRepository
import com.orbin.presentation.flag.AppScreen
import com.orbin.presentation.flag.ScreenFlag
import com.orbin.presentation.settings.BackupImportCounts
import com.orbin.presentation.settings.DeviceSyncState
import com.orbin.presentation.settings.SettingPlatform
import com.orbin.presentation.settings.SettingsServices
import com.orbin.presentation.settings.SettingsStores
import com.orbin.presentation.settings.SettingsViewModel
import com.orbin.ui.settings.settingsViewController
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import platform.UIKit.UIViewController

private var settingsModel: SettingsViewModel? = null

/** The per-destination flag. Off keeps the existing settings screen. */
@Suppress("unused")
fun settingsRedesignEnabled(): Boolean = ScreenFlag.enabled(AppScreen.SETTINGS)

/** Compose settings. The host calls this only when [settingsRedesignEnabled] is true. */
@Suppress("unused")
fun makeSettingsController(): UIViewController {
    val model = settingsModel ?: createSettingsModel().also { settingsModel = it }
    return settingsViewController(model.state, model::onIntent) { }
}

private fun createSettingsModel(): SettingsViewModel {
    val graph = AppGraph
    val backup = nativeUiBackup()
    val cloud = nativeUiCloudSync()
    return SettingsViewModel(
        graph.providerRegistry,
        SettingsStores(
            graph.settings,
            graph.history,
            graph.search,
            IdleDownloads,
            graph.threadMemory,
            graph.bookmarks,
            graph.userSites,
            graph.addSite,
            graph.updates,
        ),
        IosSettingsServices(backup, cloud),
        SettingPlatform.IOS,
        graph.appVersion,
    )
}

private class IosSettingsServices(
    private val backup: IosBackup,
    private val cloud: CloudSyncController,
) : SettingsServices {
    override val deviceSync: Flow<DeviceSyncState> =
        cloud.state.map { state ->
            DeviceSyncState(enabled = state.enabled, available = state.available, detail = state.detail)
        }

    override fun setDeviceSyncEnabled(enabled: Boolean) = cloud.setEnabled(enabled)

    override fun syncDeviceNow() = cloud.syncNow()

    override fun deleteDeviceSync() = cloud.deleteCloudData()

    override suspend fun exportBackup(versionName: String) {
        backup.exportToJson()
    }

    override suspend fun importBackup(text: String): BackupImportCounts {
        val (boards, bookmarks) = backup.importFromJson(text).getOrThrow()
        return BackupImportCounts(boards = boards, bookmarks = bookmarks, searches = 0)
    }
}

private object IdleDownloads : DownloadRepository {
    override fun observeDownloads() = MutableStateFlow<List<DownloadRecord>>(emptyList())

    override suspend fun enqueue(
        url: String,
        fileName: String,
        boardId: String?,
        threadId: Long?,
        threadTitle: String?,
        mediaContext: DownloadMediaContext?,
        privateTarget: Boolean,
    ) = 0L

    override suspend fun refreshStatuses() = Unit

    override suspend fun clearHistory() = Unit

    override suspend fun retry(id: Long) = 0L

    override suspend fun writeTextFile(
        fileName: String,
        content: String,
    ) = false
}

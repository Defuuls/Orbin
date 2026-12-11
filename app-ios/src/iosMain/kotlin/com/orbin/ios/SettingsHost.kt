package com.orbin.ios

import com.orbin.core.model.DownloadMediaContext
import com.orbin.core.model.DownloadRecord
import com.orbin.domain.repository.DownloadRepository
import com.orbin.presentation.flags.ScreenFlags
import com.orbin.presentation.settings.SettingPlatform
import com.orbin.presentation.settings.SettingsStores
import com.orbin.presentation.settings.SettingsViewModel
import com.orbin.ui.settings.settingsViewController
import kotlinx.coroutines.flow.MutableStateFlow
import platform.UIKit.UIViewController

private var settingsModel: SettingsViewModel? = null

/** The per-destination flag. Off keeps the existing settings screen. */
@Suppress("unused")
fun settingsRedesignEnabled(): Boolean = ScreenFlags.SETTINGS

/** Compose settings. The host calls this only when [settingsRedesignEnabled] is true. */
@Suppress("unused")
fun makeSettingsController(): UIViewController {
    val model = settingsModel ?: createSettingsModel().also { settingsModel = it }
    return settingsViewController(
        model.state,
        model::onIntent,
        onExternal = { url -> NativeUiLinks.open(url) },
        onInAppBrowser = { url -> presentHelpBrowser(url) },
    )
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
        IosSettingsServices(backup, cloud, NativeReaderCleanup),
        SettingPlatform.IOS,
        graph.appVersion,
    )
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

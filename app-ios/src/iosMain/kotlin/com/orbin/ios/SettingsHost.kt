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
import platform.Foundation.NSProcessInfo
import platform.UIKit.UIViewController
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.Platform

private var settingsModel: SettingsViewModel? = null

/**
 * Decided once. [settingsRedesignEnabled], the accent and [createSettingsModel] all read it, so the
 * screen, the theme behaviour and the accent cannot disagree.
 */
@OptIn(ExperimentalNativeApi::class)
private val redesignForThisLaunch: Boolean by lazy {
    settingsRedesignChosen(
        flag = ScreenFlags.SETTINGS,
        testBuild = Platform.isDebugBinary,
        arguments = NSProcessInfo.processInfo.arguments.mapNotNull { it as? String },
    )
}

/**
 * Whether this launch shows the redesigned Settings. Off keeps the existing screen. A debug or
 * test build can open the new screen early with [SettingsRedesignLaunch.ARGUMENT]; a release
 * build ignores that argument and follows [ScreenFlags.SETTINGS].
 */
@Suppress("unused")
fun settingsRedesignEnabled(): Boolean = redesignForThisLaunch

/** Compose settings. The host calls this only when [settingsRedesignEnabled] is true. */
@Suppress("unused")
fun makeSettingsController(): UIViewController {
    val model = settingsModel ?: createSettingsModel().also { settingsModel = it }
    return settingsViewController(
        model.state,
        model::onIntent,
        onExternal = { url -> NativeUiLinks.open(url) },
        onInAppBrowser = { url, title, close -> presentHelpBrowser(url, title, close) },
    )
}

private fun createSettingsModel(): SettingsViewModel {
    val redesign = settingsRedesignEnabled()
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
        redesign = redesign,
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

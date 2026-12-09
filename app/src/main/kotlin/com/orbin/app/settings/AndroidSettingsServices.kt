package com.orbin.app.settings

import android.content.Context
import android.content.Intent
import com.orbin.core.common.network.DnsPrivacyMonitor
import com.orbin.core.model.UpdateStatus
import com.orbin.domain.repository.AppUpdater
import com.orbin.domain.repository.ImageCacheRepository
import com.orbin.domain.repository.VideoCacheRepository
import com.orbin.domain.repository.WebSearchDataRepository
import com.orbin.feature.settings.BackupService
import com.orbin.feature.settings.BackupSummary
import com.orbin.presentation.settings.BackupImportCounts
import com.orbin.presentation.settings.SettingsServices
import kotlinx.coroutines.flow.Flow

/** Android backup, caches, update checks and encrypted-DNS fallback for the settings screen. */
class AndroidSettingsServices(
    private val images: ImageCacheRepository,
    private val videos: VideoCacheRepository,
    private val webSearch: WebSearchDataRepository,
    private val dns: DnsPrivacyMonitor,
    private val updater: AppUpdater,
    private val backup: BackupService,
    private val context: Context,
) : SettingsServices {
    override val dnsFallback: Flow<Boolean> = dns.usingSystemFallback
    override val strictMonitor: Flow<Boolean> = dns.strictMode
    override val checkOnLaunch: Flow<Boolean> = updater.checkOnLaunch

    override fun setStrictMode(enabled: Boolean) = dns.setStrictMode(enabled)

    override fun setCheckOnLaunch(enabled: Boolean) = updater.setCheckOnLaunch(enabled)

    override suspend fun imageCacheBytes(): Long = images.usageBytes()

    override suspend fun videoCacheBytes(): Long = videos.usageBytes()

    override suspend fun clearImageCache() = images.clear()

    override suspend fun clearVideoCache() = videos.clear()

    override suspend fun clearWebSearchData() = webSearch.clear()

    override suspend fun exportBackup(versionName: String) {
        val json = backup.exportToJson(versionName)
        val send =
            Intent(Intent.ACTION_SEND).apply {
                type = "application/json"
                putExtra(Intent.EXTRA_TEXT, json)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    override suspend fun importBackup(text: String): BackupImportCounts {
        val summary = backup.importFromJson(text).getOrThrow()
        return summary.toCounts()
    }

    override fun offerAvailable(status: UpdateStatus.Available) = updater.offer(status)
}

private fun BackupSummary.toCounts() =
    BackupImportCounts(
        boards = subscribedBoards + favoriteBoards,
        bookmarks = bookmarks,
        searches = savedSearches,
    )

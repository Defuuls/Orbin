package com.orbin.presentation.settings

import com.orbin.domain.repository.BookmarkRepository
import com.orbin.domain.repository.DownloadRepository
import com.orbin.domain.repository.HistoryRepository
import com.orbin.domain.repository.SearchRepository
import com.orbin.domain.repository.SettingsRepository
import com.orbin.domain.repository.ThreadMemoryRepository
import com.orbin.domain.repository.UpdateRepository
import com.orbin.domain.repository.UserSiteRepository
import com.orbin.domain.sites.AddSiteUseCase

/** Repositories the settings screen reads and writes. Hosts build this from the shared graph. */
class SettingsStores(
    val repository: SettingsRepository,
    val history: HistoryRepository,
    val search: SearchRepository,
    val downloads: DownloadRepository,
    val memory: ThreadMemoryRepository,
    val bookmarks: BookmarkRepository,
    val userSites: UserSiteRepository,
    val addSite: AddSiteUseCase,
    val updates: UpdateRepository,
)

data class SiteRow(
    val id: String,
    val host: String,
    val readable: Boolean,
)

data class EngineOption(
    val id: String,
    val label: SettingsCopy,
)

sealed interface SettingsNotice {
    val copy: SettingsCopy

    data class Plain(
        override val copy: SettingsCopy,
    ) : SettingsNotice

    data class Detail(
        override val copy: SettingsCopy,
        val detail: String,
    ) : SettingsNotice

    data class Imported(
        val boards: Int,
        val bookmarks: Int,
        val searches: Int,
    ) : SettingsNotice {
        override val copy: SettingsCopy = SettingsCopy.BACKUP_IMPORTED
    }

    data class SiteAdded(
        val host: String,
        val engine: SettingsCopy,
    ) : SettingsNotice {
        override val copy: SettingsCopy = SettingsCopy.SITE_ADDED
    }

    /**
     * A clear finished, and [failed] is what did not. The names are copy keys, never an exception
     * message.
     */
    data class ClearIncomplete(
        val failed: List<SettingsCopy>,
    ) : SettingsNotice {
        override val copy: SettingsCopy = SettingsCopy.CLEAR_INCOMPLETE
    }
}

/** What the settings screen draws. Rows come from [SettingsCatalog]. */
data class SettingsPage(
    val snapshot: SettingsSnapshot,
    val rows: List<SettingRow>,
    val query: String = "",
    val openChoiceId: String? = null,
    val siteDraft: String = "",
    val sites: List<SiteRow> = emptyList(),
    val removedHosts: List<String> = emptyList(),
    val addingSite: Boolean = false,
    val engines: List<EngineOption> = emptyList(),
    val notice: SettingsNotice? = null,
    val pendingConfirm: String? = null,
    val themeName: String = "",
    val importText: String = "",
    val postFilterEditor: PostFilterEditorPage? = null,
    val request: SettingsRequest? = null,
)

/**
 * One navigation the settings screen asks the host to perform. The screen does not navigate
 * itself. The host runs this once through `HandleRequests`, then sends [SettingsIntent.ConsumeRequest].
 * External URLs have already passed [com.orbin.domain.link.LinkPolicy]. The host checks that
 * rule and Strict DNS again before opening anything.
 */
sealed interface SettingsRequest {
    /** The in-app History screen. Android only until Library flips. */
    data object OpenHistory : SettingsRequest

    data class OpenExternal(
        val url: String,
        /** Help on iOS. Every other external link uses the system browser. */
        val inAppBrowser: Boolean,
    ) : SettingsRequest
}

sealed interface SettingsIntent {
    /** The screen is on display. Cache sizes are measured again. */
    data object Appeared : SettingsIntent

    data class Toggle(
        val id: String,
    ) : SettingsIntent

    data class Choose(
        val id: String,
        val index: Int,
    ) : SettingsIntent

    data class EditText(
        val id: String,
        val text: String,
    ) : SettingsIntent

    data class Activate(
        val id: String,
    ) : SettingsIntent

    data class OpenLink(
        val id: String,
    ) : SettingsIntent

    data object ConsumeRequest : SettingsIntent

    data class Query(
        val text: String,
    ) : SettingsIntent

    data class OpenChoice(
        val id: String,
    ) : SettingsIntent

    data object CloseChoice : SettingsIntent

    data class SiteDraft(
        val text: String,
    ) : SettingsIntent

    data object AddSite : SettingsIntent

    data class PickEngine(
        val id: String,
    ) : SettingsIntent

    data object CancelEngine : SettingsIntent

    data class RemoveSite(
        val id: String,
    ) : SettingsIntent

    data object DismissNotice : SettingsIntent

    data class ThemeName(
        val text: String,
    ) : SettingsIntent

    data class ImportDraft(
        val text: String,
    ) : SettingsIntent

    data object Retry : SettingsIntent

    data object OpenPostFilters : SettingsIntent

    data object ClosePostFilters : SettingsIntent

    data class PostFilter(
        val intent: PostFilterEditorIntent,
    ) : SettingsIntent
}

package com.orbin.ios

import com.orbin.core.model.AppSettings
import com.orbin.core.model.AppThemeMode
import com.orbin.core.model.CatalogMode
import com.orbin.core.model.DohProvider
import com.orbin.core.model.PlaybackScope
import com.orbin.core.model.SharpPreviewsMode
import com.orbin.uinext.screens.SettingItem
import com.orbin.uinext.screens.SettingKind

/** One shared-settings row as the native SwiftUI Settings tab draws it. */
data class NativeSettingRow(
    val id: String,
    val label: String,
    val value: String,
    val hint: String?,
    /** "toggle", "choice", "action" or "info". */
    val kind: String,
    val isOn: Boolean,
    val options: List<String>,
    val selected: Int,
    val destructive: Boolean,
    /** Set for rows that only open a page, such as the privacy policy. */
    val url: String?,
)

/** A titled group of [NativeSettingRow]s. */
data class NativeSettingSection(
    val title: String,
    val rows: List<NativeSettingRow>,
)

/**
 * Rows the native Settings tab leaves to the full Orbin settings ("More settings"): the interface
 * switch has its own row; backup files, iCloud sync and cache clearing need objects the full app
 * owns; filter lists and per-site playback scopes need editors the native tab doesn't have yet.
 */
internal val NATIVE_SETTINGS_DEFERRED_IDS: Set<String> =
    setOf(
        SettingIds.CLEAR_IMAGE_CACHE,
        SettingIds.CLEAR_MEDIA_CACHE,
        SettingIds.FEED_COLUMNS,
        "hiddenThreadPatterns",
        "postFilterRules",
        "playbackScope",
        "inheritPlayback",
        "resetPlayback",
    )

/**
 * The shared settings, read and written through the same [ReaderSettings] and keys the full Orbin
 * settings use, so both interfaces always agree. [setAppLock] must confirm the device owner before
 * turning the lock on.
 */
internal class NativeSettings(
    private val reader: ReaderSettings,
    private val exportBackup: () -> Unit = {},
    private val importBackup: () -> Unit = {},
    private val setCloudSyncEnabled: (Boolean) -> Unit = {},
    private val syncCloudNow: () -> Unit = {},
    private val deleteCloudData: () -> Unit = {},
    private val setAppLock: (Boolean) -> Unit,
) {
    var clearArmed: Boolean = false
        private set
    var cloudDeleteArmed: Boolean = false
        private set

    fun sections(
        settings: AppSettings,
        version: AppVersion = AppVersion(),
        backup: BackupState = BackupState.Idle,
        cloudSync: CloudSyncState? = null,
    ): List<NativeSettingSection> {
        val groups =
            settingsGroups(
                settings = settings,
                clearArmed = clearArmed,
                imageCacheCleared = false,
                backup = backup,
                version = version,
                cloudSyncRows = cloudSync?.let { cloudSyncRows(it, cloudDeleteArmed) }.orEmpty(),
            ) +
                ("Playback" to playbackRows(settings, listOf(PlaybackScope() to "App defaults"), PlaybackScope()))
        return groups.mapNotNull { (title, items) ->
            val rows = items.mapNotNull(::row)
            if (rows.isEmpty()) null else NativeSettingSection(title, rows)
        }
    }

    /** Toggles or runs [id]; false when the row isn't one the native tab handles. */
    @Suppress("CyclomaticComplexMethod")
    fun activate(
        id: String,
        settings: AppSettings,
        cloudSync: CloudSyncState? = null,
    ): Boolean {
        if (id in NATIVE_SETTINGS_DEFERRED_IDS) return false
        if (reader.activatePlayback(id, settings, PlaybackScope()) || reader.activatePrivacy(id, settings)) return true
        when (id) {
            SettingIds.COVER_VIOLENT -> reader.setCoverViolentMedia(!settings.coverViolentMedia)
            SettingIds.OPEN_THREAD_COMMENTS -> reader.setOpenThreadComments(!settings.openThreadComments)
            SettingIds.AMOLED -> reader.setAmoled(!settings.amoled)
            SettingIds.APP_LOCK -> setAppLock(!settings.biometricLockEnabled)
            SettingIds.SCREEN_PRIVACY -> reader.setScreenPrivacy(!settings.screenPrivacyEnabled)
            SettingIds.OPEN_LINKS_IN_APP -> reader.setOpenLinksInApp(!settings.openLinksInApp)
            SettingIds.STRICT_DOH -> reader.setStrictDns(!settings.strictDohEnabled)
            SettingIds.SAVE_SEARCH_HISTORY -> reader.setSaveSearchHistory(!settings.saveSearchHistory)
            SettingIds.SAVE_BROWSING_HISTORY -> reader.setSaveBrowsingHistory(!settings.saveBrowsingHistory)
            SettingIds.CLEAR_ACTIVITY ->
                if (clearArmed) {
                    clearArmed = false
                    reader.clearActivity()
                } else {
                    clearArmed = true
                }
            SettingIds.EXPORT_BACKUP -> exportBackup()
            SettingIds.IMPORT_BACKUP -> importBackup()
            "cloudSyncEnable" -> setCloudSyncEnabled(cloudSync?.enabled != true)
            "cloudSyncNow" -> syncCloudNow()
            "cloudSyncDelete" ->
                if (cloudDeleteArmed) {
                    cloudDeleteArmed = false
                    deleteCloudData()
                } else {
                    cloudDeleteArmed = true
                }
            else -> return false
        }
        return true
    }

    /** Picks option [index] of the choice row [id]; false when the row isn't handled here. */
    fun select(
        id: String,
        index: Int,
        settings: AppSettings,
    ): Boolean {
        if (id in NATIVE_SETTINGS_DEFERRED_IDS) return false
        if (reader.selectPlaybackChoice(id, index, settings, PlaybackScope()) || reader.selectAppearance(id, index)) {
            return true
        }
        when (id) {
            SettingIds.THEME -> AppThemeMode.entries.getOrNull(index)?.let(reader::setThemeMode)
            SettingIds.CATALOG_MODE -> CatalogMode.entries.getOrNull(index)?.let(reader::setCatalogMode)
            SettingIds.SHARP_PREVIEWS -> SharpPreviewsMode.entries.getOrNull(index)?.let(reader::setSharpPreviews)
            SettingIds.DOH_PROVIDER -> DohProvider.entries.getOrNull(index)?.let(reader::setDohProvider)
            else -> return false
        }
        return true
    }

    /** Disarms a pending two-tap clear, as leaving the screen does in the full settings. */
    fun disarm() {
        clearArmed = false
        cloudDeleteArmed = false
    }

    private fun row(item: SettingItem): NativeSettingRow? {
        if (item.id in NATIVE_SETTINGS_DEFERRED_IDS) return null
        val kind =
            when (item.kind) {
                SettingKind.TOGGLE -> "toggle"
                SettingKind.CHOICE -> "choice"
                SettingKind.ACTION -> "action"
                SettingKind.INFO -> "info"
                SettingKind.TEXT -> return null
            }
        return NativeSettingRow(
            id = item.id,
            label = item.label,
            value = item.value,
            hint = item.hint,
            kind = kind,
            isOn = item.checked == true,
            options = item.options,
            selected = item.selected,
            destructive = item.destructive,
            url =
                when (item.id) {
                    SettingIds.PRIVACY -> PRIVACY_POLICY_URL
                    SettingIds.CONTACT -> CONTACT_URL
                    else -> null
                },
        )
    }
}

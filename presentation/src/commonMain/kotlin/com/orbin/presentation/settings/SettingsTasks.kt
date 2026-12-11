package com.orbin.presentation.settings

import com.orbin.core.common.result.OrbinResult
import com.orbin.core.model.PlaybackScope
import com.orbin.core.model.UpdateStatus
import com.orbin.domain.repository.SettingsRepository
import com.orbin.presentation.flags.ScreenFlags
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update

/** Backup, cache, theme and update actions. Kept off the view model so that class stays small. */
internal class SettingsTasks(
    private val stores: SettingsStores,
    private val services: SettingsServices,
    private val versionName: String,
    private val chrome: MutableStateFlow<Chrome>,
    private val refreshCaches: suspend () -> Unit,
    private val redesign: Boolean = ScreenFlags.SETTINGS,
) {
    suspend fun run(
        id: String,
        scope: PlaybackScope,
    ) {
        when (id) {
            "clearActivity" -> clearActivity()
            "clearDownloadHistory" -> clearDownloadHistory()
            "clearMediaCache" -> clearCaches(images = true, videos = true)
            "clearImageCache" -> clearCaches(images = true, videos = false)
            "clearVideoCache" -> clearCaches(images = false, videos = true)
            "exportBackup" -> exportBackup()
            "importBackup" -> importBackup()
            "checkUpdates" -> checkUpdates()
            "saveTheme" -> saveTheme()
            "shareTheme" -> shareTheme()
            "importTheme" -> importTheme()
            "cloudSyncNow" -> services.syncDeviceNow()
            "cloudSyncDelete" -> services.deleteDeviceSync()
            "releaseNotes" -> notice(SettingsCopy.RELEASE_BODY)
            "resetPlayback" -> stores.repository.setPlaybackSettings(scope, resetScope(scope))
            else -> Unit
        }
    }

    private suspend fun clearActivity() {
        val failed = mutableListOf<SettingsCopy>()

        suspend fun step(
            name: SettingsCopy,
            block: suspend () -> Unit,
        ) {
            try {
                block()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                failed += name
            }
        }
        step(SettingsCopy.CLEAR_NAME_HISTORY) { stores.history.clear() }
        step(SettingsCopy.CLEAR_NAME_MEMORY) { stores.memory.clear() }
        step(SettingsCopy.CLEAR_NAME_SEARCH) { stores.search.clearRecentQueries() }
        step(SettingsCopy.CLEAR_NAME_WEB) { services.clearWebSearchData() }
        step(SettingsCopy.CLEAR_NAME_IMAGES) { services.clearImageCache() }
        step(SettingsCopy.CLEAR_NAME_VIDEOS) { services.clearVideoCache() }
        step(SettingsCopy.CLEAR_NAME_DEVICE) { services.clearDeviceActivity() }
        if (failed.isEmpty()) {
            notice(SettingsCopy.CLEARED)
        } else {
            chrome.update { it.copy(notice = SettingsNotice.ClearIncomplete(failed.toList())) }
        }
        refreshCaches()
    }

    private suspend fun clearDownloadHistory() {
        val ok = runSteps(listOf { stores.downloads.clearHistory() })
        notice(if (ok) SettingsCopy.CLEARED else SettingsCopy.CLEAR_FAILED)
    }

    private suspend fun clearCaches(
        images: Boolean,
        videos: Boolean,
    ) {
        val steps = mutableListOf<suspend () -> Unit>()
        if (images) steps += { services.clearImageCache() }
        if (videos) steps += { services.clearVideoCache() }
        val ok = runSteps(steps)
        notice(if (ok) SettingsCopy.CLEARED else SettingsCopy.CLEAR_FAILED)
        refreshCaches()
    }

    private suspend fun exportBackup() {
        val ok = runSteps(listOf { services.exportBackup(versionName) })
        notice(if (ok) SettingsCopy.BACKUP_EXPORTED else SettingsCopy.BACKUP_FAILED)
    }

    private suspend fun importBackup() {
        try {
            val counts = services.importBackup(chrome.value.importText)
            chrome.update {
                it.copy(notice = SettingsNotice.Imported(counts.boards, counts.bookmarks, counts.searches))
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            notice(SettingsCopy.BACKUP_INVALID)
        }
    }

    private suspend fun checkUpdates() {
        chrome.update { it.copy(updateDetail = SettingsCopy.UPDATE_CHECKING) }
        when (val result = stores.updates.checkForUpdate(versionName)) {
            is OrbinResult.Success -> showUpdate(result.data)
            is OrbinResult.Failure -> {
                chrome.update {
                    it.copy(
                        updateDetail = SettingsCopy.UPDATE_FAILED,
                        notice = SettingsNotice.Plain(SettingsCopy.UPDATE_FAILED),
                    )
                }
            }
        }
    }

    private fun showUpdate(status: UpdateStatus) {
        if (status is UpdateStatus.Available) {
            services.offerAvailable(status)
            chrome.update { it.copy(updateDetail = SettingsCopy.UPDATE_AVAILABLE, updateName = status.name) }
        } else {
            chrome.update {
                it.copy(
                    updateDetail = SettingsCopy.UP_TO_DATE,
                    updateName = "",
                    notice = SettingsNotice.Plain(SettingsCopy.UP_TO_DATE),
                )
            }
        }
    }

    private suspend fun saveTheme() {
        val name = chrome.value.themeName.trim()
        if (name.isEmpty()) {
            notice(SettingsCopy.THEME_INVALID)
            return
        }
        val settings = stores.repository.settings.first()
        val text = ThemeText.capture(settings, name, redesign)
        stores.repository.setSavedThemes(ThemeText.withSaved(settings.savedThemes, text, name))
        notice(SettingsCopy.THEME_SAVED)
    }

    private suspend fun shareTheme() {
        val settings = stores.repository.settings.first()
        val name =
            chrome.value.themeName
                .trim()
                .ifEmpty { "Theme" }
        detail(SettingsCopy.SHARE_THEME, ThemeText.capture(settings, name, redesign))
    }

    private suspend fun importTheme() {
        val parsed = ThemeText.parse(chrome.value.importText, redesign) ?: return notice(SettingsCopy.THEME_INVALID)
        val repo = stores.repository
        repo.applyImportedTheme(parsed, redesign)
        val settings = repo.settings.first()
        val text = chrome.value.importText.trim()
        repo.setSavedThemes(ThemeText.withSaved(settings.savedThemes, text, parsed.name))
        notice(SettingsCopy.THEME_IMPORTED)
    }

    private fun notice(copy: SettingsCopy) {
        chrome.update { it.copy(notice = SettingsNotice.Plain(copy)) }
    }

    private fun detail(
        copy: SettingsCopy,
        text: String,
    ) {
        chrome.update { it.copy(notice = SettingsNotice.Detail(copy, text)) }
    }

    private suspend fun runSteps(steps: List<suspend () -> Unit>): Boolean {
        var ok = true
        steps.forEach { step ->
            try {
                step()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                ok = false
            }
        }
        return ok
    }
}

/** Accent and custom colour stay stored while the redesign is on. Old files are still accepted. */
internal suspend fun SettingsRepository.applyImportedTheme(
    parsed: ThemeText.Parsed,
    redesign: Boolean,
) {
    setAmoled(parsed.amoled)
    if (!redesign) {
        setAccentTheme(parsed.accent)
        setCustomColor(parsed.color)
    }
    setReaderFonts(parsed.fonts)
}

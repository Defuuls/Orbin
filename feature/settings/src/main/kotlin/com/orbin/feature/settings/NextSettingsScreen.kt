@file:Suppress("CyclomaticComplexMethod")

package com.orbin.feature.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.orbin.core.model.PlaybackScope
import com.orbin.core.model.UpdateStatus
import com.orbin.uinext.components.NextSnackbarHostState
import com.orbin.uinext.screens.SettingItem
import com.orbin.uinext.screens.SettingKind
import com.orbin.uinext.screens.SettingsScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val CLEAR_ARMED_MS = 4_000L
private const val BACKUP_FILE_NAME = "orbin-backup.zip"
private const val BYTES_PER_MB = 1024L * 1024L

/**
 * A grouped settings page backed by the existing persisted controls.
 * System actions such as backup import/export stay in the platform layer.
 */
@Composable
fun NextSettingsScreen(
    snackbarHostState: NextSnackbarHostState,
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = hiltViewModel(),
    onBack: (() -> Unit)? = null,
    onNavigate: ((String) -> Unit)? = null,
    bottomBar: (@Composable () -> Unit)? = null,
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val availablePlaybackScopes by viewModel.playbackScopes.collectAsStateWithLifecycle()
    val sites by viewModel.providers.collectAsStateWithLifecycle()
    val playbackScopes =
        remember(availablePlaybackScopes, sites, settings.playbackPreferences.overrides) {
            (
                availablePlaybackScopes +
                    settings.playbackPreferences.overrides.map { override ->
                        val site =
                            sites.firstOrNull { it.id.value == override.scope.providerId }?.displayName
                                ?: override.scope.providerId
                        PlaybackScopeChoice(
                            override.scope,
                            if (override.scope.isBoard) "$site · /${override.scope.boardId}/" else site,
                        )
                    }
            ).distinctBy { it.scope }
        }
    var playbackProvider by rememberSaveable { mutableStateOf("") }
    var playbackBoard by rememberSaveable { mutableStateOf("") }
    val playbackScope = PlaybackScope(playbackProvider, playbackBoard)
    val backupStatus by viewModel.backupStatus.collectAsStateWithLifecycle()
    val themeMessage by viewModel.themeMessage.collectAsStateWithLifecycle()
    var pickingColor by rememberSaveable { mutableStateOf(false) }
    val updateCheck by viewModel.updateCheck.collectAsStateWithLifecycle()
    val checkUpdatesOnLaunch by viewModel.checkUpdatesOnLaunch.collectAsStateWithLifecycle()
    val strictDns by viewModel.strictDns.collectAsStateWithLifecycle()
    val dnsFallbackActive by viewModel.dnsFallbackActive.collectAsStateWithLifecycle()
    val imageCacheUsageBytes by viewModel.imageCacheUsageBytes.collectAsStateWithLifecycle()
    val videoCacheUsageBytes by viewModel.videoCacheUsageBytes.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val strings = remember(context) { context.settingsStrings() }
    val scope = rememberCoroutineScope()
    var expanded by rememberSaveable { mutableStateOf<String?>(null) }
    var clearArmed by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(clearArmed) {
        if (clearArmed) {
            delay(CLEAR_ARMED_MS)
            clearArmed = false
            haptics.performHapticFeedback(HapticFeedbackType.ToggleOff)
        }
    }

    // The ViewModel produces the text and never sees a SAF URI; writing the file is this side's job.
    val backupExporter =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
            uri ?: return@rememberLauncherForActivityResult
            viewModel.exportBackupArchive(appVersionName(context)) { path ->
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { output ->
                        java.io
                            .File(path)
                            .inputStream()
                            .use { input -> input.copyBackupArchiveTo(output) }
                    } ?: error("Could not open the selected file for writing")
                }
            }
        }
    val backupImporter =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            uri ?: return@rememberLauncherForActivityResult
            viewModel.importBackupArchive {
                withContext(Dispatchers.IO) {
                    val staged = java.io.File.createTempFile("orbin-import-", ".archive", context.cacheDir)
                    var completed = false
                    try {
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            staged.outputStream().use { output -> input.copyBackupArchiveTo(output) }
                        } ?: error("Could not open the selected file for reading")
                        staged.absolutePath.also { completed = true }
                    } finally {
                        if (!completed) staged.delete()
                    }
                }
            }
        }

    LaunchedEffect(themeMessage) {
        val message = themeMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.clearThemeMessage()
    }
    if (pickingColor) {
        ColorPickerDialog(
            initialArgb = settings.customColorArgb,
            onPick = { argb ->
                viewModel.setCustomColor(argb)
                pickingColor = false
            },
            onDismiss = { pickingColor = false },
        )
    }
    LaunchedEffect(backupStatus) {
        val status = backupStatus ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(status.message(strings))
        viewModel.clearBackupStatus()
    }
    // The row itself reports progress; the snackbar says how a finished check went. A newer
    // release says so in the app-wide update dialog instead, which can install it.
    LaunchedEffect(updateCheck) {
        val message = updateCheck.snackbarMessage(strings) ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message = message, withDismissAction = true)
        viewModel.clearUpdateCheck()
    }

    val cacheLabel = imageCacheUsageBytes.cacheSizeLabel(strings)
    val videoCacheLabel = videoCacheUsageBytes.cacheSizeLabel(strings)
    val mediaCacheLabel = (imageCacheUsageBytes + videoCacheUsageBytes).cacheSizeLabel(strings)
    val model =
        remember(
            settings,
            updateCheck,
            cacheLabel,
            videoCacheLabel,
            mediaCacheLabel,
            clearArmed,
            checkUpdatesOnLaunch,
            strictDns,
            dnsFallbackActive,
        ) {
            buildSettings(
                settings,
                viewModel,
                updateCheck.rowValue(context, strings),
                strings,
                cacheLabel,
                videoCacheLabel,
                clearArmed,
                checkUpdatesOnLaunch,
                DnsRowState(strict = strictDns, fallbackActive = dnsFallbackActive),
                mediaCacheLabel = mediaCacheLabel,
            )
        }

    val versionName = remember(context) { appVersionName(context) }
    val allGroups =
        remember(
            model.groups,
            settings.playbackPreferences,
            settings.openThreadComments,
            playbackScopes,
            playbackScope,
        ) {
            model.groups + ("Playback" to playbackRows(settings, playbackScopes, playbackScope))
        }

    com.orbin.uisync.theme.ReaderTheme {
        SettingsScreen(
            subtitle = versionName,
            bottomBar = bottomBar,
            groups = allGroups,
            onBack = onBack,
            onNavigate = onNavigate,
            enabledSiteCount = sites.size,
            expandedId = expanded,
            onActivate = { item ->
                if (item.id == "playbackScope") viewModel.loadPlaybackBoards()
                val preferences = settings.playbackPreferences
                val playback = preferences.forScope(playbackScope)
                val updatedPlayback =
                    when (item.id) {
                        "startMuted" -> playback.copy(startMuted = !playback.startMuted)
                        "loopVideos" -> playback.copy(loopVideos = !playback.loopVideos)
                        "inheritPlayback" -> if (preferences.hasOverride(playbackScope)) null else playback
                        else -> null
                    }
                if (item.id == "openThreadComments") {
                    viewModel.setOpenThreadComments(!settings.openThreadComments)
                } else if (item.id in
                    setOf("startMuted", "loopVideos", "inheritPlayback", "resetPlayback")
                ) {
                    viewModel.setPlaybackSettings(playbackScope, updatedPlayback)
                } else {
                    when (item.kind) {
                        SettingKind.TOGGLE -> model.toggle(item.id)
                        SettingKind.CHOICE, SettingKind.TEXT ->
                            expanded = if (expanded == item.id) null else item.id
                        SettingKind.ACTION ->
                            dispatch(
                                item = item,
                                actions =
                                    SettingsActions(
                                        onExport = { backupExporter.launch(BACKUP_FILE_NAME) },
                                        onImport = {
                                            backupImporter.launch(
                                                arrayOf(
                                                    "application/zip",
                                                    "application/json",
                                                    "application/octet-stream",
                                                ),
                                            )
                                        },
                                        onClear = {
                                            if (clearArmed) {
                                                clearArmed = false
                                                viewModel.clearLocalActivity { failed ->
                                                    scope.launch {
                                                        val message =
                                                            if (failed.isEmpty()) {
                                                                strings.get(R.string.settings_clear_activity_done)
                                                            } else {
                                                                clearActivityFailureMessage(strings, failed)
                                                            }
                                                        snackbarHostState.showSnackbar(message)
                                                    }
                                                }
                                            } else {
                                                clearArmed = true
                                            }
                                        },
                                        onClearMediaCache = {
                                            viewModel.clearMediaCache { cleared ->
                                                scope.launch {
                                                    snackbarHostState.showSnackbar(
                                                        strings.get(
                                                            if (cleared) {
                                                                R.string.settings_clear_media_cache_done
                                                            } else {
                                                                R.string.settings_clear_media_cache_failed
                                                            },
                                                        ),
                                                    )
                                                }
                                            }
                                        },
                                        onClearImageCache = viewModel::clearImageCache,
                                        onClearVideoCache = viewModel::clearVideoCache,
                                        onPickColor = { pickingColor = true },
                                        onShareTheme = { shareTheme(context, settings) },
                                        onCheckUpdates = {
                                            if (updateCheck != UpdateCheckState.Checking) {
                                                viewModel.checkForUpdate(appVersionName(context))
                                            }
                                        },
                                    ),
                            )
                        SettingKind.INFO -> Unit
                    }
                }
            },
            onSelectOption = { item, index ->
                if (item.id == "playbackScope") {
                    playbackScopes.getOrNull(index)?.scope?.let {
                        playbackProvider = it.providerId
                        playbackBoard = it.boardId
                    }
                } else if (item.id == "autoplay" && index in 0..1) {
                    viewModel.setPlaybackSettings(
                        playbackScope,
                        settings.playbackPreferences.forScope(playbackScope).copy(autoplay = index == 1),
                    )
                } else if (item.id == "preloadNextClip" && index in 0..1) {
                    viewModel.setPlaybackSettings(
                        playbackScope,
                        settings.playbackPreferences.forScope(playbackScope).copy(preloadNextClip = index == 1),
                    )
                } else {
                    model.choose(item.id, index)
                }
                expanded = null
            },
            onCommitText = { item, value ->
                model.commit(item.id, value)
                expanded = null
            },
            onCommitFilters = { item, rules -> viewModel.commitFilters(item.id, rules) },
            modifier = modifier,
        )
    }
}

private data class SettingsActions(
    val onExport: () -> Unit,
    val onImport: () -> Unit,
    val onClear: () -> Unit,
    val onClearMediaCache: () -> Unit,
    val onClearImageCache: () -> Unit,
    val onClearVideoCache: () -> Unit,
    val onPickColor: () -> Unit,
    val onShareTheme: () -> Unit,
    val onCheckUpdates: () -> Unit,
)

private fun dispatch(
    item: SettingItem,
    actions: SettingsActions,
) {
    when (item.id) {
        "exportBackup" -> actions.onExport()
        "importBackup" -> actions.onImport()
        "clearActivity" -> actions.onClear()
        "clearMediaCache" -> actions.onClearMediaCache()
        "clearImageCache" -> actions.onClearImageCache()
        "clearVideoCache" -> actions.onClearVideoCache()
        "checkUpdates" -> actions.onCheckUpdates()
        CUSTOM_COLOR -> actions.onPickColor()
        SHARE_THEME -> actions.onShareTheme()
    }
}

/**
 * Hands the current look to the system share sheet as plain text (its JSON), which another Orbin
 * pastes into "Import a theme". Nothing leaves the device unless the reader sends it somewhere.
 */
private fun shareTheme(
    context: android.content.Context,
    settings: com.orbin.core.model.AppSettings,
) {
    val theme = ThemeSharing.current(settings, "Orbin theme")
    val send =
        android.content.Intent(android.content.Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(android.content.Intent.EXTRA_SUBJECT, theme.name)
            putExtra(android.content.Intent.EXTRA_TEXT, theme.toJson())
        }
    context.startActivity(
        android.content.Intent
            .createChooser(send, null)
            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
    )
}

private fun Long.cacheSizeLabel(strings: SettingsStrings): String {
    if (this <= 0L) return strings.get(R.string.settings_image_cache_empty)
    val megabytes = this.toDouble() / BYTES_PER_MB
    return if (megabytes < 1.0) {
        strings.get(R.string.settings_image_cache_small)
    } else {
        strings.get(R.string.settings_image_cache_size, megabytes.toInt())
    }
}

private fun BackupStatus.message(strings: SettingsStrings): String =
    when (this) {
        BackupStatus.Exported -> strings.get(R.string.settings_backup_saved)
        is BackupStatus.Imported ->
            (
                if (summary.skippedUnknownProvider > 0) {
                    strings.get(
                        R.string.settings_backup_restored_skipped,
                        summary.subscribedBoards,
                        summary.bookmarks,
                        summary.savedSearches,
                        summary.skippedUnknownProvider,
                    )
                } else {
                    strings.get(
                        R.string.settings_backup_restored,
                        summary.subscribedBoards,
                        summary.bookmarks,
                        summary.savedSearches,
                    )
                }
            ) +
                if (summary.mediaFiles >
                    0
                ) {
                    strings.get(R.string.settings_backup_restored_media, summary.mediaFiles)
                } else {
                    ""
                }
        is BackupStatus.Failed -> message
    }

private fun UpdateCheckState.snackbarMessage(strings: SettingsStrings): String? =
    when (this) {
        UpdateCheckState.Idle, UpdateCheckState.Checking -> null
        is UpdateCheckState.Failed -> strings.get(R.string.settings_check_failed_message, message)
        is UpdateCheckState.Result ->
            when (status) {
                UpdateStatus.UpToDate -> strings.get(R.string.settings_up_to_date_message)
                // Shown by the update dialog rather than a snackbar.
                is UpdateStatus.Available -> null
            }
    }

private fun UpdateCheckState.rowValue(
    context: android.content.Context,
    strings: SettingsStrings,
): String =
    when (this) {
        UpdateCheckState.Idle -> appVersionName(context).ifBlank { strings.get(R.string.settings_unknown_build) }
        UpdateCheckState.Checking -> strings.get(R.string.settings_checking)
        is UpdateCheckState.Failed -> strings.get(R.string.settings_check_failed)
        is UpdateCheckState.Result ->
            when (status) {
                UpdateStatus.UpToDate -> strings.get(R.string.settings_up_to_date)
                is UpdateStatus.Available -> strings.get(R.string.settings_update_available, status.tag)
            }
    }

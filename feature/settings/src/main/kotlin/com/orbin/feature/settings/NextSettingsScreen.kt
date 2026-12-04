@file:Suppress("CyclomaticComplexMethod", "LongMethod")

package com.orbin.feature.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.orbin.core.designsystem.theme.OrbinDesignTokens
import com.orbin.core.model.BoardId
import com.orbin.core.model.PlaybackScope
import com.orbin.core.model.ProviderId
import com.orbin.core.model.UpdateStatus
import com.orbin.uinext.components.Hairline
import com.orbin.uinext.components.NextSnackbarHostState
import com.orbin.uinext.components.NextTextField
import com.orbin.uinext.components.OrbinConfirmDialog
import com.orbin.uinext.components.OrbinTextButton
import com.orbin.uinext.components.ReaderAppBarTags
import com.orbin.uinext.components.ReaderIcons
import com.orbin.uinext.components.reader
import com.orbin.uinext.screens.SettingItem
import com.orbin.uinext.screens.SettingKind
import com.orbin.uinext.tokens.OrbinType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val CLEAR_ARMED_MS = 4_000L
private const val BACKUP_FILE_NAME = "orbin-backup.zip"
private const val BYTES_PER_MB = 1024L * 1024L
private const val MAX_INLINE_CHOICE_OPTIONS = 8

/**
 * A 12-section power-user settings screen with pinned search, per-section Advanced disclosures,
 * per-section resets, per-board overrides, and backup import/export.
 */
@Composable
fun NextSettingsScreen(
    snackbarHostState: NextSnackbarHostState,
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = hiltViewModel(),
    onBack: (() -> Unit)? = null,
    @Suppress("UnusedParameter") onNavigate: ((String) -> Unit)? = null,
    bottomBar: (@Composable () -> Unit)? = null,
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val availablePlaybackScopes by viewModel.playbackScopes.collectAsStateWithLifecycle()
    val allBoardOverrides by viewModel.allBoardOverrides.collectAsStateWithLifecycle()
    val playbackScopes =
        remember(availablePlaybackScopes, settings.playbackPreferences.overrides) {
            (
                availablePlaybackScopes +
                    settings.playbackPreferences.overrides.map { override ->
                        val site =
                            viewModel.providers.firstOrNull { it.id.value == override.scope.providerId }?.displayName
                                ?: override.scope.providerId
                        PlaybackScopeChoice(
                            override.scope,
                            if (override.scope.isBoard) "$site · /${override.scope.boardId}/" else site,
                        )
                    }
            ).distinctBy { it.scope }
        }
    val boardChoices = remember(playbackScopes) { playbackScopes.filter { it.scope.isBoard } }
    var playbackProvider by rememberSaveable { mutableStateOf("") }
    var playbackBoard by rememberSaveable { mutableStateOf("") }
    val playbackScope = PlaybackScope(playbackProvider, playbackBoard)

    var selectedBoardProvider by rememberSaveable { mutableStateOf("") }
    var selectedBoardId by rememberSaveable { mutableStateOf("") }
    val selectedBoardKey =
        remember(selectedBoardProvider, selectedBoardId) {
            if (selectedBoardProvider.isNotEmpty() && selectedBoardId.isNotEmpty()) {
                BoardKey(ProviderId(selectedBoardProvider), BoardId(selectedBoardId))
            } else {
                null
            }
        }
    var pickingBoard by rememberSaveable { mutableStateOf(false) }

    val backupStatus by viewModel.backupStatus.collectAsStateWithLifecycle()
    val themeMessage by viewModel.themeMessage.collectAsStateWithLifecycle()
    var pickingColor by rememberSaveable { mutableStateOf(false) }
    var confirmingRestoreAll by rememberSaveable { mutableStateOf(false) }
    val updateCheck by viewModel.updateCheck.collectAsStateWithLifecycle()
    val checkUpdatesOnLaunch by viewModel.checkUpdatesOnLaunch.collectAsStateWithLifecycle()
    val strictDns by viewModel.strictDns.collectAsStateWithLifecycle()
    val dnsFallbackActive by viewModel.dnsFallbackActive.collectAsStateWithLifecycle()
    val imageCacheUsageBytes by viewModel.imageCacheUsageBytes.collectAsStateWithLifecycle()
    val videoCacheUsageBytes by viewModel.videoCacheUsageBytes.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val strings = remember(context) { context.settingsStrings() }
    val scope = rememberCoroutineScope()
    var expandedTextId by rememberSaveable { mutableStateOf<String?>(null) }
    var choiceId by rememberSaveable { mutableStateOf<String?>(null) }
    var expandedAdvancedSections by rememberSaveable { mutableStateOf(setOf<String>()) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var clearArmed by remember { mutableStateOf(false) }
    LaunchedEffect(clearArmed) {
        if (clearArmed) {
            delay(CLEAR_ARMED_MS)
            clearArmed = false
        }
    }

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
    if (pickingBoard) {
        BoardPickerDialog(
            choices = boardChoices,
            onPick = { picked ->
                selectedBoardProvider = picked.scope.providerId
                selectedBoardId = picked.scope.boardId
                pickingBoard = false
            },
            onDismiss = { pickingBoard = false },
        )
    }
    if (confirmingRestoreAll) {
        OrbinConfirmDialog(
            title = "Restore all defaults?",
            message = "This resets every settings section back to its default values.",
            confirmLabel = "Restore",
            onConfirm = {
                confirmingRestoreAll = false
                viewModel.restoreAllDefaults()
                scope.launch { snackbarHostState.showSnackbar("Restored all default settings") }
            },
            onDismiss = { confirmingRestoreAll = false },
        )
    }
    LaunchedEffect(backupStatus) {
        val status = backupStatus ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(status.message(strings))
        viewModel.clearBackupStatus()
    }
    LaunchedEffect(updateCheck) {
        val message = updateCheck.snackbarMessage(strings) ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message = message, withDismissAction = true)
        viewModel.clearUpdateCheck()
    }

    val cacheLabel = imageCacheUsageBytes.cacheSizeLabel(strings)
    val videoCacheLabel = videoCacheUsageBytes.cacheSizeLabel(strings)
    val mediaCacheLabel = (imageCacheUsageBytes + videoCacheUsageBytes).cacheSizeLabel(strings)
    val playbackSectionRows =
        remember(settings.playbackPreferences, settings.openThreadComments, playbackScopes, playbackScope) {
            playbackRows(settings, playbackScopes, playbackScope)
        }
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
            playbackSectionRows,
        ) {
            buildSettings(
                settings = settings,
                vm = viewModel,
                updateState = updateCheck.rowValue(context, strings),
                strings = strings,
                imageCacheLabel = cacheLabel,
                videoCacheLabel = videoCacheLabel,
                clearArmed = clearArmed,
                checkUpdatesOnLaunch = checkUpdatesOnLaunch,
                dns = DnsRowState(strict = strictDns, fallbackActive = dnsFallbackActive),
                mediaCacheLabel = mediaCacheLabel,
                playbackRows = playbackSectionRows,
            )
        }

    val allRows = remember(model) { model.sections.flatMap { it.rows + it.advancedRows } }
    val choice = allRows.firstOrNull { it.id == choiceId }
    val fullPageChoice = choice?.takeIf { it.id == "playbackScope" || it.options.size > MAX_INLINE_CHOICE_OPTIONS }
    val visibleSections =
        remember(model.sections, searchQuery) {
            filterPowerUserSections(model.sections, searchQuery)
        }

    val closeLocal: () -> Unit = {
        when {
            choiceId != null -> choiceId = null
            searchQuery.isNotBlank() -> searchQuery = ""
        }
    }
    val localBack = choiceId != null || searchQuery.isNotBlank()
    NavigationBackHandler(
        state = rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = localBack,
        onBackCompleted = closeLocal,
    )

    val showSnackbar: (Int) -> Unit = { resId ->
        scope.launch { snackbarHostState.showSnackbar(strings.get(resId)) }
    }
    val actions =
        SettingsActions(
            onExport = { backupExporter.launch(BACKUP_FILE_NAME) },
            onImport = {
                backupImporter.launch(arrayOf("application/zip", "application/json", "application/octet-stream"))
            },
            onClear = {
                if (!clearArmed) {
                    clearArmed = true
                } else {
                    clearArmed = false
                    viewModel.clearLocalActivity { cleared ->
                        val msg =
                            if (cleared) {
                                R.string.settings_clear_activity_done
                            } else {
                                R.string.settings_clear_activity_failed
                            }
                        showSnackbar(msg)
                    }
                }
            },
            onClearMediaCache = {
                viewModel.clearMediaCache { cleared ->
                    val msg =
                        if (cleared) {
                            R.string.settings_clear_media_cache_done
                        } else {
                            R.string.settings_clear_media_cache_failed
                        }
                    showSnackbar(msg)
                }
            },
            onClearImageCache = viewModel::clearImageCache,
            onClearVideoCache = viewModel::clearVideoCache,
            onPickColor = { pickingColor = true },
            onShareTheme = { shareTheme(context, settings) },
            onCheckUpdates = {
                if (updateCheck != UpdateCheckState.Checking) viewModel.checkForUpdate(appVersionName(context))
            },
            onRestoreAllDefaults = { confirmingRestoreAll = true },
        )
    val handleActivate: (SettingItem) -> Unit = { item ->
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
        when {
            item.id == "openThreadComments" -> viewModel.setOpenThreadComments(!settings.openThreadComments)
            item.id in setOf("startMuted", "loopVideos", "inheritPlayback", "resetPlayback") ->
                viewModel.setPlaybackSettings(playbackScope, updatedPlayback)
            item.kind == SettingKind.TOGGLE -> model.toggle(item.id)
            item.kind == SettingKind.CHOICE && (item.options.size > 2 || item.id == "playbackScope") ->
                choiceId = if (choiceId == item.id) null else item.id
            item.kind == SettingKind.TEXT -> expandedTextId = if (expandedTextId == item.id) null else item.id
            item.kind == SettingKind.ACTION -> dispatch(item, actions)
        }
    }

    val handleSelectOption: (SettingItem, Int) -> Unit = { item, index ->
        when {
            item.id == "playbackScope" ->
                playbackScopes.getOrNull(index)?.scope?.let {
                    playbackProvider = it.providerId
                    playbackBoard = it.boardId
                }
            item.id == "autoplay" && index in 0..1 ->
                viewModel.setPlaybackSettings(
                    playbackScope,
                    settings.playbackPreferences.forScope(playbackScope).copy(autoplay = index == 1),
                )
            item.id == "preloadNextClip" && index in 0..1 ->
                viewModel.setPlaybackSettings(
                    playbackScope,
                    settings.playbackPreferences.forScope(playbackScope).copy(preloadNextClip = index == 1),
                )
            else -> model.choose(item.id, index)
        }
        choiceId = null
    }

    val listState = rememberLazyListState()
    com.orbin.uisync.theme.ReaderTheme {
        Column(
            modifier
                .fillMaxSize()
                .background(reader.background)
                .testTag("reader-settings-root"),
        ) {
            FlatSettingsTopBar(
                title = fullPageChoice?.label ?: "Settings",
                onBack = if (localBack) closeLocal else onBack,
            )
            if (fullPageChoice == null) {
                PinnedSettingsSearchBar(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                )
            }
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
            ) {
                val contentModifier = Modifier.align(Alignment.TopCenter).widthIn(max = 720.dp).fillMaxSize()
                if (fullPageChoice != null) {
                    FullPageChoiceList(fullPageChoice, contentModifier) { index ->
                        handleSelectOption(fullPageChoice, index)
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = contentModifier.imePadding().testTag("settings-list"),
                        contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp),
                    ) {
                        if (searchQuery.isBlank() ||
                            searchQuery.contains("board", ignoreCase = true) ||
                            searchQuery.contains("override", ignoreCase = true)
                        ) {
                            item(key = "board-overrides") {
                                PerBoardOverridesCard(
                                    boardChoices = boardChoices,
                                    selectedBoardKey = selectedBoardKey,
                                    overrideSettings = selectedBoardKey?.let { allBoardOverrides[it] },
                                    onOpenBoardPicker = {
                                        viewModel.loadPlaybackBoards()
                                        pickingBoard = true
                                    },
                                    onUpdateOverride = { updated ->
                                        selectedBoardKey?.let { viewModel.setBoardOverride(it, updated) }
                                    },
                                    onUseGlobal = {
                                        selectedBoardKey?.let { viewModel.useGlobalBoardOverride(it) }
                                    },
                                )
                            }
                        }
                        if (visibleSections.isEmpty()) {
                            item(key = "empty") {
                                Text(
                                    text = "No matching settings",
                                    style = OrbinType.body,
                                    color = reader.inkMuted,
                                    modifier = Modifier.padding(OrbinDesignTokens.GUTTER.dp),
                                )
                            }
                        }
                        items(visibleSections, key = { it.id }) { section ->
                            PowerSettingsSectionCard(
                                section = section,
                                advancedExpanded = section.id in expandedAdvancedSections,
                                showDisclosuresAndReset = searchQuery.isBlank(),
                                expandedTextId = expandedTextId,
                                choicePopupId = choiceId,
                                onToggleAdvanced = {
                                    expandedAdvancedSections =
                                        if (section.id in expandedAdvancedSections) {
                                            expandedAdvancedSections - section.id
                                        } else {
                                            expandedAdvancedSections + section.id
                                        }
                                },
                                onResetSection = {
                                    viewModel.resetSection(section.id)
                                    scope.launch {
                                        snackbarHostState.showSnackbar("Reset ${section.title} to defaults")
                                    }
                                },
                                onActivate = handleActivate,
                                onSelectOption = handleSelectOption,
                                onDismissChoice = { choiceId = null },
                                onCommitText = { item, value ->
                                    model.commit(item.id, value)
                                    expandedTextId = null
                                },
                                onCommitFilters = { item, rules -> viewModel.commitFilters(item.id, rules) },
                            )
                        }
                    }
                }
            }
            if (bottomBar != null && !localBack) {
                Box(Modifier.fillMaxWidth().testTag("settings-bottom-navigation")) { bottomBar.invoke() }
            }
        }
    }
}

@Composable
private fun FlatSettingsTopBar(
    title: String,
    onBack: (() -> Unit)?,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(reader.background)
            .testTag(ReaderAppBarTags.BAR)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .padding(horizontal = OrbinDesignTokens.GUTTER.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (onBack != null) {
                Box(
                    Modifier
                        .size(OrbinDesignTokens.TOUCH_TARGET_DP.dp)
                        .clip(RoundedCornerShape(OrbinDesignTokens.CONTROL_CORNER.dp))
                        .background(reader.surfaceVariant)
                        .border(
                            OrbinDesignTokens.HAIRLINE.dp,
                            reader.hairline,
                            RoundedCornerShape(OrbinDesignTokens.CONTROL_CORNER.dp),
                        ).clickable(role = Role.Button, onClick = onBack)
                        .semantics { contentDescription = "Back" },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        ReaderIcons.Back,
                        contentDescription = null,
                        tint = reader.ink,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Text(
                text = title,
                style = OrbinType.appBarTitle.copy(fontWeight = FontWeight.Bold),
                color = reader.ink,
                modifier = Modifier.weight(1f).testTag(ReaderAppBarTags.TITLE).semantics { heading() },
            )
        }
        Hairline()
    }
}

@Composable
private fun PinnedSettingsSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(reader.background)
            .padding(horizontal = OrbinDesignTokens.GUTTER.dp, vertical = OrbinDesignTokens.SPACE_S.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            NextTextField(
                value = query,
                onValueChange = onQueryChange,
                placeholder = "Search settings",
                modifier =
                    Modifier
                        .weight(1f)
                        .testTag("settings-search-input")
                        .semantics { contentDescription = "Search settings" },
            )
            if (query.isNotEmpty()) {
                OrbinTextButton("Clear", { onQueryChange("") })
            }
        }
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
    val onRestoreAllDefaults: () -> Unit,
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
        "restoreAllDefaults" -> actions.onRestoreAllDefaults()
        CUSTOM_COLOR -> actions.onPickColor()
        SHARE_THEME -> actions.onShareTheme()
    }
}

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
                if (summary.mediaFiles > 0) {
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

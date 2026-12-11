package com.orbin.ui.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldDecorator
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.orbin.presentation.nav.ShortcutSink
import com.orbin.presentation.settings.SettingRow
import com.orbin.presentation.settings.SettingValue
import com.orbin.presentation.settings.SettingsCopy
import com.orbin.presentation.settings.SettingsIntent
import com.orbin.presentation.settings.SettingsPage
import com.orbin.presentation.settings.SettingsSection
import com.orbin.presentation.state.ScreenState
import com.orbin.ui.chrome.LocalSheetStyle
import com.orbin.ui.chrome.OrbinIcons
import com.orbin.ui.chrome.OrbinSheet
import com.orbin.ui.chrome.OrbinSheetRow
import com.orbin.ui.chrome.OrbinTopBar
import com.orbin.ui.chrome.SheetStyle
import com.orbin.ui.chrome.backAction
import com.orbin.ui.chrome.windowSheetStyle
import com.orbin.ui.keyboard.KeyboardShortcuts
import com.orbin.ui.keyboard.SearchFocus
import com.orbin.ui.keyboard.bindSearchFocus
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.settings_empty_body
import com.orbin.ui.resources.settings_error_body
import com.orbin.ui.resources.settings_error_title
import com.orbin.ui.state.EmptyState
import com.orbin.ui.state.ErrorState
import com.orbin.ui.state.SkeletonState
import com.orbin.ui.state.StateIcon
import com.orbin.ui.text.userText
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.LocalTextRoles
import com.orbin.ui.tokens.OrbinMetrics
import com.orbin.ui.tokens.UiScheme
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

const val SETTINGS_SCREEN = "settings-screen"
const val SETTINGS_CONTENT = "settings-content"
const val SETTINGS_EMPTY = "settings-empty"
const val SETTINGS_NOTICE = "settings-notice"

/** How long a two-tap confirm stays armed. The same window as the other settings clears. */
private const val CONFIRM_IDLE_MS = 4_000L

@Composable
fun SettingsScreen(
    state: ScreenState<SettingsPage>,
    onIntent: (SettingsIntent) -> Unit,
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    // The iOS model outlives the screen. Drop notices on the way out, including a Strict DNS block.
    DisposableEffect(Unit) {
        onDispose { onIntent(SettingsIntent.DismissNotice) }
    }
    val editor = (state as? ScreenState.Content)?.data?.postFilterEditor
    if (editor != null) {
        PostFilterEditorScreen(
            page = editor,
            onIntent = { onIntent(SettingsIntent.PostFilter(it)) },
            onBack = { onIntent(SettingsIntent.ClosePostFilters) },
            modifier = modifier,
        )
        return
    }
    val scheme = LocalScheme.current
    val intent = rememberUpdatedState(onIntent)
    val back = rememberUpdatedState(onBack)
    val search = remember { SearchFocus() }
    val sink =
        remember {
            ShortcutSink(
                onRefresh = { intent.value(SettingsIntent.Retry) },
                onFocusSearch = { search.focus() },
                onBack = { back.value?.invoke() },
            )
        }
    KeyboardShortcuts(onShortcut = sink::perform, modifier = modifier) {
        SettingsFrame(state, onIntent, onBack, search, scheme)
    }
}

@Composable
private fun SettingsFrame(
    state: ScreenState<SettingsPage>,
    onIntent: (SettingsIntent) -> Unit,
    onBack: (() -> Unit)?,
    search: SearchFocus,
    scheme: UiScheme,
) {
    Column(Modifier.fillMaxSize().background(scheme.ground).testTag(SETTINGS_SCREEN)) {
        Column(Modifier.fillMaxWidth().wrapContentHeight().testTag(SETTINGS_CONTENT)) {
            OrbinTopBar(
                title = settingsText(SettingsCopy.TITLE),
                back = onBack?.let { backAction(it) },
            )
            when (state) {
                ScreenState.Loading -> SkeletonState()
                is ScreenState.Empty ->
                    Column(
                        Modifier.fillMaxWidth().testTag(SETTINGS_EMPTY),
                        horizontalAlignment = Alignment.Start,
                    ) {
                        StateIcon(
                            OrbinIcons.Settings,
                            Modifier.padding(start = OrbinMetrics.SECTION.dp, top = OrbinMetrics.SECTION.dp),
                        )
                        EmptyState(
                            title = settingsText(state.reason.toCopy()),
                            body = stringResource(Res.string.settings_empty_body),
                        )
                    }
                is ScreenState.Failed ->
                    ErrorState(
                        title = stringResource(Res.string.settings_error_title),
                        body = stringResource(Res.string.settings_error_body),
                        onRetry = { onIntent(SettingsIntent.Retry) },
                        icon = OrbinIcons.NoConnection,
                    )
                is ScreenState.Content -> SettingsBody(state.data, onIntent, search)
            }
        }
    }
}

@Composable
private fun SettingsBody(
    page: SettingsPage,
    onIntent: (SettingsIntent) -> Unit,
    search: SearchFocus,
) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    val haptics = LocalHapticFeedback.current
    val armed = page.pendingConfirm
    LaunchedEffect(armed) {
        if (armed == null) return@LaunchedEffect
        delay(CONFIRM_IDLE_MS)
        haptics.performHapticFeedback(HapticFeedbackType.ToggleOff)
        onIntent(SettingsIntent.DismissNotice)
    }
    val query = settingsText(SettingsCopy.SEARCH)
    Column(Modifier.fillMaxSize()) {
        Row(
            modifier =
                Modifier
                    .padding(horizontal = OrbinMetrics.SCREEN.dp, vertical = OrbinMetrics.TIGHT.dp)
                    .settingsFieldChrome(scheme.raised),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val queryState = rememberSyncedField(page.query) { onIntent(SettingsIntent.Query(it)) }
            Image(
                imageVector = OrbinIcons.Search,
                contentDescription = null,
                modifier = Modifier.size(OrbinMetrics.ICON_SMALL.dp),
                colorFilter = ColorFilter.tint(scheme.muted),
            )
            BasicTextField(
                state = queryState,
                textStyle = roles.body.userText().copy(color = scheme.text),
                lineLimits = TextFieldLineLimits.SingleLine,
                cursorBrush = SolidColor(scheme.text),
                modifier =
                    Modifier
                        .padding(start = OrbinMetrics.TIGHT.dp)
                        .weight(1f)
                        .bindSearchFocus(search)
                        .semantics { contentDescription = query },
                decorator =
                    TextFieldDecorator { inner ->
                        SettingsFieldText(
                            placeholder =
                                if (queryState.text.isEmpty()) {
                                    {
                                        BasicText(
                                            query,
                                            modifier = Modifier.fillMaxWidth().clearAndSetSemantics {},
                                            style = roles.body.copy(color = scheme.muted),
                                        )
                                    }
                                } else {
                                    null
                                },
                        ) { inner() }
                    },
            )
        }
        page.notice?.let { notice ->
            BasicText(
                noticeText(notice),
                modifier =
                    Modifier
                        .padding(horizontal = OrbinMetrics.SCREEN.dp, vertical = OrbinMetrics.TIGHT.dp)
                        .testTag(SETTINGS_NOTICE)
                        .semantics { liveRegion = LiveRegionMode.Polite },
                style = roles.body.copy(color = scheme.text),
            )
        }
        val labels = page.rows.associate { it.id to settingsText(it.label) }
        val sitesTitle = settingsText(SettingsCopy.SITES)
        val showSites =
            page.query.isBlank() ||
                sitesTitle.contains(page.query.trim(), ignoreCase = true) ||
                page.sites.any { it.host.contains(page.query.trim(), ignoreCase = true) } ||
                page.removedHosts.any { it.contains(page.query.trim(), ignoreCase = true) }
        val visible = visibleRows(page, labels, showSites)
        LazyColumn(Modifier.fillMaxSize().testTag("settings-list")) {
            items(visible, key = { it.key }) { item ->
                when (item) {
                    is SettingsListItem.Header -> SettingsSectionTitle(settingsText(item.section.toCopy()))
                    is SettingsListItem.Row ->
                        SettingsRows(
                            row = item.row,
                            label = settingsText(item.row.label),
                            hint = item.row.hint?.let { hint -> hintText(item.row, hint) },
                            onIntent = onIntent,
                            themeName = page.themeName,
                            importText = page.importText,
                        )
                    is SettingsListItem.Sites -> SettingsSites(page, onIntent)
                }
            }
        }
        page.openChoiceId?.let { id ->
            val row = page.rows.firstOrNull { it.id == id }
            val choice = row?.value as? SettingValue.Choice
            if (row != null && choice != null) {
                ChoiceDialog(
                    settingsText(row.label),
                    choice.options,
                    choice.selected,
                    choice.appDefaultIndex,
                    onIntent,
                    row.id,
                )
            }
        }
    }
}

@Composable
private fun hintText(
    row: SettingRow,
    hint: SettingsCopy,
): String {
    val arg = row.hintArg
    return if (arg != null) settingsText(hint, arg) else settingsText(hint)
}

@Composable
private fun ChoiceDialog(
    title: String,
    options: List<String>,
    selected: Int,
    appDefaultIndex: Int,
    onIntent: (SettingsIntent) -> Unit,
    id: String,
) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    val dismiss = { onIntent(SettingsIntent.CloseChoice) }
    val rows: @Composable ColumnScope.() -> Unit = {
        BasicText(
            title,
            style = roles.header.copy(color = scheme.text),
            modifier = Modifier.padding(OrbinMetrics.TIGHT.dp),
        )
        options.forEachIndexed { index, option ->
            val label = if (index == appDefaultIndex) settingsText(SettingsCopy.PLAYBACK_SCOPE) else option
            OrbinSheetRow(
                label = label,
                selected = index == selected,
                onClick = { onIntent(SettingsIntent.Choose(id, index)) },
            )
        }
    }
    val direction = LocalLayoutDirection.current
    if (windowSheetStyle() == SheetStyle.FullSize) {
        // The platform dialog width is a centered card. Full size uses the window instead.
        Dialog(
            onDismissRequest = dismiss,
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            CompositionLocalProvider(
                LocalSheetStyle provides SheetStyle.FullSize,
                LocalLayoutDirection provides direction,
            ) {
                Box(Modifier.fillMaxSize()) {
                    OrbinSheet(onDismiss = dismiss, modifier = Modifier.fillMaxSize(), content = rows)
                }
            }
        }
    } else {
        Dialog(onDismissRequest = dismiss) {
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                OrbinSheet(onDismiss = dismiss, content = rows)
            }
        }
    }
}

private fun visibleRows(
    page: SettingsPage,
    labels: Map<String, String>,
    showSites: Boolean,
): List<SettingsListItem> {
    val query = page.query.trim()
    val grouped = page.rows.groupBy { it.section }
    val items = mutableListOf<SettingsListItem>()
    SettingsSection.entries.forEach { section ->
        if (section == SettingsSection.SITES && showSites) {
            items += SettingsListItem.Header(section)
            items += SettingsListItem.Sites
        }
        val rows =
            grouped[section].orEmpty().filter { row ->
                val label = labels[row.id].orEmpty()
                query.isEmpty() || label.contains(query, ignoreCase = true)
            }
        if (rows.isNotEmpty()) {
            if (section != SettingsSection.SITES) items += SettingsListItem.Header(section)
            rows.forEach { items += SettingsListItem.Row(it) }
        }
    }
    return items
}

private sealed interface SettingsListItem {
    val key: String

    data class Header(
        val section: SettingsSection,
    ) : SettingsListItem {
        override val key = "header-" + section.name
    }

    data class Row(
        val row: SettingRow,
    ) : SettingsListItem {
        override val key = row.id
    }

    data object Sites : SettingsListItem {
        override val key = "sites"
    }
}

private fun SettingsSection.toCopy(): SettingsCopy =
    when (this) {
        SettingsSection.APPEARANCE -> SettingsCopy.APPEARANCE
        SettingsSection.READING -> SettingsCopy.READING
        SettingsSection.PLAYBACK -> SettingsCopy.PLAYBACK
        SettingsSection.PRIVACY -> SettingsCopy.PRIVACY
        SettingsSection.HISTORY -> SettingsCopy.HISTORY
        SettingsSection.SITES -> SettingsCopy.SITES
        SettingsSection.DATA -> SettingsCopy.DATA
        SettingsSection.BACKUP -> SettingsCopy.BACKUP
        SettingsSection.UPDATES -> SettingsCopy.UPDATES
        SettingsSection.ABOUT -> SettingsCopy.ABOUT
    }

private fun com.orbin.presentation.copy.MessageKey.toCopy(): SettingsCopy =
    when (this) {
        com.orbin.presentation.copy.MessageKey.ERROR_OFFLINE_DETAIL,
        com.orbin.presentation.copy.MessageKey.ERROR_OFFLINE_TITLE,
        -> SettingsCopy.SITE_UNREACHABLE
        com.orbin.presentation.copy.MessageKey.EMPTY_NO_SITES -> SettingsCopy.YOUR_SITES
        else -> SettingsCopy.UPDATE_FAILED
    }

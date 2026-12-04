package com.orbin.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.orbin.core.designsystem.theme.OrbinDesignTokens
import com.orbin.core.model.BoardOverrideSettings
import com.orbin.core.model.CardAutoplayMode
import com.orbin.core.model.CatalogSort
import com.orbin.core.model.NsfwMode
import com.orbin.core.model.SyncViewMode
import com.orbin.uinext.components.Hairline
import com.orbin.uinext.components.InlineAction
import com.orbin.uinext.components.NextTextField
import com.orbin.uinext.components.OrbinDialog
import com.orbin.uinext.components.OrbinDialogTitle
import com.orbin.uinext.components.OrbinTextButton
import com.orbin.uinext.components.ReaderIcons
import com.orbin.uinext.components.reader
import com.orbin.uinext.screens.OFF_LABEL
import com.orbin.uinext.screens.SettingFilterRule
import com.orbin.uinext.screens.SettingItem
import com.orbin.uinext.screens.SettingKind
import com.orbin.uinext.tokens.OrbinType

private val CARD_SHAPE = RoundedCornerShape(OrbinDesignTokens.CARD_CORNER.dp)
private val CONTROL_SHAPE = RoundedCornerShape(OrbinDesignTokens.CONTROL_CORNER.dp)
private val PILL_SHAPE = RoundedCornerShape(OrbinDesignTokens.PILL_CORNER.dp)

@Composable
internal fun PowerSettingsSectionCard(
    section: SettingsSectionSpec,
    advancedExpanded: Boolean,
    showDisclosuresAndReset: Boolean,
    expandedTextId: String?,
    choicePopupId: String?,
    onToggleAdvanced: () -> Unit,
    onResetSection: () -> Unit,
    onActivate: (SettingItem) -> Unit,
    onSelectOption: (SettingItem, Int) -> Unit,
    onDismissChoice: () -> Unit,
    onCommitText: (SettingItem, String) -> Unit,
    onCommitFilters: (SettingItem, List<SettingFilterRule>) -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = OrbinDesignTokens.GUTTER.dp)
            .padding(bottom = OrbinDesignTokens.SPACE_L.dp),
    ) {
        Text(
            text = section.title.uppercase(),
            style = OrbinType.meta.copy(fontWeight = FontWeight.Bold, letterSpacing = 1.sp),
            color = reader.inkMuted,
            modifier =
                Modifier
                    .padding(start = OrbinDesignTokens.SPACE_XS.dp, bottom = OrbinDesignTokens.SPACE_S.dp)
                    .semantics { heading() },
        )
        FlatSettingsCard(Modifier.fillMaxWidth().testTag("settings-section:${section.id}")) {
            section.rows.forEachIndexed { index, item ->
                val hasMoreBelow =
                    index < section.rows.lastIndex ||
                        (section.advancedRows.isNotEmpty() && (showDisclosuresAndReset || advancedExpanded)) ||
                        showDisclosuresAndReset
                PowerSettingRow(
                    item = item,
                    expanded = item.id == expandedTextId && item.kind == SettingKind.TEXT,
                    divider = hasMoreBelow,
                    choiceVisible = item.id == choicePopupId,
                    onActivate = onActivate,
                    onSelectOption = { idx -> onSelectOption(item, idx) },
                    onDismissChoice = onDismissChoice,
                    onCommitText = onCommitText,
                    onCommitFilters = onCommitFilters,
                )
            }
            if (section.advancedRows.isNotEmpty() && showDisclosuresAndReset) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = OrbinDesignTokens.TOUCH_TARGET_DP.dp)
                        .testTag("settings-advanced-toggle-${section.id}")
                        .clickable(role = Role.Button, onClick = onToggleAdvanced)
                        .padding(horizontal = OrbinDesignTokens.SPACE_M.dp, vertical = OrbinDesignTokens.SPACE_S.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Advanced", style = OrbinType.body, color = reader.ink)
                        Text(
                            if (advancedExpanded) {
                                "Hide ${section.advancedRows.size} advanced options"
                            } else {
                                "Show ${section.advancedRows.size} advanced options"
                            },
                            style = OrbinType.meta,
                            color = reader.inkMuted,
                        )
                    }
                    Icon(
                        imageVector = if (advancedExpanded) ReaderIcons.ChevronDown else ReaderIcons.ChevronRight,
                        contentDescription = null,
                        tint = reader.inkMuted,
                        modifier = Modifier.size(18.dp),
                    )
                }
                if (advancedExpanded || !showDisclosuresAndReset) {
                    Hairline()
                }
            }
            if (section.advancedRows.isNotEmpty() && (advancedExpanded || !showDisclosuresAndReset)) {
                section.advancedRows.forEachIndexed { index, item ->
                    val hasMoreBelow = index < section.advancedRows.lastIndex || showDisclosuresAndReset
                    PowerSettingRow(
                        item = item,
                        expanded = item.id == expandedTextId && item.kind == SettingKind.TEXT,
                        divider = hasMoreBelow,
                        choiceVisible = item.id == choicePopupId,
                        onActivate = onActivate,
                        onSelectOption = { idx -> onSelectOption(item, idx) },
                        onDismissChoice = onDismissChoice,
                        onCommitText = onCommitText,
                        onCommitFilters = onCommitFilters,
                    )
                }
            }
            if (showDisclosuresAndReset) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = OrbinDesignTokens.TOUCH_TARGET_DP.dp)
                        .testTag("settings-reset-section-${section.id}")
                        .clickable(role = Role.Button, onClick = onResetSection)
                        .padding(horizontal = OrbinDesignTokens.SPACE_M.dp, vertical = OrbinDesignTokens.SPACE_S.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Reset this section",
                        style = OrbinType.meta.copy(fontWeight = FontWeight.SemiBold),
                        color = reader.accent,
                    )
                }
            }
        }
    }
}

@Composable
internal fun FlatSettingsCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier =
            modifier
                .clip(CARD_SHAPE)
                .background(reader.surfaceVariant)
                .border(OrbinDesignTokens.HAIRLINE.dp, reader.hairline, CARD_SHAPE),
        content = content,
    )
}

@Composable
internal fun PowerSettingRow(
    item: SettingItem,
    expanded: Boolean,
    divider: Boolean,
    choiceVisible: Boolean,
    onActivate: (SettingItem) -> Unit,
    onSelectOption: (Int) -> Unit,
    onDismissChoice: () -> Unit,
    onCommitText: (SettingItem, String) -> Unit,
    onCommitFilters: (SettingItem, List<SettingFilterRule>) -> Unit,
) {
    val segments = item.hasSegments()
    val rowModifier =
        if (item.kind == SettingKind.INFO || segments) {
            Modifier
        } else {
            Modifier
                .clickable(
                    role = if (item.kind == SettingKind.TOGGLE) Role.Switch else Role.Button,
                    onClick = { onActivate(item) },
                ).semantics {
                    if (item.kind == SettingKind.TOGGLE) toggleableState = ToggleableState(item.isOn())
                }
        }
    ChoicePopupAnchor(item, choiceVisible, onSelectOption, onDismissChoice) {
        Column {
            Row(
                Modifier
                    .testTag("reader-setting-row-${item.id}")
                    .fillMaxWidth()
                    .heightIn(min = OrbinDesignTokens.TOUCH_TARGET_DP.dp)
                    .then(rowModifier)
                    .padding(horizontal = OrbinDesignTokens.SPACE_M.dp, vertical = OrbinDesignTokens.SPACE_M.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(OrbinDesignTokens.SPACE_M.dp),
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = item.label,
                        style = OrbinType.body,
                        color = if (item.destructive) reader.error else reader.ink,
                    )
                    if (!item.hint.isNullOrBlank()) {
                        Text(
                            text = item.hint.orEmpty(),
                            style = OrbinType.meta,
                            color = reader.inkMuted,
                        )
                    }
                }
                when {
                    item.kind == SettingKind.TOGGLE ->
                        Box(Modifier.clearAndSetSemantics {}) { FlatSettingsSwitch(item.isOn()) }
                    segments ->
                        FlatSettingsSegments(item, onSelectOption)
                    else ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (item.value.isNotBlank()) {
                                Text(
                                    text = item.value,
                                    style = OrbinType.meta.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (item.destructive) reader.error else reader.accent,
                                )
                            }
                            if (item.kind == SettingKind.CHOICE || item.kind == SettingKind.TEXT) {
                                Icon(
                                    imageVector =
                                        if (item.kind == SettingKind.CHOICE &&
                                            item.options.size <= MAX_INLINE_POPUP_OPTIONS &&
                                            item.id != "playbackScope"
                                        ) {
                                            ReaderIcons.ChevronDown
                                        } else {
                                            ReaderIcons.ChevronRight
                                        },
                                    contentDescription = null,
                                    tint = reader.inkMuted,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                }
            }
            if (expanded) {
                if (item.filterRules != null) {
                    FlatFilterEditor(item, onCommitFilters)
                } else {
                    FlatTextEditor(item, onCommitText)
                }
            }
            if (divider) Hairline()
        }
    }
}

@Composable
private fun FlatSettingsSegments(
    item: SettingItem,
    onSelect: (Int) -> Unit,
) {
    Row(
        modifier =
            Modifier
                .width(128.dp)
                .background(reader.background, CONTROL_SHAPE)
                .border(OrbinDesignTokens.HAIRLINE.dp, reader.hairline, CONTROL_SHAPE)
                .padding(2.dp)
                .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        item.options.forEachIndexed { index, label ->
            val selected = index == item.selected
            Box(
                modifier =
                    Modifier
                        .weight(1f)
                        .heightIn(min = 36.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (selected) reader.accent else Color.Transparent)
                        .selectable(selected = selected, role = Role.RadioButton, onClick = { onSelect(index) })
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    style = OrbinType.meta.copy(fontWeight = FontWeight.Bold, textAlign = TextAlign.Center),
                    color = if (selected) reader.onAccent else reader.ink,
                )
            }
        }
    }
}

@Composable
private fun ChoicePopupAnchor(
    item: SettingItem,
    expanded: Boolean,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit,
) {
    if (item.kind != SettingKind.CHOICE || item.id == "playbackScope" || item.options.size > MAX_INLINE_POPUP_OPTIONS) {
        content()
        return
    }
    val density = LocalDensity.current
    val offset = with(density) { 8.dp.roundToPx() }
    val position = remember(offset) { FlatPopupPosition(offset) }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val menuWidth = maxWidth.coerceAtMost(260.dp)
        content()
        if (expanded) {
            Popup(
                popupPositionProvider = position,
                onDismissRequest = onDismiss,
                properties = PopupProperties(focusable = true),
            ) {
                CompositionLocalProvider(LocalDensity provides density) {
                    Column(
                        Modifier
                            .testTag("reader-settings-choice-popup")
                            .width(menuWidth)
                            .heightIn(max = 360.dp)
                            .clip(CARD_SHAPE)
                            .background(reader.surfaceVariant)
                            .border(OrbinDesignTokens.HAIRLINE.dp, reader.hairline, CARD_SHAPE)
                            .verticalScroll(rememberScrollState())
                            .padding(6.dp)
                            .selectableGroup(),
                    ) {
                        item.options.forEachIndexed { index, label ->
                            val isSelected = index == item.selected
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = OrbinDesignTokens.TOUCH_TARGET_DP.dp)
                                    .clip(CONTROL_SHAPE)
                                    .background(if (isSelected) reader.background else Color.Transparent)
                                    .selectable(
                                        selected = isSelected,
                                        role = Role.RadioButton,
                                        onClick = { onSelect(index) },
                                    ).padding(horizontal = 10.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(label, style = OrbinType.body, color = reader.ink, modifier = Modifier.weight(1f))
                                if (isSelected) {
                                    Text(
                                        "●",
                                        style = OrbinType.meta,
                                        color = reader.accent,
                                        modifier = Modifier.clearAndSetSemantics {},
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun FullPageChoiceList(
    item: SettingItem,
    modifier: Modifier = Modifier,
    onSelect: (Int) -> Unit,
) {
    var optionQuery by remember(item.id) { mutableStateOf("") }
    val options =
        remember(item.options, optionQuery) {
            item.options.withIndex().filter { it.value.contains(optionQuery.trim(), ignoreCase = true) }
        }
    LazyColumn(
        modifier = modifier.imePadding().testTag("settings-list").selectableGroup(),
        contentPadding = PaddingValues(vertical = OrbinDesignTokens.SPACE_M.dp),
    ) {
        if (item.id == "playbackScope" || item.options.size > MAX_INLINE_POPUP_OPTIONS) {
            item(key = "search-options") {
                NextTextField(
                    value = optionQuery,
                    onValueChange = { optionQuery = it },
                    placeholder = "Search options",
                    modifier =
                        Modifier.fillMaxWidth().padding(
                            horizontal = OrbinDesignTokens.GUTTER.dp,
                            vertical = 8.dp,
                        ),
                )
            }
        }
        if (!item.hint.isNullOrBlank()) {
            item(key = "hint") {
                Text(
                    text = item.hint.orEmpty(),
                    style = OrbinType.meta,
                    color = reader.inkMuted,
                    modifier = Modifier.padding(horizontal = OrbinDesignTokens.GUTTER.dp, vertical = 8.dp),
                )
            }
        }
        items(options, key = { it.index }) { (index, option) ->
            val selected = index == item.selected
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = OrbinDesignTokens.GUTTER.dp, vertical = 4.dp)
                    .clip(CARD_SHAPE)
                    .background(reader.surfaceVariant)
                    .border(OrbinDesignTokens.HAIRLINE.dp, reader.hairline, CARD_SHAPE)
                    .heightIn(min = OrbinDesignTokens.TOUCH_TARGET_DP.dp)
                    .selectable(
                        selected = selected,
                        role = Role.RadioButton,
                        onClick = { onSelect(index) },
                    ).padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(option, style = OrbinType.body, color = reader.ink, modifier = Modifier.weight(1f))
                if (selected) {
                    Text(
                        "●",
                        style = OrbinType.meta,
                        color = reader.accent,
                        modifier = Modifier.clearAndSetSemantics {},
                    )
                }
            }
        }
    }
}

@Composable
private fun FlatTextEditor(
    item: SettingItem,
    onCommitText: (SettingItem, String) -> Unit,
) {
    val draftState = rememberTextFieldState(item.text)
    LaunchedEffect(item.id, item.text) {
        if (draftState.text.toString() != item.text) {
            draftState.setTextAndPlaceCursorAtEnd(item.text)
        }
    }
    val focus = remember { FocusRequester() }
    val commit = { onCommitText(item, draftState.text.toString()) }
    LaunchedEffect(item.id) { focus.requestFocus() }
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(CONTROL_SHAPE)
                    .background(reader.background)
                    .border(OrbinDesignTokens.HAIRLINE.dp, reader.hairline, CONTROL_SHAPE)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
            ) {
                if (draftState.text.isEmpty()) Text(item.value, style = OrbinType.meta, color = reader.inkMuted)
                BasicTextField(
                    state = draftState,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    textStyle = OrbinType.body.copy(color = reader.ink),
                    cursorBrush = SolidColor(reader.accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    onKeyboardAction = { commit() },
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                )
            }
        }
        InlineAction(label = "Done", accent = true, onClick = commit)
    }
}

@Composable
private fun FlatFilterEditor(
    item: SettingItem,
    onCommit: (SettingItem, List<SettingFilterRule>) -> Unit,
) {
    val posts = item.id == "postFilterRules"
    var rules by remember(item.filterRules) { mutableStateOf(item.filterRules.orEmpty()) }
    val draftState = rememberTextFieldState()
    var kind by remember(item.id) { mutableIntStateOf(0) }
    var action by remember(item.id) { mutableIntStateOf(0) }
    var regex by remember(item.id) { mutableStateOf(false) }
    var error by remember(item.id) { mutableStateOf(false) }
    val kinds = listOf("TEXT", "NAME", "TRIPCODE", "COUNTRY")
    val actions = listOf("HIDE", "HIGHLIGHT")
    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        rules.forEachIndexed { index, rule ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    text =
                        if (posts) {
                            "${rule.kind.lowercase()}: ${rule.pattern}"
                        } else {
                            rule.pattern
                        },
                    style = OrbinType.meta,
                    color = reader.ink,
                    modifier = Modifier.weight(1f),
                )
                OrbinTextButton("Remove", {
                    rules = rules.filterIndexed { current, _ -> current != index }
                    onCommit(item, rules)
                })
            }
        }
        if (posts) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Text", "Name", "Tripcode", "Country").forEachIndexed { idx, label ->
                    FlatChip(label, kind == idx) { kind = idx }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Hide", "Highlight").forEachIndexed { idx, label ->
                    FlatChip(label, action == idx) { action = idx }
                }
            }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .clip(CONTROL_SHAPE)
                .background(reader.background)
                .border(OrbinDesignTokens.HAIRLINE.dp, reader.hairline, CONTROL_SHAPE)
                .padding(10.dp),
        ) {
            if (draftState.text.isEmpty()) Text("Filter pattern", style = OrbinType.meta, color = reader.inkMuted)
            BasicTextField(
                state = draftState,
                lineLimits = TextFieldLineLimits.Default,
                textStyle = OrbinType.body.copy(color = reader.ink),
                cursorBrush = SolidColor(reader.accent),
                inputTransformation = { error = false },
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Filter pattern" },
            )
        }
        if (posts) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = OrbinDesignTokens.TOUCH_TARGET_DP.dp)
                    .toggleable(value = regex, role = Role.Switch, onValueChange = {
                        regex = it
                        error = false
                    }),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("Regular expression", style = OrbinType.meta, color = reader.ink)
                FlatSettingsSwitch(regex)
            }
        }
        if (error) Text("Enter a valid regular expression.", style = OrbinType.meta, color = reader.error)
        InlineAction("Add filter", accent = true, onClick = {
            val pattern = draftState.text.toString().trim()
            if (pattern.isNotEmpty()) {
                if (posts && regex && runCatching { Regex(pattern) }.isFailure) {
                    error = true
                } else {
                    rules =
                        (
                            rules +
                                SettingFilterRule(
                                    if (posts) kinds[kind] else "TEXT",
                                    pattern,
                                    posts && regex,
                                    if (posts) actions[action] else "HIDE",
                                )
                        ).distinct()
                    onCommit(item, rules)
                    draftState.clearText()
                    error = false
                }
            }
        })
    }
}

@Composable
internal fun PerBoardOverridesCard(
    boardChoices: List<PlaybackScopeChoice>,
    selectedBoardKey: BoardKey?,
    overrideSettings: BoardOverrideSettings?,
    onOpenBoardPicker: () -> Unit,
    onUpdateOverride: (BoardOverrideSettings) -> Unit,
    onUseGlobal: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = OrbinDesignTokens.GUTTER.dp)
            .padding(bottom = OrbinDesignTokens.SPACE_L.dp),
    ) {
        Text(
            text = "PER-BOARD OVERRIDES",
            style = OrbinType.meta.copy(fontWeight = FontWeight.Bold, letterSpacing = 1.sp),
            color = reader.inkMuted,
            modifier =
                Modifier
                    .padding(start = OrbinDesignTokens.SPACE_XS.dp, bottom = OrbinDesignTokens.SPACE_S.dp)
                    .semantics { heading() },
        )
        FlatSettingsCard(Modifier.fillMaxWidth().testTag("settings-board-overrides")) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = OrbinDesignTokens.SPACE_M.dp, vertical = OrbinDesignTokens.SPACE_S.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                val selectedLabel =
                    selectedBoardKey?.let { key ->
                        boardChoices
                            .firstOrNull {
                                it.scope.providerId == key.providerId.value && it.scope.boardId == key.boardId.value
                            }?.label ?: "/${key.boardId.value}/"
                    } ?: "Select board"
                FlatChip(
                    label = "Board: $selectedLabel",
                    selected = overrideSettings != null,
                    modifier = Modifier.testTag("settings-board-chip"),
                    onClick = onOpenBoardPicker,
                )
                if (selectedBoardKey != null && overrideSettings != null) {
                    OrbinTextButton(
                        label = "Use global",
                        onClick = onUseGlobal,
                        modifier = Modifier.testTag("settings-board-use-global"),
                    )
                }
            }
            if (selectedBoardKey != null) {
                val current = overrideSettings ?: BoardOverrideSettings()
                Hairline()
                BoardOverrideChoiceRow(
                    label = "Layout / density",
                    description = "Override card layout for this board",
                    value = current.cardLayout?.label ?: "Global",
                    options = listOf("Global") + SyncViewMode.entries.map { it.label },
                    onSelect = { idx ->
                        val next = if (idx == 0) null else SyncViewMode.entries[idx - 1]
                        onUpdateOverride(current.copy(cardLayout = next))
                    },
                )
                Hairline()
                BoardOverrideChoiceRow(
                    label = "Default sort",
                    description = "Override catalog sort order for this board",
                    value = current.defaultSort?.label ?: "Global",
                    options = listOf("Global") + CatalogSort.entries.map { it.label },
                    onSelect = { idx ->
                        val next = if (idx == 0) null else CatalogSort.entries[idx - 1]
                        onUpdateOverride(current.copy(defaultSort = next))
                    },
                )
                Hairline()
                BoardOverrideChoiceRow(
                    label = "NSFW",
                    description = "Override NSFW media handling for this board",
                    value = current.nsfwMode?.label ?: "Global",
                    options = listOf("Global") + NsfwMode.entries.map { it.label },
                    onSelect = { idx ->
                        val next = if (idx == 0) null else NsfwMode.entries[idx - 1]
                        onUpdateOverride(current.copy(nsfwMode = next))
                    },
                )
                Hairline()
                BoardOverrideChoiceRow(
                    label = "Card autoplay",
                    description = "Override card video autoplay for this board",
                    value = current.cardAutoplay?.label ?: "Global",
                    options = listOf("Global") + CardAutoplayMode.entries.map { it.label },
                    onSelect = { idx ->
                        val next = if (idx == 0) null else CardAutoplayMode.entries[idx - 1]
                        onUpdateOverride(current.copy(cardAutoplay = next))
                    },
                )
                Hairline()
                BoardOverrideChoiceRow(
                    label = "Auto-collapse depth",
                    description = "Override reply auto-collapse depth for this board",
                    value = current.autoCollapseDepth?.let { if (it == 0) OFF_LABEL else "Depth $it" } ?: "Global",
                    options = listOf("Global", OFF_LABEL, "Depth 2", "Depth 3", "Depth 4", "Depth 5", "Depth 6"),
                    onSelect = { idx ->
                        val depths = listOf(null, 0, 2, 3, 4, 5, 6)
                        onUpdateOverride(current.copy(autoCollapseDepth = depths[idx]))
                    },
                )
            }
        }
    }
}

@Composable
private fun BoardOverrideChoiceRow(
    label: String,
    description: String,
    value: String,
    options: List<String>,
    onSelect: (Int) -> Unit,
) {
    var picking by remember { mutableStateOf(false) }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = OrbinDesignTokens.TOUCH_TARGET_DP.dp)
            .clickable(role = Role.Button) { picking = true }
            .padding(horizontal = OrbinDesignTokens.SPACE_M.dp, vertical = OrbinDesignTokens.SPACE_S.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, style = OrbinType.body, color = reader.ink)
            Text(description, style = OrbinType.meta, color = reader.inkMuted)
        }
        Text(value, style = OrbinType.meta.copy(fontWeight = FontWeight.SemiBold), color = reader.accent)
    }
    if (picking) {
        OrbinDialog(onDismissRequest = { picking = false }) {
            OrbinDialogTitle(label)
            options.forEachIndexed { idx, option ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = OrbinDesignTokens.TOUCH_TARGET_DP.dp)
                        .clip(CONTROL_SHAPE)
                        .clickable(role = Role.RadioButton) {
                            onSelect(idx)
                            picking = false
                        }.padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(option, style = OrbinType.body, color = reader.ink)
                }
            }
        }
    }
}

@Composable
internal fun FlatChip(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier
            .heightIn(min = 36.dp)
            .clip(PILL_SHAPE)
            .background(if (selected) reader.accent else reader.background)
            .border(OrbinDesignTokens.HAIRLINE.dp, reader.hairline, PILL_SHAPE)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = OrbinType.meta.copy(fontWeight = FontWeight.SemiBold),
            color = if (selected) reader.onAccent else reader.ink,
        )
    }
}

@Composable
internal fun BoardPickerDialog(
    choices: List<PlaybackScopeChoice>,
    onPick: (PlaybackScopeChoice) -> Unit,
    onDismiss: () -> Unit,
) {
    OrbinDialog(onDismissRequest = onDismiss) {
        OrbinDialogTitle("Select board")
        Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
            if (choices.isEmpty()) {
                Text("No boards available offline.", style = OrbinType.meta, color = reader.inkMuted)
            } else {
                choices.forEach { choice ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = OrbinDesignTokens.TOUCH_TARGET_DP.dp)
                            .clip(CONTROL_SHAPE)
                            .clickable(role = Role.Button) { onPick(choice) }
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(choice.label, style = OrbinType.body, color = reader.ink)
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            OrbinTextButton("Cancel", onDismiss)
        }
    }
}

private class FlatPopupPosition(
    private val offset: Int,
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val margin = (offset * POPUP_EDGE_GAP_RATIO).toInt()
        val x =
            if (layoutDirection == LayoutDirection.Rtl) {
                anchorBounds.right - popupContentSize.width
            } else {
                anchorBounds.left
            }
        val below = anchorBounds.bottom + offset
        val above = anchorBounds.top - popupContentSize.height - offset
        val roomBelow = windowSize.height - below - margin
        val roomAbove = anchorBounds.top - margin - offset
        val y = if (popupContentSize.height > roomBelow && roomAbove > roomBelow) above else below
        val maxX = (windowSize.width - popupContentSize.width - margin).coerceAtLeast(0)
        val maxY = (windowSize.height - popupContentSize.height - margin).coerceAtLeast(0)
        return IntOffset(x.coerceIn(margin.coerceAtMost(maxX), maxX), y.coerceIn(margin.coerceAtMost(maxY), maxY))
    }
}

private fun SettingItem.hasSegments(): Boolean =
    kind == SettingKind.CHOICE && options.size == 2 && id != "playbackScope"

private fun SettingItem.isOn(): Boolean = checked ?: (kind == SettingKind.TOGGLE && value != OFF_LABEL)

@Composable
private fun FlatSettingsSwitch(checked: Boolean) {
    val trackColor = if (checked) reader.accent else reader.background
    val thumbColor = if (checked) reader.onAccent else reader.inkMuted
    Box(
        modifier =
            Modifier
                .size(width = 44.dp, height = 26.dp)
                .clip(PILL_SHAPE)
                .background(trackColor)
                .border(OrbinDesignTokens.HAIRLINE.dp, reader.hairline, PILL_SHAPE)
                .padding(3.dp),
        contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Box(
            Modifier
                .size(20.dp)
                .clip(PILL_SHAPE)
                .background(thumbColor),
        )
    }
}

private const val MAX_INLINE_POPUP_OPTIONS = 8
private const val POPUP_EDGE_GAP_RATIO = 1.5f

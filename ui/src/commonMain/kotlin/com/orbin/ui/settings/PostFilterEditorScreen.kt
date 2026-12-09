package com.orbin.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldDecorator
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import com.orbin.core.model.PostFilterAction
import com.orbin.core.model.PostFilterKind
import com.orbin.core.model.PostFilterPatternRejection
import com.orbin.presentation.nav.ShortcutSink
import com.orbin.presentation.settings.PostFilterEditorIntent
import com.orbin.presentation.settings.PostFilterEditorPage
import com.orbin.presentation.settings.PostFilterEditorRule
import com.orbin.presentation.settings.PostFilterPatternState
import com.orbin.ui.chrome.OrbinTopBar
import com.orbin.ui.chrome.backAction
import com.orbin.ui.keyboard.KeyboardShortcuts
import com.orbin.ui.keyboard.trackTextEntry
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.settings_filter_action
import com.orbin.ui.resources.settings_filter_add
import com.orbin.ui.resources.settings_filter_hide
import com.orbin.ui.resources.settings_filter_highlight
import com.orbin.ui.resources.settings_filter_invalid
import com.orbin.ui.resources.settings_filter_kind_country
import com.orbin.ui.resources.settings_filter_kind_name
import com.orbin.ui.resources.settings_filter_kind_text
import com.orbin.ui.resources.settings_filter_kind_trip
import com.orbin.ui.resources.settings_filter_match
import com.orbin.ui.resources.settings_filter_pattern
import com.orbin.ui.resources.settings_filter_regex
import com.orbin.ui.resources.settings_filter_remove
import com.orbin.ui.resources.settings_filter_rules
import com.orbin.ui.resources.settings_filter_runaway
import com.orbin.ui.resources.settings_filter_too_long
import com.orbin.ui.text.userText
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.LocalTextRoles
import com.orbin.ui.theme.touchTarget
import com.orbin.ui.tokens.OrbinMetrics
import org.jetbrains.compose.resources.stringResource

const val POST_FILTER_SCREEN = "post-filter-screen"
const val POST_FILTER_FIELD = "post-filter-field"
const val POST_FILTER_MESSAGE = "post-filter-message"
const val POST_FILTER_ADD = "post-filter-add"

fun postFilterRuleTag(index: Int): String = "post-filter-rule-$index"

fun postFilterRuleTextTag(index: Int): String = "post-filter-rule-text-$index"

fun postFilterRuleMessageTag(index: Int): String = "post-filter-rule-message-$index"

fun postFilterRemoveTag(index: Int): String = "post-filter-remove-$index"

/**
 * Post-filter editor. A rejected pattern, new or already stored, is explained inline under that
 * pattern. The sentence is the plain-words message from presentation state.
 */
@Composable
fun PostFilterEditorScreen(
    page: PostFilterEditorPage,
    onIntent: (PostFilterEditorIntent) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = LocalScheme.current
    val back = rememberUpdatedState(onBack)
    val sink = remember { ShortcutSink(onBack = { back.value() }) }
    KeyboardShortcuts(onShortcut = sink::perform, modifier = modifier) {
        Column(Modifier.fillMaxSize().background(scheme.ground).testTag(POST_FILTER_SCREEN)) {
            OrbinTopBar(title = stringResource(Res.string.settings_filter_rules), back = backAction(onBack))
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                page.rules.forEachIndexed { index, rule -> StoredRule(index, rule, onIntent) }
                DraftBlock(page, onIntent)
            }
        }
    }
}

@Composable
private fun StoredRule(
    index: Int,
    rule: PostFilterEditorRule,
    onIntent: (PostFilterEditorIntent) -> Unit,
) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    val remove = stringResource(Res.string.settings_filter_remove)
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = OrbinMetrics.SCREEN.dp, vertical = OrbinMetrics.TIGHT.dp)
            .testTag(postFilterRuleTag(index)),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                BasicText(
                    text = rule.rule.pattern,
                    modifier = Modifier.testTag(postFilterRuleTextTag(index)),
                    style =
                        roles.body.copy(
                            color = scheme.text,
                            textAlign = TextAlign.Start,
                            textDirection = TextDirection.Ltr,
                        ),
                )
                val state = rule.state
                if (state is PostFilterPatternState.Rejected) {
                    RejectionLine(rejectionText(state.reason), postFilterRuleMessageTag(index))
                }
                BasicText(
                    kindLabel(rule.rule.kind) + " · " + actionLabel(rule.rule.action),
                    modifier = Modifier.padding(top = OrbinMetrics.EDGE.dp),
                    style = roles.meta.copy(color = scheme.muted),
                )
            }
            BasicText(
                remove,
                modifier =
                    Modifier
                        .touchTarget()
                        .testTag(postFilterRemoveTag(index))
                        .semantics { contentDescription = "$remove ${rule.rule.pattern}" }
                        .clickable(role = Role.Button) { onIntent(PostFilterEditorIntent.Remove(index)) },
                style = roles.label.copy(color = scheme.accentText),
            )
        }
    }
}

@Composable
private fun DraftBlock(
    page: PostFilterEditorPage,
    onIntent: (PostFilterEditorIntent) -> Unit,
) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    val label = stringResource(Res.string.settings_filter_pattern)
    val state = rememberSyncedField(page.draft) { onIntent(PostFilterEditorIntent.Draft(it)) }
    Column(Modifier.fillMaxWidth().padding(horizontal = OrbinMetrics.SCREEN.dp, vertical = OrbinMetrics.TIGHT.dp)) {
        FilterChoices(
            stringResource(Res.string.settings_filter_match),
            PostFilterKind.entries.map { kindLabel(it) },
            kindIndex(page.kind),
        ) { index ->
            onIntent(PostFilterEditorIntent.Kind(PostFilterKind.entries[index]))
        }
        FilterChoices(
            stringResource(Res.string.settings_filter_action),
            PostFilterAction.entries.map { actionLabel(it) },
            actionIndex(page.action),
        ) { index ->
            onIntent(PostFilterEditorIntent.Action(PostFilterAction.entries[index]))
        }
        BasicText(label, style = roles.label.copy(color = scheme.text))
        BasicTextField(
            state = state,
            textStyle = roles.body.userText().copy(color = scheme.text, textDirection = TextDirection.Ltr),
            cursorBrush = SolidColor(scheme.text),
            modifier =
                Modifier
                    .padding(top = OrbinMetrics.EDGE.dp)
                    .testTag(POST_FILTER_FIELD)
                    .settingsFieldChrome(scheme.raised)
                    .trackTextEntry()
                    .semantics { contentDescription = label },
            decorator =
                TextFieldDecorator { inner ->
                    SettingsFieldText(
                        placeholder =
                            if (state.text.isEmpty()) {
                                {
                                    BasicText(
                                        label,
                                        modifier = Modifier.fillMaxWidth(),
                                        style = roles.body.copy(color = scheme.muted),
                                    )
                                }
                            } else {
                                null
                            },
                    ) { inner() }
                },
        )
        val draft = page.draftState
        if (draft is PostFilterPatternState.Rejected) {
            RejectionLine(rejectionText(draft.reason), POST_FILTER_MESSAGE)
        }
        RegexRow(page.regex) { onIntent(PostFilterEditorIntent.Regex(it)) }
        BasicText(
            stringResource(Res.string.settings_filter_add),
            modifier =
                Modifier
                    .touchTarget()
                    .testTag(POST_FILTER_ADD)
                    .clickable(role = Role.Button) { onIntent(PostFilterEditorIntent.Save) },
            style = roles.label.copy(color = scheme.accentText),
        )
    }
}

@Composable
private fun RejectionLine(
    message: String,
    tag: String,
) {
    BasicText(
        message,
        modifier = Modifier.fillMaxWidth().padding(top = OrbinMetrics.EDGE.dp).testTag(tag),
        style = LocalTextRoles.current.meta.copy(color = LocalScheme.current.accentText),
    )
}

@Composable
private fun RegexRow(
    enabled: Boolean,
    onChange: (Boolean) -> Unit,
) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = OrbinMetrics.ROW_SETTINGS_MIN.dp)
            .toggleable(value = enabled, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        BasicText(stringResource(Res.string.settings_filter_regex), style = roles.label.copy(color = scheme.text))
        SettingsSwitch(enabled)
    }
}

@Composable
private fun rejectionText(reason: PostFilterPatternRejection): String =
    when (reason) {
        PostFilterPatternRejection.TOO_LONG -> stringResource(Res.string.settings_filter_too_long)
        PostFilterPatternRejection.RUNAWAY -> stringResource(Res.string.settings_filter_runaway)
        PostFilterPatternRejection.INVALID_REGEX -> stringResource(Res.string.settings_filter_invalid)
    }

@Composable
private fun FilterChoices(
    label: String,
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    Column(Modifier.fillMaxWidth().padding(bottom = OrbinMetrics.TIGHT.dp)) {
        BasicText(label, style = roles.meta.copy(color = scheme.muted))
        FlowRow(
            Modifier.fillMaxWidth().selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(OrbinMetrics.TIGHT.dp),
            verticalArrangement = Arrangement.spacedBy(OrbinMetrics.EDGE.dp),
        ) {
            options.forEachIndexed { index, option ->
                val on = index == selected
                Box(
                    Modifier
                        .sizeIn(minWidth = OrbinMetrics.TOUCH_ANDROID.dp, minHeight = OrbinMetrics.TOUCH_ANDROID.dp)
                        .selectable(selected = on, role = Role.RadioButton) { onSelect(index) },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier
                            .clip(CircleShape)
                            .background(if (on) scheme.raised else Color.Transparent)
                            .border(
                                width = if (on) 1.dp else 0.dp,
                                color = if (on) scheme.accent.mark else Color.Transparent,
                                shape = CircleShape,
                            ).padding(horizontal = PILL_PADDING_X.dp, vertical = PILL_PADDING_Y.dp),
                    ) {
                        BasicText(
                            option,
                            style = roles.label.copy(color = if (on) scheme.accentText else scheme.text),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun kindLabel(kind: PostFilterKind): String =
    when (kind) {
        PostFilterKind.TEXT -> stringResource(Res.string.settings_filter_kind_text)
        PostFilterKind.NAME -> stringResource(Res.string.settings_filter_kind_name)
        PostFilterKind.TRIPCODE -> stringResource(Res.string.settings_filter_kind_trip)
        PostFilterKind.COUNTRY -> stringResource(Res.string.settings_filter_kind_country)
    }

@Composable
private fun actionLabel(action: PostFilterAction): String =
    when (action) {
        PostFilterAction.HIDE -> stringResource(Res.string.settings_filter_hide)
        PostFilterAction.HIGHLIGHT -> stringResource(Res.string.settings_filter_highlight)
    }

private const val PILL_PADDING_X = 12
private const val PILL_PADDING_Y = 6

private fun kindIndex(kind: PostFilterKind): Int = PostFilterKind.entries.indexOf(kind)

private fun actionIndex(action: PostFilterAction): Int = PostFilterAction.entries.indexOf(action)

package com.orbin.ui.search

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.dp
import com.orbin.presentation.search.SearchIntent
import com.orbin.ui.chrome.OrbinIconButton
import com.orbin.ui.chrome.OrbinIcons
import com.orbin.ui.keyboard.SearchFocus
import com.orbin.ui.keyboard.bindSearchFocus
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.search_clear
import com.orbin.ui.resources.search_field_label
import com.orbin.ui.resources.search_field_placeholder
import com.orbin.ui.text.userText
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.LocalTextRoles
import com.orbin.ui.theme.accentFocus
import com.orbin.ui.theme.touchTarget
import com.orbin.ui.tokens.OrbinMetrics
import org.jetbrains.compose.resources.stringResource

/**
 * The query field stays the full width. Search is the keyboard action. Clear sits inside the
 * 44 dp field, and only while there is text.
 */
@Composable
internal fun SearchQueryRow(
    query: String,
    onIntent: (SearchIntent) -> Unit,
    modifier: Modifier = Modifier,
    focus: SearchFocus? = null,
) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    val label = stringResource(Res.string.search_field_label)
    val placeholder = stringResource(Res.string.search_field_placeholder)
    val clear = stringResource(Res.string.search_clear)
    val state = rememberTextFieldState(query)
    val currentQuery by rememberUpdatedState(query)
    val currentIntent by rememberUpdatedState(onIntent)
    LaunchedEffect(query) {
        if (state.text.toString() != query) {
            state.edit { replace(0, length, query) }
        }
    }
    LaunchedEffect(state) {
        snapshotFlow { state.text.toString() }.collect { text ->
            if (text != currentQuery) currentIntent(SearchIntent.QueryChanged(text))
        }
    }
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(OrbinMetrics.CONTROL_RADIUS.dp)
    val endPad = if (state.text.isNotEmpty()) OrbinMetrics.ICON_BUTTON else OrbinMetrics.INSET
    Box(
        modifier
            .fillMaxWidth()
            .touchTarget()
            .testTag(SearchTags.FIELD_TARGET),
        contentAlignment = Alignment.CenterStart,
    ) {
        BasicTextField(
            state = state,
            textStyle =
                roles.body.userText().copy(
                    color = scheme.text,
                    lineHeightStyle = CenteredLine,
                ),
            cursorBrush = SolidColor(scheme.accent.mark),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            onKeyboardAction = { currentIntent(SearchIntent.Submit) },
            lineLimits = TextFieldLineLimits.SingleLine,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(OrbinMetrics.FIELD.dp)
                    .testTag(SearchTags.FIELD)
                    .clip(shape)
                    .background(scheme.raised)
                    .onFocusChanged { focused = it.isFocused }
                    .then(if (focus != null) Modifier.bindSearchFocus(focus) else Modifier)
                    .accentFocus(focused)
                    .semantics { contentDescription = label }
                    .padding(start = OrbinMetrics.INSET.dp, end = endPad.dp),
            decorator = { inner ->
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                    Box(Modifier.fillMaxWidth().wrapContentHeight(), propagateMinConstraints = true) {
                        if (state.text.isEmpty()) {
                            BasicText(
                                placeholder,
                                style =
                                    roles.body.copy(
                                        color = scheme.muted,
                                        lineHeightStyle = CenteredLine,
                                    ),
                            )
                        }
                        inner()
                    }
                }
            },
        )
        if (state.text.isNotEmpty()) {
            OrbinIconButton(
                icon = OrbinIcons.Clear,
                label = clear,
                onClick = { currentIntent(SearchIntent.ClearQuery) },
                modifier = Modifier.align(Alignment.CenterEnd).testTag(SearchTags.CLEAR),
                tint = scheme.muted,
            )
        }
    }
}

private val CenteredLine =
    LineHeightStyle(
        alignment = LineHeightStyle.Alignment.Center,
        trim = LineHeightStyle.Trim.Both,
    )

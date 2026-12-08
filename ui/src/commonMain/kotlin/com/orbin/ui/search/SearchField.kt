package com.orbin.ui.search

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.orbin.presentation.search.SearchIntent
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.search_clear
import com.orbin.ui.resources.search_field_label
import com.orbin.ui.resources.search_field_placeholder
import com.orbin.ui.resources.search_submit
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.LocalTextRoles
import com.orbin.ui.theme.accentFocus
import com.orbin.ui.theme.touchTarget
import com.orbin.ui.tokens.OrbinMetrics
import org.jetbrains.compose.resources.stringResource

@Suppress("DEPRECATION")
@Composable
internal fun SearchQueryRow(
    query: String,
    onIntent: (SearchIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    val label = stringResource(Res.string.search_field_label)
    val placeholder = stringResource(Res.string.search_field_placeholder)
    val clear = stringResource(Res.string.search_clear)
    val submit = stringResource(Res.string.search_submit)
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(OrbinMetrics.CONTROL_RADIUS.dp)
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .weight(1f)
                .touchTarget()
                .testTag(SearchTags.FIELD_TARGET)
                .semantics { contentDescription = label },
            contentAlignment = Alignment.CenterStart,
        ) {
            BasicTextField(
                value = query,
                onValueChange = { onIntent(SearchIntent.QueryChanged(it)) },
                singleLine = true,
                textStyle = roles.body.copy(color = scheme.text),
                cursorBrush = SolidColor(scheme.accent.mark),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onIntent(SearchIntent.Submit) }),
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(OrbinMetrics.FIELD.dp)
                        .testTag(SearchTags.FIELD)
                        .clip(shape)
                        .background(scheme.raised)
                        .onFocusChanged { focused = it.isFocused }
                        .accentFocus(focused)
                        .padding(horizontal = OrbinMetrics.INSET.dp),
                decorationBox = { inner ->
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                        if (query.isEmpty()) {
                            BasicText(placeholder, style = roles.body.copy(color = scheme.muted))
                        }
                        inner()
                    }
                },
            )
        }
        if (query.isNotEmpty()) {
            Box(Modifier.padding(start = OrbinMetrics.TIGHT.dp)) {
                SearchTextButton(clear, SearchTags.CLEAR) { onIntent(SearchIntent.ClearQuery) }
            }
        }
        Box(Modifier.padding(start = OrbinMetrics.TIGHT.dp)) {
            SearchTextButton(submit, SearchTags.SUBMIT, filled = true) { onIntent(SearchIntent.Submit) }
        }
    }
}

@Composable
private fun SearchTextButton(
    label: String,
    tag: String,
    filled: Boolean = false,
    onClick: () -> Unit,
) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    Box(
        Modifier
            .touchTarget()
            .testTag(tag)
            .clip(RoundedCornerShape(OrbinMetrics.CONTROL_RADIUS.dp))
            .background(if (filled) scheme.accent.fill else scheme.surface)
            .semantics { contentDescription = label }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = OrbinMetrics.INSET.dp),
        contentAlignment = Alignment.Center,
    ) {
        val color = if (filled) scheme.accent.onFill else scheme.accentText
        BasicText(label, style = roles.label.copy(color = color))
    }
}

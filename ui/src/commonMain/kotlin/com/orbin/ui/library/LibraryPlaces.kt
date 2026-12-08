package com.orbin.ui.library

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.dialog
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.orbin.presentation.library.LibraryTab
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.library_cancel
import com.orbin.ui.resources.library_clear
import com.orbin.ui.resources.library_clear_body
import com.orbin.ui.resources.library_clear_title
import com.orbin.ui.resources.library_empty_downloads_body
import com.orbin.ui.resources.library_empty_downloads_title
import com.orbin.ui.resources.library_empty_history_body
import com.orbin.ui.resources.library_empty_history_title
import com.orbin.ui.resources.library_empty_saved_body
import com.orbin.ui.resources.library_empty_saved_title
import com.orbin.ui.resources.library_empty_watched_body
import com.orbin.ui.resources.library_empty_watched_title
import com.orbin.ui.resources.library_error_body
import com.orbin.ui.resources.library_error_title
import com.orbin.ui.resources.library_retry
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.LocalTextRoles
import com.orbin.ui.theme.touchTarget
import com.orbin.ui.tokens.OrbinMetrics
import org.jetbrains.compose.resources.stringResource

/** 56 dp circle and the library glyph, standing in until the shared state icon lands. */
@Composable
internal fun LibraryStateIcon(modifier: Modifier = Modifier) {
    val scheme = LocalScheme.current
    Box(
        modifier
            .size(OrbinMetrics.STATE_ICON.dp)
            .clip(CircleShape)
            .background(scheme.raised),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            imageVector = LibraryIcons.Library,
            contentDescription = null,
            modifier = Modifier.size(OrbinMetrics.ICON_STATE_MIN.dp),
            colorFilter = ColorFilter.tint(scheme.muted),
        )
    }
}

@Composable
internal fun LibraryEmpty(tab: LibraryTab) {
    val (title, body) = emptyCopy(tab)
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    Column(
        Modifier.fillMaxWidth().padding(OrbinMetrics.SECTION.dp),
        horizontalAlignment = Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(OrbinMetrics.TIGHT.dp),
    ) {
        LibraryStateIcon()
        BasicText(text = title, style = roles.header.copy(color = scheme.text))
        BasicText(text = body, style = roles.body.copy(color = scheme.muted))
    }
}

@Composable
internal fun LibraryError(onRetry: () -> Unit) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    Column(
        Modifier.fillMaxWidth().padding(OrbinMetrics.SECTION.dp),
        verticalArrangement = Arrangement.spacedBy(OrbinMetrics.TIGHT.dp),
    ) {
        LibraryStateIcon()
        BasicText(
            text = stringResource(Res.string.library_error_title),
            style = roles.header.copy(color = scheme.text),
        )
        BasicText(
            text = stringResource(Res.string.library_error_body),
            style = roles.body.copy(color = scheme.muted),
        )
        Box(
            Modifier
                .padding(top = OrbinMetrics.TIGHT.dp)
                .touchTarget()
                .heightIn(min = OrbinMetrics.BUTTON_PRIMARY.dp)
                .clip(RoundedCornerShape(OrbinMetrics.CONTROL_RADIUS.dp))
                .background(scheme.accent.fill)
                .clickable(role = Role.Button, onClick = onRetry)
                .padding(horizontal = OrbinMetrics.SCREEN.dp),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                text = stringResource(Res.string.library_retry),
                style = roles.label.copy(color = scheme.accent.onFill),
            )
        }
    }
}

/**
 * Bottom sheet for Clear. A handle, Back, and Escape dismiss it. Cancel is text colour and
 * Clear is caution. Neither is violet. Replaced by the shared sheet when that lands.
 */
@Composable
internal fun LibraryClearSheet(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Box(
        Modifier
            .fillMaxSize()
            .testTag(LibraryTags.SHEET)
            .focusRequester(focus)
            .focusable()
            .onPreviewKeyEvent { event ->
                val dismiss = event.key == Key.Escape || event.key == Key.Back
                if (!dismiss) {
                    false
                } else if (event.type == KeyEventType.KeyUp) {
                    onDismiss()
                    true
                } else {
                    true
                }
            },
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(scheme.scrim)
                .clickable(onClick = onDismiss),
        )
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .clip(
                    RoundedCornerShape(
                        topStart = OrbinMetrics.SHEET_RADIUS.dp,
                        topEnd = OrbinMetrics.SHEET_RADIUS.dp,
                    ),
                ).background(scheme.raised)
                .semantics { dialog() }
                .pointerInput(Unit) { detectTapGestures { } }
                .padding(bottom = OrbinMetrics.SCREEN.dp),
            verticalArrangement = Arrangement.spacedBy(OrbinMetrics.INSET.dp),
        ) {
            Box(Modifier.fillMaxWidth().padding(top = OrbinMetrics.TIGHT.dp), contentAlignment = Alignment.TopCenter) {
                Box(
                    Modifier
                        .padding(top = OrbinMetrics.EDGE.dp)
                        .size(width = OrbinMetrics.BLOCK.dp, height = OrbinMetrics.EDGE.dp)
                        .clip(RoundedCornerShape(OrbinMetrics.CONTROL_RADIUS.dp))
                        .background(scheme.muted),
                )
            }
            BasicText(
                text = stringResource(Res.string.library_clear_title),
                modifier = Modifier.padding(horizontal = OrbinMetrics.SCREEN.dp),
                style = roles.header.copy(color = scheme.text),
            )
            BasicText(
                text = stringResource(Res.string.library_clear_body),
                modifier = Modifier.padding(horizontal = OrbinMetrics.SCREEN.dp),
                style = roles.body.copy(color = scheme.muted),
            )
            Row(
                Modifier.fillMaxWidth().padding(horizontal = OrbinMetrics.SCREEN.dp),
                horizontalArrangement = Arrangement.spacedBy(OrbinMetrics.INSET.dp, Alignment.End),
            ) {
                SheetLabel(
                    label = stringResource(Res.string.library_cancel),
                    color = scheme.text,
                    tag = LibraryTags.DISMISS,
                    onClick = onDismiss,
                )
                SheetLabel(
                    label = stringResource(Res.string.library_clear),
                    color = scheme.caution,
                    tag = LibraryTags.CONFIRM,
                    onClick = onConfirm,
                )
            }
        }
    }
}

@Composable
private fun SheetLabel(
    label: String,
    color: Color,
    tag: String,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .testTag(tag)
            .touchTarget()
            .heightIn(min = OrbinMetrics.BUTTON_PRIMARY.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = OrbinMetrics.SCREEN.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(text = label, style = LocalTextRoles.current.label.copy(color = color))
    }
}

@Composable
internal fun emptyCopy(tab: LibraryTab): Pair<String, String> =
    when (tab) {
        LibraryTab.WATCHED ->
            stringResource(Res.string.library_empty_watched_title) to
                stringResource(Res.string.library_empty_watched_body)
        LibraryTab.SAVED ->
            stringResource(Res.string.library_empty_saved_title) to
                stringResource(Res.string.library_empty_saved_body)
        LibraryTab.HISTORY ->
            stringResource(Res.string.library_empty_history_title) to
                stringResource(Res.string.library_empty_history_body)
        LibraryTab.DOWNLOADS ->
            stringResource(Res.string.library_empty_downloads_title) to
                stringResource(Res.string.library_empty_downloads_body)
    }

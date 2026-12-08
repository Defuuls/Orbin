package com.orbin.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.orbin.presentation.library.LibraryTab
import com.orbin.ui.chrome.OrbinIcons
import com.orbin.ui.chrome.OrbinSheet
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
import com.orbin.ui.state.ErrorState
import com.orbin.ui.state.StateIcon
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.LocalTextRoles
import com.orbin.ui.theme.touchTarget
import com.orbin.ui.tokens.OrbinMetrics
import org.jetbrains.compose.resources.stringResource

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
        StateIcon(OrbinIcons.Library)
        BasicText(text = title, style = roles.header.copy(color = scheme.text))
        BasicText(text = body, style = roles.body.copy(color = scheme.muted))
    }
}

@Composable
internal fun LibraryError(onRetry: () -> Unit) {
    ErrorState(
        title = stringResource(Res.string.library_error_title),
        body = stringResource(Res.string.library_error_body),
        onRetry = onRetry,
        icon = OrbinIcons.NoConnection,
    )
}

/** Clear confirmation on the shared sheet. Cancel is text colour and Clear is caution. */
@Composable
internal fun LibraryClearSheet(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .background(scheme.scrim)
                .clickable(onClick = onDismiss),
        )
        OrbinSheet(onDismiss = onDismiss, modifier = Modifier.align(Alignment.BottomCenter)) {
            BasicText(
                text = stringResource(Res.string.library_clear_title),
                modifier = Modifier.padding(horizontal = OrbinMetrics.SCREEN.dp),
                style = roles.header.copy(color = scheme.text),
            )
            BasicText(
                text = stringResource(Res.string.library_clear_body),
                modifier = Modifier.padding(horizontal = OrbinMetrics.SCREEN.dp, vertical = OrbinMetrics.INSET.dp),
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

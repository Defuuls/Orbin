package com.orbin.ui.chrome

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.dialog
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.ui_close
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.LocalTextRoles
import com.orbin.ui.tokens.OrbinMetrics
import org.jetbrains.compose.resources.stringResource

/**
 * The standard sheet. A drag handle, a 48 Close button, dialog semantics, and Back or Escape
 * to dismiss. [content] is the rows.
 *
 * On a phone window the sheet hugs its rows, keeps the drag handle, and keeps the top corner.
 * On a window that [showsTwoPanes], on Android, desktop, and iOS, the raised ground fills that
 * window and the handle is hidden. The decision is the window, not the pane that opened the
 * sheet. A sheet opened inside a pane still covers the window. The close button, the title, and
 * the rows stay in a centered column no wider than [OrbinMetrics.SHEET_CONTENT_MAX]. Close,
 * Back, and Escape still dismiss it.
 *
 * Back is installed only when [LocalNavigationEventDispatcherOwner] is already set. A host
 * with none, such as a dialog window, still closes from Escape and the Close button. This
 * sheet does not fail, and it does not install a navigation Back handler, in that case.
 *
 * [reserveIconSlot] is fixed before the rows compose. Pass true when any row has a leading
 * icon so every row keeps the slot on the first frame.
 */
@Composable
fun OrbinSheet(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    reserveIconSlot: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scheme = LocalScheme.current
    val focus = remember { FocusRequester() }
    val close = stringResource(Res.string.ui_close)
    val icons = remember(reserveIconSlot) { SheetIconLane(reserveIconSlot) }
    val forced = LocalSheetStyle.current
    val full = (forced ?: windowSheetStyle()) == SheetStyle.FullSize
    val windowPx = LocalWindowInfo.current.containerSize
    var coversWindow by remember { mutableStateOf(false) }
    val corner = if (full) 0.dp else OrbinMetrics.SHEET_RADIUS.dp
    val placed =
        if (full && forced == null) {
            Modifier.onPlaced { coords ->
                val smaller =
                    windowPx.width > 0 &&
                        windowPx.height > 0 &&
                        (coords.size.width + 1 < windowPx.width || coords.size.height + 1 < windowPx.height)
                if (smaller != coversWindow) coversWindow = smaller
            }
        } else {
            Modifier
        }
    LaunchedEffect(Unit) { focus.requestFocus() }
    if (full && forced == null && coversWindow) {
        val direction = LocalLayoutDirection.current
        Dialog(
            onDismissRequest = onDismiss,
            properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false),
        ) {
            CompositionLocalProvider(
                LocalSheetStyle provides SheetStyle.FullSize,
                LocalLayoutDirection provides direction,
            ) {
                OrbinSheet(
                    onDismiss = onDismiss,
                    modifier = Modifier.fillMaxSize(),
                    reserveIconSlot = reserveIconSlot,
                    content = content,
                )
            }
        }
        return
    }
    if (LocalNavigationEventDispatcherOwner.current != null) {
        NavigationBackHandler(
            state = rememberNavigationEventState(NavigationEventInfo.None),
            isBackEnabled = true,
            onBackCompleted = onDismiss,
        )
    }
    Column(
        modifier
            .testTag(ChromeTags.SHEET)
            .then(if (full) Modifier.fillMaxSize() else Modifier.fillMaxWidth())
            .then(placed)
            .clip(RoundedCornerShape(topStart = corner, topEnd = corner))
            .background(scheme.raised)
            .semantics { dialog() }
            .focusRequester(focus)
            .focusable()
            .onPreviewKeyEvent { event ->
                val dismiss = event.type == KeyEventType.KeyUp && event.key == Key.Escape
                if (dismiss) {
                    onDismiss()
                    true
                } else {
                    false
                }
            }.padding(bottom = OrbinMetrics.SCREEN.dp),
    ) {
        if (full) {
            Column(
                Modifier
                    .widthIn(max = OrbinMetrics.SHEET_CONTENT_MAX.dp)
                    .fillMaxWidth()
                    .align(Alignment.CenterHorizontally),
            ) {
                SheetBody(showHandle = false, close = close, onDismiss = onDismiss, icons = icons, content = content)
            }
        } else {
            SheetBody(showHandle = true, close = close, onDismiss = onDismiss, icons = icons, content = content)
        }
    }
}

@Composable
private fun ColumnScope.SheetBody(
    showHandle: Boolean,
    close: String,
    onDismiss: () -> Unit,
    icons: SheetIconLane,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scheme = LocalScheme.current
    Box(Modifier.fillMaxWidth().padding(top = OrbinMetrics.TIGHT.dp)) {
        if (showHandle) {
            Box(
                Modifier
                    .testTag(ChromeTags.SHEET_HANDLE)
                    .align(Alignment.TopCenter)
                    .padding(top = OrbinMetrics.SHEET_HANDLE_HEIGHT.dp)
                    .size(width = OrbinMetrics.SHEET_HANDLE_WIDTH.dp, height = OrbinMetrics.SHEET_HANDLE_HEIGHT.dp)
                    .clip(RoundedCornerShape(OrbinMetrics.CONTROL_RADIUS.dp))
                    .background(scheme.muted),
            )
        }
        OrbinIconButton(
            icon = OrbinIcons.Clear,
            label = close,
            onClick = onDismiss,
            tint = scheme.text,
            modifier = Modifier.align(Alignment.TopEnd).testTag(ChromeTags.SHEET_CLOSE),
        )
    }
    CompositionLocalProvider(LocalSheetIconLane provides icons) {
        content()
    }
}

/**
 * A 56 dp sheet row. [icon] is an optional 24 dp leading mark. When any row in the sheet has
 * an icon, the others keep an empty 24 slot so the labels share one line. The selected row
 * shows a violet check.
 */
@Composable
fun OrbinSheetRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    val showIcon = icon != null || LocalSheetIconLane.current.reserved
    Row(
        modifier
            .testTag(ChromeTags.sheetRow(label))
            .fillMaxWidth()
            .heightIn(min = OrbinMetrics.SHEET_ROW.dp)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = OrbinMetrics.SCREEN.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(OrbinMetrics.INSET.dp),
    ) {
        if (showIcon) {
            Box(Modifier.size(OrbinMetrics.ICON_DEFAULT.dp), contentAlignment = Alignment.Center) {
                if (icon != null) {
                    Image(
                        imageVector = icon,
                        contentDescription = null,
                        modifier = Modifier.size(OrbinMetrics.ICON_DEFAULT.dp),
                        colorFilter = ColorFilter.tint(scheme.text),
                    )
                }
            }
        }
        BasicText(
            text = label,
            modifier = Modifier.weight(1f),
            style = roles.label.copy(color = scheme.text),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
        if (selected) {
            Image(
                imageVector = OrbinIcons.Check,
                contentDescription = null,
                modifier = Modifier.size(OrbinMetrics.ICON_DEFAULT.dp).testTag(ChromeTags.SHEET_CHECK),
                colorFilter = ColorFilter.tint(scheme.accentText),
            )
        }
    }
}

/** Shared by the rows of one sheet. Decided before those rows compose. */
private class SheetIconLane(
    val reserved: Boolean,
)

private val LocalSheetIconLane = staticCompositionLocalOf { SheetIconLane(reserved = false) }

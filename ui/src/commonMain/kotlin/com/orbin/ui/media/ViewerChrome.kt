package com.orbin.ui.media

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.popup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.orbin.presentation.media.ViewerActions
import com.orbin.presentation.media.ViewerAnchor
import com.orbin.presentation.media.ViewerFile
import com.orbin.presentation.media.ViewerIntent
import com.orbin.presentation.media.canOfferShare
import com.orbin.presentation.media.viewerDimensions
import com.orbin.presentation.media.viewerSizeLabel
import com.orbin.ui.chrome.OrbinIcons
import com.orbin.ui.keyboard.keyboardFocusRing
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.ui_close
import com.orbin.ui.resources.ui_more
import com.orbin.ui.resources.viewer_copy_link
import com.orbin.ui.resources.viewer_download
import com.orbin.ui.resources.viewer_file_info
import com.orbin.ui.resources.viewer_next
import com.orbin.ui.resources.viewer_open_browser
import com.orbin.ui.resources.viewer_previous
import com.orbin.ui.resources.viewer_share
import com.orbin.ui.text.isolateEmbeds
import com.orbin.ui.text.isolateLtr
import com.orbin.ui.text.userText
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.LocalTextRoles
import com.orbin.ui.theme.touchTarget
import com.orbin.ui.theme.touchTargetForPlatform
import com.orbin.ui.tokens.OrbinMetrics
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun ViewerCloseButton(
    focused: MutableList<String>,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val close = stringResource(Res.string.ui_close)
    ViewerIconButton(
        icon = OrbinIcons.Clear,
        label = close,
        tag = ViewerTags.CLOSE,
        focusId = ViewerTags.CLOSE,
        focused = focused,
        onClick = onClose,
        modifier = modifier,
        circle = true,
    )
}

@Composable
internal fun ViewerChromeOverlay(
    file: ViewerFile,
    count: String,
    showArrows: Boolean,
    menu: Boolean,
    info: Boolean,
    actions: ViewerActions,
    focused: MutableList<String>,
    onIntent: (ViewerIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = LocalScheme.current
    Box(modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().height(OrbinMetrics.TOP_BAR.dp)) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(listOf(scheme.scrim, scheme.scrimClear))),
            )
            ViewerCaptionRow(
                file = file,
                count = count,
                actions = actions,
                menu = menu,
                info = info,
                focused = focused,
                onIntent = onIntent,
                modifier = Modifier.fillMaxSize(),
            )
        }
        if (showArrows) {
            ViewerArrow(
                label = stringResource(Res.string.viewer_previous),
                tag = ViewerTags.PREVIOUS,
                mirror = false,
                focused = focused,
                onClick = { onIntent(ViewerIntent.Step(-1)) },
                modifier = Modifier.align(Alignment.CenterStart),
            )
            ViewerArrow(
                label = stringResource(Res.string.viewer_next),
                tag = ViewerTags.NEXT,
                mirror = true,
                focused = focused,
                onClick = { onIntent(ViewerIntent.Step(1)) },
                modifier = Modifier.align(Alignment.CenterEnd),
            )
        }
    }
}

@Composable
private fun ViewerCaptionRow(
    file: ViewerFile,
    count: String,
    actions: ViewerActions,
    menu: Boolean,
    info: Boolean,
    focused: MutableList<String>,
    onIntent: (ViewerIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    val density = LocalDensity.current
    var shareAnchor by remember { mutableStateOf<ViewerAnchor?>(null) }
    var countWidthPx by remember { mutableStateOf(0f) }
    val closePx = with(density) { touchTargetForPlatform().dp.toPx() }
    BoxWithConstraints(modifier) {
        val barPx = with(density) { maxWidth.toPx() }
        val place =
            viewerBarPlacement(
                bar = barPx,
                countWidth = countWidthPx,
                closeWidth = closePx,
                actionWidth = closePx * VIEWER_ACTION_BUTTONS,
                columnMax = with(density) { OrbinMetrics.SHEET_CONTENT_MAX.dp.toPx() },
                closeGap = with(density) { OrbinMetrics.TIGHT.dp.toPx() },
                countGap = with(density) { OrbinMetrics.EDGE.dp.toPx() },
            )
        val nameStart = with(density) { place.nameStart.toDp() }
        val nameWidth = with(density) { (place.nameEnd - place.nameStart).toDp() }
        val actionsEndInset = with(density) { (barPx - place.actionsEnd).toDp() }
        val actionsWidth = with(density) { (place.actionsEnd - place.actionsStart).toDp() }
        Box(Modifier.fillMaxSize()) {
            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = nameStart)
                    .width(nameWidth),
            ) {
                ViewerFittedText(
                    text = file.name,
                    style = roles.header,
                    color = scheme.onMedia,
                    modifier = Modifier.fillMaxWidth().testTag(ViewerTags.NAME),
                )
            }
            Row(
                Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = actionsEndInset)
                    .width(actionsWidth),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ViewerIconButton(
                    icon = OrbinIcons.Save,
                    label = stringResource(Res.string.viewer_download),
                    tag = ViewerTags.SAVE,
                    focusId = ViewerTags.SAVE,
                    focused = focused,
                    onClick = { actions.onSave(file) },
                )
                ViewerIconButton(
                    icon = OrbinIcons.Share,
                    label = stringResource(Res.string.viewer_share),
                    tag = ViewerTags.SHARE,
                    focusId = ViewerTags.SHARE,
                    focused = focused,
                    onClick = { if (canOfferShare(file)) actions.onShare(file, shareAnchor) },
                    modifier =
                        Modifier.onGloballyPositioned { coordinates ->
                            val origin = coordinates.positionInRoot()
                            shareAnchor =
                                ViewerAnchor(
                                    left = origin.x,
                                    top = origin.y,
                                    width = coordinates.size.width.toFloat(),
                                    height = coordinates.size.height.toFloat(),
                                )
                        },
                )
                Box {
                    ViewerIconButton(
                        icon = OrbinIcons.Overflow,
                        label = stringResource(Res.string.ui_more),
                        tag = ViewerTags.MORE,
                        focusId = ViewerTags.MORE,
                        focused = focused,
                        onClick = { onIntent(ViewerIntent.OpenMenu) },
                    )
                    if (menu) {
                        ViewerMenu(
                            file = file,
                            allowBrowser = actions.allowBrowser,
                            onIntent = onIntent,
                            onCopy = { actions.onCopyLink(file) },
                            onBrowser = { actions.onOpenBrowser(file) },
                        )
                    }
                    if (info) ViewerInfo(file, onIntent)
                }
            }
            BasicText(
                text = count,
                modifier =
                    Modifier
                        .align(Alignment.Center)
                        .testTag(ViewerTags.COUNT)
                        .onGloballyPositioned { coordinates ->
                            val next = coordinates.size.width.toFloat()
                            if (next != countWidthPx) countWidthPx = next
                        },
                style = roles.caption.copy(color = scheme.onMedia, textAlign = TextAlign.Center),
            )
        }
    }
}

private const val VIEWER_ACTION_BUTTONS = 3f

@Composable
private fun ViewerMenu(
    file: ViewerFile,
    allowBrowser: Boolean,
    onIntent: (ViewerIntent) -> Unit,
    onCopy: () -> Unit,
    onBrowser: () -> Unit,
) {
    val rows =
        buildList {
            add(stringResource(Res.string.viewer_file_info) to { onIntent(ViewerIntent.OpenInfo) })
            if (file.url.isNotBlank()) {
                add(
                    stringResource(Res.string.viewer_copy_link) to {
                        onIntent(ViewerIntent.CloseMenu)
                        onCopy()
                    },
                )
            }
            if (allowBrowser && file.url.isNotBlank()) {
                add(
                    stringResource(Res.string.viewer_open_browser) to {
                        onIntent(ViewerIntent.CloseMenu)
                        onBrowser()
                    },
                )
            }
        }
    ViewerPopup(onDismiss = { onIntent(ViewerIntent.CloseMenu) }, tag = ViewerTags.MENU) {
        rows.forEach { (label, click) ->
            ViewerMenuRow(label, click)
        }
    }
}

@Composable
private fun ViewerInfo(
    file: ViewerFile,
    onIntent: (ViewerIntent) -> Unit,
) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    ViewerPopup(onDismiss = { onIntent(ViewerIntent.CloseInfo) }, tag = ViewerTags.INFO) {
        Column(
            Modifier.padding(OrbinMetrics.SCREEN.dp),
            verticalArrangement = Arrangement.spacedBy(OrbinMetrics.TIGHT.dp),
        ) {
            BasicText(
                text = file.name.isolateEmbeds(),
                style = roles.body.userText().copy(color = scheme.text),
            )
            if (file.caption.isNotBlank()) {
                ViewerFittedText(file.caption, roles.body, scheme.text)
            }
            viewerSizeLabel(file.sizeBytes)?.let { size ->
                BasicText(text = size.isolateLtr(), style = roles.body.copy(color = scheme.text))
            }
            viewerDimensions(file.width, file.height)?.let { dimensions ->
                BasicText(text = dimensions.isolateLtr(), style = roles.body.copy(color = scheme.text))
            }
        }
    }
}

@Composable
private fun ViewerPopup(
    onDismiss: () -> Unit,
    tag: String,
    content: @Composable () -> Unit,
) {
    Popup(
        alignment = Alignment.TopEnd,
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = true),
    ) {
        Column(
            Modifier
                .testTag(tag)
                .semantics { popup() }
                .onPreviewKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown && event.key == Key.Escape) {
                        onDismiss()
                        true
                    } else {
                        false
                    }
                }.widthIn(max = OrbinMetrics.SHEET_CONTENT_MAX.dp)
                .clip(RoundedCornerShape(OrbinMetrics.SHEET_RADIUS.dp))
                .background(LocalScheme.current.raised),
        ) {
            content()
        }
    }
}

@Composable
private fun ViewerMenuRow(
    label: String,
    onClick: () -> Unit,
) {
    val scheme = LocalScheme.current
    Box(
        Modifier
            .fillMaxWidth()
            .touchTarget()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = OrbinMetrics.SCREEN.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        BasicText(text = label, style = LocalTextRoles.current.label.copy(color = scheme.text))
    }
}

@Composable
private fun ViewerArrow(
    label: String,
    tag: String,
    mirror: Boolean,
    focused: MutableList<String>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ViewerIconButton(
        icon = OrbinIcons.Back,
        label = label,
        tag = tag,
        focusId = tag,
        focused = focused,
        onClick = onClick,
        modifier = modifier.graphicsLayer { if (mirror) scaleX = -1f },
        circle = true,
    )
}

@Composable
internal fun ViewerIconButton(
    icon: ImageVector,
    label: String,
    tag: String,
    focusId: String,
    focused: MutableList<String>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    circle: Boolean = false,
) {
    val scheme = LocalScheme.current
    val held = focusId in focused
    Box(
        modifier
            .testTag(tag)
            .touchTarget()
            .onFocusChanged { change ->
                if (change.isFocused) {
                    if (focusId !in focused) focused.add(focusId)
                } else {
                    focused.remove(focusId)
                }
            }.keyboardFocusRing(held)
            .clip(CircleShape)
            .then(if (circle) Modifier.background(scheme.scrim) else Modifier)
            .semantics { contentDescription = label }
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(OrbinMetrics.ICON_DEFAULT.dp),
            colorFilter = ColorFilter.tint(scheme.onMedia),
        )
    }
}

package com.orbin.uipulse

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/** Test tag of the whole stream, the surface a long press opens the controls from. */
const val PULSE_STREAM_TAG = "pulse-stream"

private val LineMinHeight = 56.dp
private val TouchMinHeight = 48.dp
private val EdgePadding = 16.dp

/**
 * The single stream: a heading, a one-line summary and a plain list of text lines. There are no
 * cards or bars. A post's attachments sit under its text when [media] is given. Holding anywhere
 * on the stream opens the controls; [controlsLabel] is the same action as a visible button, for
 * keyboards and screen readers.
 */
@Composable
fun PulseStream(
    lensName: String,
    summary: String,
    controlsLabel: String,
    lines: List<PulseLineUi>,
    onLineClick: ((String) -> Unit)?,
    onOpenControls: () -> Unit,
    modifier: Modifier = Modifier,
    unreadLabel: String = "",
    onVisibleLines: (List<String>) -> Unit = {},
    clip: PulseClipAction? = null,
    media: PulseStreamMedia? = null,
    siteLabel: String? = null,
    onCycleSite: (() -> Unit)? = null,
) {
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val currentLines = rememberUpdatedState(lines)
    val reportVisible = rememberUpdatedState(onVisibleLines)
    var expandedId by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(listState) {
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.mapNotNull { it.key as? String } }
            .distinctUntilChanged()
            .collect { reportVisible.value(it) }
    }
    Column(
        modifier =
            modifier
                .fillMaxSize()
                .testTag(PULSE_STREAM_TAG)
                .onPreviewKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown && event.utf16CodePoint == '/'.code) {
                        onOpenControls()
                        true
                    } else {
                        false
                    }
                }.pointerInput(onOpenControls) {
                    detectTapGestures(onLongPress = { onOpenControls() })
                },
    ) {
        StreamStrip(
            lensName = lensName,
            summary = summary,
            controlsLabel = controlsLabel,
            onOpenControls = onOpenControls,
            onScrollToTop = { scope.launch { listState.animateScrollToItem(0) } },
            siteLabel = siteLabel,
            onCycleSite = onCycleSite,
        )
        LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
            items(lines, key = { it.id }) { line ->
                val lineClick: (() -> Unit)? =
                    when {
                        line.actions.isNotEmpty() -> {
                            { expandedId = if (expandedId == line.id) null else line.id }
                        }
                        onLineClick != null -> {
                            { onLineClick(line.id) }
                        }
                        else -> null
                    }
                StreamLine(
                    line = line,
                    unreadLabel = unreadLabel,
                    clip = clip,
                    media = media,
                    expanded = expandedId == line.id,
                    onClick = lineClick,
                    onRef = { postNo ->
                        val index = lineIndexOfNumber(currentLines.value, postNo)
                        if (index >= 0) scope.launch { listState.animateScrollToItem(index) }
                    },
                    modifier = Modifier.animateItem(),
                )
            }
        }
    }
}

@Composable
private fun StreamStrip(
    lensName: String,
    summary: String,
    controlsLabel: String,
    onOpenControls: () -> Unit,
    onScrollToTop: () -> Unit,
    siteLabel: String? = null,
    onCycleSite: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = EdgePadding, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.weight(1f).heightIn(min = TouchMinHeight).clickable(onClick = onScrollToTop),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = lensName,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = summary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        if (siteLabel != null && onCycleSite != null) {
            TextButton(onClick = onCycleSite, modifier = Modifier.heightIn(min = TouchMinHeight)) {
                Text(siteLabel)
            }
        }
        TextButton(onClick = onOpenControls, modifier = Modifier.heightIn(min = TouchMinHeight)) {
            Text(controlsLabel)
        }
    }
}

@Composable
private fun StreamLine(
    line: PulseLineUi,
    unreadLabel: String,
    clip: PulseClipAction?,
    media: PulseStreamMedia?,
    expanded: Boolean,
    onClick: (() -> Unit)?,
    onRef: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val shownMedia = if (media == null) emptyList() else line.media
    Column(modifier = modifier.fillMaxWidth()) {
        if (line.body.isEmpty() && shownMedia.isEmpty()) {
            TitleLine(line, unreadLabel, onClick)
        } else {
            PostLine(line, unreadLabel, clip, onClick, onRef) {
                if (media != null && shownMedia.isNotEmpty()) PulseInlineMedia(shownMedia, media)
            }
        }
        AnimatedVisibility(visible = expanded && line.actions.isNotEmpty()) {
            LineActions(line.actions)
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun LineActions(actions: List<PulseLineAction>) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = EdgePadding, end = EdgePadding, bottom = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        actions.forEach { action ->
            TextButton(onClick = action.onClick, modifier = Modifier.heightIn(min = LineMinHeight)) {
                Text(action.label)
            }
        }
    }
}

@Composable
private fun TitleLine(
    line: PulseLineUi,
    unreadLabel: String,
    onClick: (() -> Unit)?,
) {
    val accent = if (line.unread) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
    val tapModifier = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = LineMinHeight)
                .then(tapModifier)
                .padding(horizontal = EdgePadding, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = line.age,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Column(modifier = Modifier.weight(1f)) {
            if (line.unread && unreadLabel.isNotEmpty()) UnreadLabel(unreadLabel)
            Text(
                text = line.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = if (line.unread) FontWeight.SemiBold else FontWeight.Normal,
                color = accent,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = line.sub,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (line.trailing.isNotEmpty()) {
            Text(text = line.trailing, style = MaterialTheme.typography.labelMedium, color = accent)
        }
    }
}

@Composable
private fun UnreadLabel(label: String) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
    )
}

/**
 * A post: a detail row, then its text line by line, with references that scroll to their post,
 * then whatever [after] draws (its attachments).
 */
@Composable
private fun PostLine(
    line: PulseLineUi,
    unreadLabel: String,
    clip: PulseClipAction?,
    onClick: (() -> Unit)?,
    onRef: (Long) -> Unit,
    after: @Composable () -> Unit = {},
) {
    val accent = if (line.unread) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    val refStyle = SpanStyle(color = MaterialTheme.colorScheme.primary)
    val tapModifier = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .then(tapModifier)
                .padding(horizontal = EdgePadding, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.semantics(mergeDescendants = true) {},
        ) {
            if (line.unread && unreadLabel.isNotEmpty()) UnreadLabel(unreadLabel)
            Text(
                text = line.age,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = line.sub,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (line.unread) FontWeight.SemiBold else FontWeight.Normal,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (line.trailing.isNotEmpty()) {
                Text(text = line.trailing, style = MaterialTheme.typography.labelMedium, color = accent)
            }
        }
        line.body.forEach { bodyLine ->
            Text(
                text = annotateBody(bodyLine, refStyle, clip, onRef),
                style = MaterialTheme.typography.bodyMedium,
                color =
                    if (bodyLine.quote) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurface,
            )
        }
        after()
    }
}

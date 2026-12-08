package com.orbin.ui.thread

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.orbin.presentation.thread.ThreadAction
import com.orbin.presentation.thread.ThreadIntent
import com.orbin.presentation.thread.ThreadMedia
import com.orbin.presentation.thread.ThreadMediaKind
import com.orbin.presentation.thread.ThreadPost
import com.orbin.ui.chrome.OrbinIconButton
import com.orbin.ui.chrome.OrbinIcons
import com.orbin.ui.media.MediaImage
import com.orbin.ui.media.MediaKind
import com.orbin.ui.media.MediaVisual
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.thread_collapse
import com.orbin.ui.resources.thread_copy
import com.orbin.ui.resources.thread_copy_link
import com.orbin.ui.resources.thread_expand
import com.orbin.ui.resources.thread_hidden
import com.orbin.ui.resources.thread_hide
import com.orbin.ui.resources.thread_open_browser
import com.orbin.ui.resources.thread_open_media
import com.orbin.ui.resources.thread_parent
import com.orbin.ui.resources.thread_save
import com.orbin.ui.resources.thread_share
import com.orbin.ui.resources.thread_watch
import com.orbin.ui.resources.ui_new
import com.orbin.ui.resources.ui_new_reply
import com.orbin.ui.resources.ui_op
import com.orbin.ui.text.isolateLtr
import com.orbin.ui.text.userText
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.LocalTextRoles
import com.orbin.ui.theme.TextRoles
import com.orbin.ui.tokens.OrbinMetrics
import com.orbin.ui.tokens.TypeStep
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun ThreadReply(
    post: ThreadPost,
    textSelect: Boolean,
    highlighted: Boolean,
    onIntent: (ThreadIntent) -> Unit,
    modifier: Modifier = Modifier,
    title: String = "",
) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    val labels = labelsFor(post)
    var drag by remember(post.id) { mutableFloatStateOf(0f) }
    val density = LocalDensity.current
    val sign = physicalDragSign()
    val visual = post.depth.coerceAtMost(VISUAL_DEPTH_CAP)
    val contentStart = (OrbinMetrics.SCREEN + visual * OrbinMetrics.INSET).dp
    Box(
        modifier
            .fillMaxWidth()
            .background(scheme.surface)
            .semantics { selected = highlighted }
            .testTag(ThreadTags.post(post.id))
            .semantics {
                customActions =
                    labels.map { (action, label) ->
                        CustomAccessibilityAction(label) {
                            onIntent(intentFor(post, action))
                            true
                        }
                    }
            },
    ) {
        Column(Modifier.fillMaxWidth()) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .absoluteOffset(x = with(density) { drag.toDp() })
                    .pointerInput(post.id, sign) {
                        detectHorizontalDragGestures(
                            onDragEnd = {
                                val dp = with(density) { drag.toDp().value }
                                onIntent(ThreadIntent.Drag(post.id, dp * sign))
                                drag = 0f
                            },
                            onDragCancel = { drag = 0f },
                            onHorizontalDrag = { _, amount ->
                                drag += amount
                                threadDragSamples?.invoke(drag)
                            },
                        )
                    },
            ) {
                Row(Modifier.fillMaxWidth()) {
                    Spacer(Modifier.width(contentStart))
                    ReplyColumn(post, textSelect, onIntent, title, roles, labels)
                }
            }
            Box(Modifier.fillMaxWidth().height(OrbinMetrics.DIVIDER.dp).background(scheme.hairline))
        }
        if (visual > 0 || post.fresh) {
            DepthMarks(post, visual)
        }
    }
}

/**
 * A drag reports a physical delta, positive when the finger moves right.
 * This is the only layout-direction read: the sign flips in RTL so a drag toward the start stays negative.
 */
@Composable
private fun physicalDragSign(): Float = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f

/** Samples of the physical drag offset, in px, for tests. Production leaves this unset. */
internal var threadDragSamples: ((Float) -> Unit)? = null

@Composable
private fun RowScope.ReplyColumn(
    post: ThreadPost,
    textSelect: Boolean,
    onIntent: (ThreadIntent) -> Unit,
    title: String,
    roles: TextRoles,
    labels: List<Pair<ThreadAction, String>>,
) {
    val scheme = LocalScheme.current
    Column(
        Modifier
            .weight(1f)
            .padding(
                end = OrbinMetrics.INSET.dp,
                top = OrbinMetrics.TIGHT.dp,
                bottom = OrbinMetrics.TIGHT.dp,
            ),
        verticalArrangement = Arrangement.spacedBy(OrbinMetrics.EDGE.dp),
    ) {
        if (post.opening && title.isNotBlank()) {
            BasicText(
                text = title,
                modifier = Modifier.fillMaxWidth().semantics { heading() },
                style = roles.header.copy(color = scheme.text).userText(),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Header(post, onIntent)
        ThreadBodyBlock(post, textSelect, onIntent)
        MediaRow(post, onIntent)
        if (post.hiddenChildren > 0) {
            BasicText(
                text = stringResource(Res.string.thread_hidden, post.hiddenChildren),
                style = LocalTextRoles.current.meta.copy(color = scheme.muted),
            )
        }
        ActionRow(post, labels, onIntent)
    }
}

/** Rail and new-reply edge. `start` padding mirrors them; the same node is the test probe. */
@Composable
private fun BoxScope.DepthMarks(
    post: ThreadPost,
    visual: Int,
) {
    val scheme = LocalScheme.current
    Box(Modifier.matchParentSize()) {
        if (visual > 0) {
            DepthMark(
                start = (OrbinMetrics.SCREEN + (visual - 1) * OrbinMetrics.INSET).dp,
                thickness = OrbinMetrics.REPLY_RAIL.dp,
                color = scheme.muted,
                tag = ThreadTags.rail(post.id),
            )
        }
        if (post.fresh) {
            DepthMark(
                start = (OrbinMetrics.SCREEN + visual * OrbinMetrics.INSET - OrbinMetrics.NEW_REPLY_EDGE).dp,
                thickness = OrbinMetrics.NEW_REPLY_EDGE.dp,
                color = scheme.live,
                tag = ThreadTags.fresh(post.id),
            )
        }
    }
}

@Composable
private fun DepthMark(
    start: Dp,
    thickness: Dp,
    color: Color,
    tag: String,
) {
    Box(Modifier.padding(start = start).fillMaxHeight()) {
        Box(
            Modifier
                .width(thickness)
                .fillMaxHeight()
                .background(color)
                .testTag(tag),
        )
    }
}

@Composable
private fun Header(
    post: ThreadPost,
    onIntent: (ThreadIntent) -> Unit,
) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(OrbinMetrics.TIGHT.dp),
        verticalArrangement = Arrangement.spacedBy(OrbinMetrics.EDGE.dp),
    ) {
        BasicText(text = post.author, style = roles.label.copy(color = scheme.text).userText())
        if (post.originalPoster) {
            BasicText(
                text = stringResource(Res.string.ui_op),
                modifier = Modifier.testTag(ThreadTags.op(post.id)),
                style = marker(roles, OrbinMetrics.opLabel, scheme.live),
            )
        }
        if (post.fresh) {
            val newReply = stringResource(Res.string.ui_new_reply)
            BasicText(
                text = stringResource(Res.string.ui_new),
                modifier =
                    Modifier
                        .testTag(ThreadTags.label(post.id))
                        .semantics { contentDescription = newReply },
                style = marker(roles, OrbinMetrics.newLabel, scheme.live),
            )
        }
        if (post.time.isNotEmpty()) {
            BasicText(text = post.time.isolateLtr(), style = roles.figures.copy(color = scheme.muted))
        }
        val parent = post.parentId
        if (parent != null) {
            val label = ">>$parent"
            val description = stringResource(Res.string.thread_parent, parent)
            BasicText(
                text = label.isolateLtr(),
                modifier =
                    Modifier
                        .testTag(ThreadTags.parent(post.id))
                        .clickable(role = Role.Button) { onIntent(ThreadIntent.JumpTo(parent)) }
                        .semantics { contentDescription = description },
                style = roles.label.copy(color = scheme.accentText).userText(),
            )
        }
    }
}

@Composable
private fun MediaRow(
    post: ThreadPost,
    onIntent: (ThreadIntent) -> Unit,
) {
    if (post.media.isEmpty()) return
    val side = if (post.opening) OrbinMetrics.THUMB_THREAD_OP else OrbinMetrics.LIST_THUMB_SIZE
    Row(horizontalArrangement = Arrangement.spacedBy(OrbinMetrics.TIGHT.dp)) {
        post.media.forEach { media ->
            MediaImage(
                media = media.visual(),
                revealed = !media.spoiler || media.revealed,
                onReveal = { onIntent(ThreadIntent.RevealMedia(post.id, media.viewerIndex)) },
                onRetry = { onIntent(ThreadIntent.RevealMedia(post.id, media.viewerIndex)) },
                onClick = { onIntent(ThreadIntent.OpenMedia(post.id, media.viewerIndex)) },
                modifier = Modifier.size(side.dp).testTag(ThreadTags.media(post.id, media.viewerIndex)),
                cornerRadius = OrbinMetrics.LIST_THUMB_RADIUS.dp,
            )
        }
    }
}

@Composable
private fun ActionRow(
    post: ThreadPost,
    labels: List<Pair<ThreadAction, String>>,
    onIntent: (ThreadIntent) -> Unit,
) {
    val ink = LocalScheme.current.text
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(OrbinMetrics.TIGHT.dp),
    ) {
        labels.forEach { (action, label) ->
            val shown =
                if (action == ThreadAction.Collapse && post.collapsed) {
                    stringResource(Res.string.thread_expand)
                } else {
                    label
                }
            OrbinIconButton(
                icon = iconFor(action),
                label = shown,
                onClick = { onIntent(intentFor(post, action)) },
                modifier = Modifier.testTag(ThreadTags.action(post.id, action.name)),
                tint = ink,
            )
        }
    }
}

private fun iconFor(action: ThreadAction) =
    when (action) {
        ThreadAction.Watch -> OrbinIcons.Watch
        ThreadAction.Save -> OrbinIcons.Save
        ThreadAction.Hide -> OrbinIcons.EyeOff
        ThreadAction.Collapse -> OrbinIcons.Collapse
        ThreadAction.Share -> OrbinIcons.Share
        ThreadAction.OpenMedia -> OrbinIcons.Image
        ThreadAction.CopyLink -> OrbinIcons.Copy
        ThreadAction.CopyText -> OrbinIcons.Copy
        ThreadAction.OpenBrowser -> OrbinIcons.OpenExternal
    }

@Composable
private fun labelsFor(post: ThreadPost): List<Pair<ThreadAction, String>> =
    post.actions.map { action -> action to stringResource(labelOf(action)) }

private fun labelOf(action: ThreadAction) =
    when (action) {
        ThreadAction.Watch -> Res.string.thread_watch
        ThreadAction.Save -> Res.string.thread_save
        ThreadAction.Hide -> Res.string.thread_hide
        ThreadAction.Collapse -> Res.string.thread_collapse
        ThreadAction.Share -> Res.string.thread_share
        ThreadAction.OpenMedia -> Res.string.thread_open_media
        ThreadAction.CopyLink -> Res.string.thread_copy_link
        ThreadAction.CopyText -> Res.string.thread_copy
        ThreadAction.OpenBrowser -> Res.string.thread_open_browser
    }

private fun intentFor(
    post: ThreadPost,
    action: ThreadAction,
): ThreadIntent =
    if (action == ThreadAction.Collapse) {
        ThreadIntent.SetCollapsed(post.id, collapsed = !post.collapsed)
    } else {
        ThreadIntent.Run(post.id, action)
    }

private fun marker(
    roles: TextRoles,
    step: TypeStep,
    color: Color,
): TextStyle =
    roles.caption.copy(
        color = color,
        fontSize = step.size.sp,
        lineHeight = step.line.sp,
        fontWeight = FontWeight(step.weight),
        letterSpacing = step.tracking.sp,
    )

private const val VISUAL_DEPTH_CAP = 4

private fun ThreadMedia.visual(): MediaVisual =
    MediaVisual(
        width = width,
        height = height,
        kind =
            when (kind) {
                ThreadMediaKind.Still -> MediaKind.Still
                ThreadMediaKind.Gif -> MediaKind.Gif
                ThreadMediaKind.Video -> MediaKind.Video
            },
        spoiler = spoiler,
        description = description,
        model = url,
    )

package com.orbin.ui.immersive

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.orbin.presentation.feed.FeedMedia
import com.orbin.presentation.feed.FeedMediaKind
import com.orbin.presentation.feed.FeedPost
import com.orbin.presentation.feed.immersiveFiles
import com.orbin.presentation.immersive.IMMERSIVE_MIN_SCALE
import com.orbin.presentation.immersive.ImmersiveContent
import com.orbin.presentation.immersive.ImmersiveIntent
import com.orbin.ui.chrome.OrbinIconButton
import com.orbin.ui.chrome.OrbinIcons
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.feed_hide
import com.orbin.ui.resources.feed_open
import com.orbin.ui.resources.feed_save
import com.orbin.ui.resources.feed_unsave
import com.orbin.ui.resources.feed_unwatch
import com.orbin.ui.resources.feed_watch
import com.orbin.ui.resources.immersive_auto_advance
import com.orbin.ui.resources.immersive_auto_advance_off
import com.orbin.ui.resources.immersive_double_speed
import com.orbin.ui.resources.immersive_fast
import com.orbin.ui.resources.immersive_mute
import com.orbin.ui.resources.immersive_next_file
import com.orbin.ui.resources.immersive_next_thread
import com.orbin.ui.resources.immersive_pause
import com.orbin.ui.resources.immersive_previous_file
import com.orbin.ui.resources.immersive_previous_thread
import com.orbin.ui.resources.immersive_resume
import com.orbin.ui.resources.immersive_save_file
import com.orbin.ui.resources.immersive_share
import com.orbin.ui.resources.immersive_unmute
import com.orbin.ui.resources.immersive_zoom_in
import com.orbin.ui.resources.immersive_zoom_out
import com.orbin.ui.resources.ui_close
import com.orbin.ui.resources.ui_replies
import com.orbin.ui.text.isolateLtr
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.LocalTextRoles
import com.orbin.ui.theme.touchTarget
import com.orbin.ui.tokens.OrbinMetrics
import com.orbin.ui.tokens.accentGradient
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

object ImmersiveTags {
    const val COLUMN = "immersive-column"
    const val PAGE = "immersive-page"
    const val PROGRESS = "immersive-progress"
    const val OVERLAY = "immersive-overlay"
    const val CLOSE = "immersive-close"
    const val MENU = "immersive-menu"
    const val REPLIES = "immersive-replies"
    const val TEXT = "immersive-text"
    const val PLAY = "immersive-play"
    const val PLAYING = "immersive-playing"
    const val FAST = "immersive-fast"
    const val SPOILER = "immersive-spoiler"
    const val SPOILER_ICON = "immersive-spoiler-icon"

    fun segment(index: Int) = "immersive-segment-$index"

    fun action(name: String) = "immersive-action-$name"
}

@Composable
internal fun ImmersiveClose(onIntent: (ImmersiveIntent) -> Unit) {
    val scheme = LocalScheme.current
    OrbinIconButton(
        icon = OrbinIcons.Clear,
        label = stringResource(Res.string.ui_close),
        onClick = { onIntent(ImmersiveIntent.Close) },
        modifier =
            Modifier
                .testTag(ImmersiveTags.CLOSE)
                .clip(CircleShape)
                .background(scheme.scrim),
        tint = scheme.onMedia,
    )
}

@Composable
internal fun ImmersiveProgress(
    count: Int,
    index: Int,
) {
    if (count < 2) return
    val scheme = LocalScheme.current
    Row(
        Modifier
            .testTag(ImmersiveTags.PROGRESS)
            .fillMaxWidth()
            .padding(horizontal = OrbinMetrics.SCREEN.dp, vertical = OrbinMetrics.TIGHT.dp),
        horizontalArrangement = Arrangement.spacedBy(OrbinMetrics.EDGE.dp),
    ) {
        for (at in 0 until count) {
            val brush =
                when {
                    at == index -> accentGradient(scheme)
                    at < index -> SolidColor(scheme.onMedia)
                    else -> SolidColor(scheme.onMedia.copy(alpha = OrbinMetrics.DISABLED_ROW_ALPHA))
                }
            Box(
                Modifier
                    .testTag(ImmersiveTags.segment(at))
                    .weight(1f)
                    .height(OrbinMetrics.TAB_INDICATOR.dp)
                    .background(brush),
            )
        }
    }
}

@Composable
internal fun ImmersiveOverlay(
    content: ImmersiveContent,
    onIntent: (ImmersiveIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val post = content.post ?: return
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    Column(
        modifier
            .testTag(ImmersiveTags.OVERLAY)
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(scheme.scrimClear, scheme.badge)))
            .verticalScroll(rememberScrollState())
            .padding(OrbinMetrics.SCREEN.dp),
        verticalArrangement = Arrangement.spacedBy(OrbinMetrics.TIGHT.dp),
    ) {
        BasicText(
            text = post.title,
            style = roles.title.copy(color = scheme.onMedia),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        BasicText(
            text = post.board.isolateLtr(),
            style = roles.meta.copy(color = scheme.onMedia),
        )
        BasicText(
            text = pluralStringResource(Res.plurals.ui_replies, post.replies, post.replies).isolateLtr(),
            style = roles.meta.copy(color = scheme.onMedia),
        )
        if (content.fast && content.playback.active) {
            BasicText(
                text = stringResource(Res.string.immersive_fast).isolateLtr(),
                modifier = Modifier.testTag(ImmersiveTags.FAST),
                style = roles.caption.copy(color = scheme.onMedia),
            )
        }
        ImmersiveTransport(content, onIntent)
        ImmersiveCommands(post, content.file(), onIntent)
    }
}

@Composable
internal fun immersiveCustomActions(onIntent: (ImmersiveIntent) -> Unit): List<CustomAccessibilityAction> {
    val nextThread = stringResource(Res.string.immersive_next_thread)
    val previousThread = stringResource(Res.string.immersive_previous_thread)
    val nextFile = stringResource(Res.string.immersive_next_file)
    val previousFile = stringResource(Res.string.immersive_previous_file)
    val pause = stringResource(Res.string.immersive_pause)
    return listOf(
        CustomAccessibilityAction(nextThread) {
            onIntent(ImmersiveIntent.NextThread)
            true
        },
        CustomAccessibilityAction(previousThread) {
            onIntent(ImmersiveIntent.PreviousThread)
            true
        },
        CustomAccessibilityAction(nextFile) {
            onIntent(ImmersiveIntent.NextFile)
            true
        },
        CustomAccessibilityAction(previousFile) {
            onIntent(ImmersiveIntent.PreviousFile)
            true
        },
        CustomAccessibilityAction(pause) {
            onIntent(ImmersiveIntent.TogglePause)
            true
        },
    )
}

@Composable
private fun ImmersiveTransport(
    content: ImmersiveContent,
    onIntent: (ImmersiveIntent) -> Unit,
) {
    val file = content.file()
    val several =
        content.post
            ?.immersiveFiles()
            .orEmpty()
            .size > 1
    Column(verticalArrangement = Arrangement.spacedBy(OrbinMetrics.EDGE.dp)) {
        ActionRow {
            TextAction(Res.string.immersive_previous_thread, "previous-thread") {
                onIntent(ImmersiveIntent.PreviousThread)
            }
            TextAction(Res.string.immersive_next_thread, "next-thread") { onIntent(ImmersiveIntent.NextThread) }
        }
        ActionRow {
            if (several) {
                TextAction(Res.string.immersive_previous_file, "previous-file") {
                    onIntent(ImmersiveIntent.PreviousFile)
                }
                TextAction(Res.string.immersive_next_file, "next-file") { onIntent(ImmersiveIntent.NextFile) }
            }
            TextAction(if (content.paused) Res.string.immersive_resume else Res.string.immersive_pause, "pause") {
                onIntent(ImmersiveIntent.TogglePause)
            }
            if (file?.kind == FeedMediaKind.Video) {
                TextAction(if (content.muted) Res.string.immersive_unmute else Res.string.immersive_mute, "mute") {
                    onIntent(ImmersiveIntent.ToggleMute)
                }
                TextAction(Res.string.immersive_double_speed, "fast") {
                    onIntent(if (content.fast) ImmersiveIntent.ReleaseFast else ImmersiveIntent.HoldFast)
                }
            }
            if (file != null && file.kind != FeedMediaKind.Video && !file.spoiler) {
                TextAction(Res.string.immersive_zoom_in, "zoom-in") { onIntent(ImmersiveIntent.ZoomIn) }
                if (content.scale > IMMERSIVE_MIN_SCALE) {
                    TextAction(Res.string.immersive_zoom_out, "zoom-out") { onIntent(ImmersiveIntent.ZoomOut) }
                }
            }
            TextAction(
                if (content.autoAdvance) Res.string.immersive_auto_advance_off else Res.string.immersive_auto_advance,
                "auto",
            ) { onIntent(ImmersiveIntent.ToggleAutoAdvance) }
        }
    }
}

@Composable
private fun ImmersiveCommands(
    post: FeedPost,
    file: FeedMedia?,
    onIntent: (ImmersiveIntent) -> Unit,
) {
    ActionRow {
        TextAction(Res.string.feed_open, "open") { onIntent(ImmersiveIntent.OpenThread) }
        TextAction(if (post.watched) Res.string.feed_unwatch else Res.string.feed_watch, "watch") {
            onIntent(ImmersiveIntent.SetWatched(!post.watched))
        }
        TextAction(if (post.saved) Res.string.feed_unsave else Res.string.feed_save, "save") {
            onIntent(ImmersiveIntent.SetSaved(!post.saved))
        }
        TextAction(Res.string.immersive_share, "share") { onIntent(ImmersiveIntent.Share) }
        TextAction(Res.string.feed_hide, "hide") { onIntent(ImmersiveIntent.Hide) }
        if (file != null) {
            TextAction(Res.string.immersive_save_file, "save-file") { onIntent(ImmersiveIntent.SaveFile) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ActionRow(content: @Composable () -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(OrbinMetrics.EDGE.dp),
        verticalArrangement = Arrangement.spacedBy(OrbinMetrics.EDGE.dp),
    ) { content() }
}

@Composable
private fun TextAction(
    label: StringResource,
    name: String,
    onClick: () -> Unit,
) {
    val scheme = LocalScheme.current
    BasicText(
        text = stringResource(label),
        modifier =
            Modifier
                .testTag(ImmersiveTags.action(name))
                .touchTarget()
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = OrbinMetrics.TIGHT.dp),
        style = LocalTextRoles.current.label.copy(color = scheme.onMedia),
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Clip,
    )
}

private fun ImmersiveContent.file(): FeedMedia? = post?.immersiveFiles()?.getOrNull(fileIndex)

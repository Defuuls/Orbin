package com.orbin.ui.immersive

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.orbin.presentation.feed.FeedPost
import com.orbin.presentation.feed.immersiveFiles
import com.orbin.presentation.immersive.ImmersiveContent
import com.orbin.presentation.immersive.ImmersiveIntent
import com.orbin.presentation.immersive.ImmersivePlayback
import com.orbin.presentation.immersive.horizontalKeyMovesForward
import com.orbin.presentation.immersive.immersiveFrame
import com.orbin.presentation.nav.ShortcutSink
import com.orbin.presentation.state.ScreenState
import com.orbin.ui.keyboard.KeyboardShortcuts
import com.orbin.ui.media.LocalMediaRenderer
import com.orbin.ui.media.MediaRenderer
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.feed_open
import com.orbin.ui.resources.immersive_hide_replies
import com.orbin.ui.resources.immersive_show_replies
import com.orbin.ui.resources.ui_close
import com.orbin.ui.resources.ui_empty_title
import com.orbin.ui.resources.ui_replies
import com.orbin.ui.state.EmptyState
import com.orbin.ui.state.ErrorState
import com.orbin.ui.state.SkeletonState
import com.orbin.ui.text.OrbinUserText
import com.orbin.ui.text.isolateEmbeds
import com.orbin.ui.text.isolateLtr
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.LocalTextRoles
import com.orbin.ui.theme.touchTarget
import com.orbin.ui.tokens.MotionKind
import com.orbin.ui.tokens.OrbinMetrics
import com.orbin.ui.tokens.motionSpec
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

/**
 * Full-screen feed pager. The caller supplies
 * [OrbinTheme](com.orbin.ui.theme.OrbinTheme) with `immersive = true`, so the ground is
 * black in every appearance. [player] is invoked only while the playback contract is active.
 * The default draws no decoder.
 */
@Composable
fun ImmersiveScreen(
    state: ScreenState<ImmersiveContent>,
    onIntent: (ImmersiveIntent) -> Unit,
    modifier: Modifier = Modifier,
    renderer: MediaRenderer = LocalMediaRenderer.current,
    player: @Composable (ImmersivePlayback) -> Unit = {},
) {
    val intent = rememberUpdatedState(onIntent)
    val sink =
        remember {
            ShortcutSink(
                onMove = { forward, _ ->
                    intent.value(if (forward) ImmersiveIntent.NextThread else ImmersiveIntent.PreviousThread)
                },
                onBack = { intent.value(ImmersiveIntent.Close) },
            )
        }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    KeyboardShortcuts(onShortcut = sink::perform, modifier = modifier.fillMaxSize().fileKeys(rtl, onIntent)) {
        when (state) {
            ScreenState.Loading -> SkeletonState(Modifier.fillMaxSize())
            is ScreenState.Empty ->
                EmptyState(
                    stringResource(Res.string.ui_empty_title),
                    state.reason.text(),
                    Modifier.padding(OrbinMetrics.SECTION.dp),
                )
            is ScreenState.Failed ->
                ErrorState(
                    message = state.error.detail.text(),
                    onRetry = { onIntent(ImmersiveIntent.Close) },
                    modifier = Modifier.fillMaxSize(),
                )
            is ScreenState.Content -> ImmersiveLoaded(state.data, onIntent, renderer, player, Modifier.fillMaxSize())
        }
    }
}

@Composable
private fun ImmersiveLoaded(
    content: ImmersiveContent,
    onIntent: (ImmersiveIntent) -> Unit,
    renderer: MediaRenderer,
    player: @Composable (ImmersivePlayback) -> Unit,
    modifier: Modifier,
) {
    val scheme = LocalScheme.current
    val actions = immersiveCustomActions(onIntent)
    val dwell = content.storyDwellMs
    LaunchedEffect(content.index, content.fileIndex, dwell) {
        if (dwell == null) return@LaunchedEffect
        delay(dwell)
        onIntent(ImmersiveIntent.AdvanceStory)
    }
    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .background(scheme.ground)
            .semantics { customActions = actions },
    ) {
        val frame = immersiveFrame(maxWidth.value.roundToInt(), maxHeight.value.roundToInt())
        LaunchedEffect(frame.panel) { onIntent(ImmersiveIntent.SetReplies(frame.panel)) }
        Box(
            Modifier
                .offset(x = frame.columnStartDp.dp)
                .width(frame.columnWidthDp.dp)
                .fillMaxHeight()
                .testTag(ImmersiveTags.COLUMN)
                .background(scheme.ground),
        ) {
            ImmersivePager(content, onIntent, renderer, player, Modifier.fillMaxSize())
            Column(Modifier.align(Alignment.TopStart).fillMaxWidth()) {
                ImmersiveClose(onIntent)
                val count = content.post?.immersiveFiles()?.size ?: 0
                ImmersiveProgress(count, content.fileIndex)
            }
            val fade = motionSpec<Float>(MotionKind.Standard, content.reduceMotion)
            AnimatedVisibility(
                visible = content.overlayVisible,
                modifier = Modifier.align(Alignment.BottomCenter),
                enter = fadeIn(fade),
                exit = fadeOut(fade),
            ) {
                ImmersiveOverlay(content, onIntent)
            }
            if (content.menuOpen) {
                ImmersiveMenu(onIntent, Modifier.align(Alignment.BottomCenter))
            }
        }
        val post = content.post
        if (frame.panel && post != null) {
            ReplyPanel(
                post = post,
                open = content.repliesOpen,
                onIntent = onIntent,
                modifier =
                    Modifier
                        .offset(x = frame.panelStartDp.dp)
                        .width(frame.panelWidthDp.dp)
                        .fillMaxHeight(),
            )
        }
    }
}

@Composable
private fun ImmersiveMenu(
    onIntent: (ImmersiveIntent) -> Unit,
    modifier: Modifier,
) {
    val scheme = LocalScheme.current
    Box(
        modifier
            .testTag(ImmersiveTags.MENU)
            .fillMaxWidth()
            .background(scheme.raised)
            .clickable { onIntent(ImmersiveIntent.DismissMenu) }
            .padding(OrbinMetrics.SCREEN.dp),
    ) {
        BasicText(
            text = stringResource(Res.string.ui_close),
            style = LocalTextRoles.current.label.copy(color = scheme.text),
        )
    }
}

@Composable
private fun ReplyPanel(
    post: FeedPost,
    open: Boolean,
    onIntent: (ImmersiveIntent) -> Unit,
    modifier: Modifier,
) {
    val scheme = LocalScheme.current
    Column(
        modifier
            .testTag(ImmersiveTags.REPLIES)
            .background(scheme.raised)
            .padding(OrbinMetrics.SCREEN.dp),
    ) {
        BasicText(
            text = stringResource(if (open) Res.string.immersive_hide_replies else Res.string.immersive_show_replies),
            modifier =
                Modifier
                    .touchTarget()
                    .clickable(role = Role.Button) { onIntent(ImmersiveIntent.SetReplies(!open)) },
            style = LocalTextRoles.current.label.copy(color = scheme.text),
        )
        if (!open) return@Column
        OrbinUserText(text = post.title, style = LocalTextRoles.current.title)
        BasicText(
            text = pluralStringResource(Res.plurals.ui_replies, post.replies, post.replies).isolateLtr(),
            style = LocalTextRoles.current.meta.copy(color = scheme.muted),
        )
        if (post.body.isNotBlank()) OrbinUserText(text = post.body.isolateEmbeds())
        post.previews.forEach { line ->
            OrbinUserText(text = line.isolateEmbeds(), style = LocalTextRoles.current.meta, color = scheme.muted)
        }
        BasicText(
            text = stringResource(Res.string.feed_open),
            modifier =
                Modifier
                    .touchTarget()
                    .clickable(role = Role.Button) { onIntent(ImmersiveIntent.OpenThread) },
            style = LocalTextRoles.current.label.copy(color = scheme.accentText),
        )
    }
}

private fun Modifier.fileKeys(
    rtl: Boolean,
    onIntent: (ImmersiveIntent) -> Unit,
): Modifier =
    onPreviewKeyEvent { event ->
        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
        when (event.key) {
            Key.DirectionLeft -> {
                onIntent(fileKey(horizontalKeyMovesForward(keyRight = false, rtl = rtl)))
                true
            }
            Key.DirectionRight -> {
                onIntent(fileKey(horizontalKeyMovesForward(keyRight = true, rtl = rtl)))
                true
            }
            else -> false
        }
    }.onKeyEvent { event ->
        if (event.type != KeyEventType.KeyDown || event.key != Key.Spacebar) return@onKeyEvent false
        onIntent(ImmersiveIntent.TogglePause)
        true
    }

private fun fileKey(forward: Boolean): ImmersiveIntent =
    if (forward) ImmersiveIntent.NextFile else ImmersiveIntent.PreviousFile

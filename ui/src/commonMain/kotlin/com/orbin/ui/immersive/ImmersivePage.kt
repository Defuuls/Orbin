package com.orbin.ui.immersive

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.orbin.presentation.feed.FeedMedia
import com.orbin.presentation.feed.FeedMediaKind
import com.orbin.presentation.feed.FeedPost
import com.orbin.presentation.immersive.ImmersiveContent
import com.orbin.presentation.immersive.ImmersiveIntent
import com.orbin.presentation.immersive.ImmersivePlayback
import com.orbin.ui.chrome.OrbinBadge
import com.orbin.ui.chrome.OrbinIcons
import com.orbin.ui.media.MediaKind
import com.orbin.ui.media.MediaRenderer
import com.orbin.ui.media.MediaTags
import com.orbin.ui.media.MediaVisual
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.immersive_play_video
import com.orbin.ui.resources.ui_gif
import com.orbin.ui.resources.ui_spoiler_reveal
import com.orbin.ui.text.OrbinUserText
import com.orbin.ui.text.isolateEmbeds
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.LocalTextRoles
import com.orbin.ui.theme.touchTarget
import com.orbin.ui.tokens.OrbinMetrics
import com.orbin.ui.tokens.UiScheme
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ImmersivePage(
    post: FeedPost,
    file: FeedMedia?,
    content: ImmersiveContent,
    onIntent: (ImmersiveIntent) -> Unit,
    renderer: MediaRenderer,
    player: @Composable (ImmersivePlayback) -> Unit,
    modifier: Modifier = Modifier,
) {
    val current = post.id == content.post?.id
    Box(
        modifier
            .fillMaxSize()
            .testTag(ImmersiveTags.PAGE)
            .combinedClickable(
                onClick = { onIntent(ImmersiveIntent.ToggleOverlay) },
                onLongClick = { onIntent(ImmersiveIntent.OpenMenu) },
            ),
    ) {
        when {
            file == null -> ImmersiveText(post, Modifier.fillMaxSize())
            file.spoiler && file.id !in content.revealed ->
                ImmersiveCover(file.id, onIntent, Modifier.fillMaxSize())
            else ->
                ImmersiveStill(
                    post = post,
                    file = file,
                    content = content,
                    current = current,
                    onIntent = onIntent,
                    renderer = renderer,
                    player = player,
                )
        }
    }
}

@Composable
private fun ImmersiveText(
    post: FeedPost,
    modifier: Modifier,
) {
    val scheme = LocalScheme.current
    Column(
        modifier
            .padding(
                start = OrbinMetrics.SCREEN.dp,
                end = OrbinMetrics.SCREEN.dp,
                bottom = OrbinMetrics.SCREEN.dp,
                top = immersiveCardTopClearance(OrbinMetrics.ICON_BUTTON, OrbinMetrics.TIGHT).dp,
            ).testTag(ImmersiveTags.TEXT),
        verticalArrangement = Arrangement.spacedBy(OrbinMetrics.INSET.dp),
    ) {
        OrbinUserText(text = post.title, style = LocalTextRoles.current.header, color = scheme.onMedia)
        if (post.body.isNotBlank()) {
            OrbinUserText(text = post.body.isolateEmbeds(), color = scheme.onMedia)
        }
    }
}

@Composable
private fun ImmersiveCover(
    fileId: String,
    onIntent: (ImmersiveIntent) -> Unit,
    modifier: Modifier,
) {
    val scheme = LocalScheme.current
    val reveal = stringResource(Res.string.ui_spoiler_reveal)
    Box(
        modifier
            .testTag(ImmersiveTags.SPOILER)
            .background(scheme.placeholder),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Image(
                imageVector = OrbinIcons.EyeOff,
                contentDescription = null,
                modifier = Modifier.size(OrbinMetrics.ICON_DEFAULT.dp).testTag(ImmersiveTags.SPOILER_ICON),
                colorFilter = ColorFilter.tint(immersiveSpoilerIconTint(scheme)),
            )
            BasicText(
                text = reveal,
                modifier =
                    Modifier
                        .touchTarget()
                        .clickable(role = Role.Button, onClick = { onIntent(ImmersiveIntent.Reveal(fileId)) })
                        .padding(OrbinMetrics.TIGHT.dp),
                style = LocalTextRoles.current.label.copy(color = scheme.text),
            )
        }
    }
}

@Composable
private fun ImmersiveStill(
    post: FeedPost,
    file: FeedMedia,
    content: ImmersiveContent,
    current: Boolean,
    onIntent: (ImmersiveIntent) -> Unit,
    renderer: MediaRenderer,
    player: @Composable (ImmersivePlayback) -> Unit,
) {
    val zoom = current && file.kind != FeedMediaKind.Video
    Box(
        Modifier
            .fillMaxSize()
            .immersivePinch(enabled = zoom) { onIntent(ImmersiveIntent.SetScale(it)) }
            .graphicsLayer {
                if (zoom) {
                    scaleX = content.scale
                    scaleY = content.scale
                }
            },
    ) {
        if (content.showsMedia(post.id, file.id)) {
            Box(Modifier.fillMaxSize().testTag(MediaTags.REQUEST)) {
                renderer.Render(file.toVisual(), ContentScale.Fit)
            }
        }
        if (file.kind == FeedMediaKind.Gif) {
            OrbinBadge(
                stringResource(Res.string.ui_gif),
                Modifier.align(Alignment.TopEnd).padding(OrbinMetrics.EDGE.dp),
            )
        }
        if (file.kind == FeedMediaKind.Video) {
            PlayBadge(content, onIntent, Modifier.align(Alignment.Center))
            if (current && content.playback.active) {
                Box(Modifier.fillMaxSize().testTag(ImmersiveTags.PLAYING)) { player(content.playback) }
            }
        }
    }
}

@Composable
private fun PlayBadge(
    content: ImmersiveContent,
    onIntent: (ImmersiveIntent) -> Unit,
    modifier: Modifier,
) {
    val scheme = LocalScheme.current
    val name = stringResource(Res.string.immersive_play_video)
    Box(
        modifier
            .testTag(ImmersiveTags.PLAY)
            .touchTarget()
            .clip(CircleShape)
            .background(scheme.scrim)
            .size(OrbinMetrics.VIDEO_PLAY.dp)
            .semantics { contentDescription = name }
            .clickable(role = Role.Button, onClickLabel = name) {
                onIntent(if (content.playback.active) ImmersiveIntent.TogglePause else ImmersiveIntent.OpenPlayer)
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(OrbinMetrics.ICON_DEFAULT.dp)) {
            val path =
                Path().apply {
                    moveTo(0f, 0f)
                    lineTo(size.width, size.height / 2f)
                    lineTo(0f, size.height)
                    close()
                }
            drawPath(path, scheme.onMedia)
        }
    }
}

/** Text and audio-only cards start below the Close control. Audio is not an immersive file. */
internal fun immersiveCardTopClearance(
    closeTarget: Int,
    gap: Int,
): Int = closeTarget + gap

/** The eye on a spoiler cover. [UiScheme.muted] stays visible on the dark placeholder. */
internal fun immersiveSpoilerIconTint(scheme: UiScheme): Color = scheme.muted

private fun FeedMedia.toVisual(): MediaVisual =
    MediaVisual(
        width = width,
        height = height,
        kind =
            when (kind) {
                FeedMediaKind.Still -> MediaKind.Still
                FeedMediaKind.Gif -> MediaKind.Gif
                FeedMediaKind.Video -> MediaKind.Video
            },
        spoiler = false,
        description = description,
        model = if (kind == FeedMediaKind.Video) thumbnailUrl else sourceUrl,
    )

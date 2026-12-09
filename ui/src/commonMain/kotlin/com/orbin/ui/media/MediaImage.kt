package com.orbin.ui.media

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.orbin.ui.chrome.OrbinBadge
import com.orbin.ui.chrome.OrbinIcons
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.ui_gif
import com.orbin.ui.resources.ui_play
import com.orbin.ui.resources.ui_spoiler_action
import com.orbin.ui.resources.ui_spoiler_reveal
import com.orbin.ui.resources.ui_try_again
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.LocalTextRoles
import com.orbin.ui.theme.touchTarget
import com.orbin.ui.tokens.OrbinMetrics
import org.jetbrains.compose.resources.stringResource

/**
 * Sizes its box from [MediaVisual.width] and [MediaVisual.height] before anything loads.
 * A spoiler draws the cover and does not call [renderer] until [revealed] is true.
 */
@Composable
fun MediaImage(
    media: MediaVisual,
    revealed: Boolean,
    onReveal: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    failed: Boolean = false,
    onClick: () -> Unit = {},
    cornerRadius: Dp = OrbinMetrics.THUMB_RADIUS.dp,
    contentScale: ContentScale = ContentScale.Crop,
    renderer: MediaRenderer = LocalMediaRenderer.current,
) {
    val scheme = LocalScheme.current
    val shape = RoundedCornerShape(cornerRadius)
    val covered = media.spoiler && !revealed
    val spoilerWording = stringResource(Res.string.ui_spoiler_action)
    val spoilerName = spoilerWording.substringBefore(',').trim()
    val reveal = stringResource(Res.string.ui_spoiler_reveal)
    val action =
        when {
            covered -> onReveal
            failed -> onRetry
            else -> onClick
        }
    BoxWithConstraints(
        modifier
            .touchTarget()
            .clip(shape)
            .background(scheme.surface)
            .then(
                if (covered) {
                    Modifier.testTag(MediaTags.SPOILER).semantics { contentDescription = spoilerName }
                } else {
                    Modifier
                },
            ).clickable(
                onClickLabel = if (covered) reveal else null,
                role = Role.Button,
                onClick = action,
            ),
    ) {
        val ratio = mediaAspect(media.width, media.height)
        val frame =
            when {
                constraints.hasFixedWidth && constraints.hasFixedHeight -> Modifier.fillMaxSize()
                constraints.hasBoundedWidth -> Modifier.fillMaxWidth().aspectRatio(ratio)
                constraints.hasBoundedHeight ->
                    Modifier.fillMaxHeight().aspectRatio(ratio, matchHeightConstraintsFirst = true)
                else -> Modifier.width(OrbinMetrics.compact.thumbnail.dp).aspectRatio(ratio)
            }
        Box(frame.testTag(MediaTags.FRAME)) {
            when {
                covered -> SpoilerCover()
                failed -> FailedMedia()
                mediaRequestAllowed(media.spoiler, revealed) -> {
                    Box(Modifier.fillMaxSize().testTag(MediaTags.REQUEST)) {
                        renderer.Render(media, contentScale)
                    }
                    MediaKindBadge(
                        media.kind,
                        Modifier.align(Alignment.TopEnd).testTag(MediaTags.KIND),
                    )
                }
            }
        }
    }
}

@Composable
private fun SpoilerCover() {
    val scheme = LocalScheme.current
    Box(
        Modifier
            .fillMaxSize()
            .background(scheme.placeholder),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            imageVector = OrbinIcons.EyeOff,
            contentDescription = null,
            modifier = Modifier.size(OrbinMetrics.ICON.dp),
            colorFilter = ColorFilter.tint(scheme.muted),
        )
    }
}

@Composable
private fun FailedMedia() {
    val scheme = LocalScheme.current
    Box(
        Modifier
            .fillMaxSize()
            .background(scheme.raised)
            .testTag(MediaTags.RETRY),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = stringResource(Res.string.ui_try_again),
            style = LocalTextRoles.current.label.copy(color = scheme.accentText),
        )
    }
}

/** The mark at the thumbnail's end. Still draws nothing. Its measured width includes the inset. */
@Composable
internal fun MediaKindBadge(
    kind: MediaKind,
    modifier: Modifier = Modifier,
) {
    if (kind == MediaKind.Still) return
    val scheme = LocalScheme.current
    val play = stringResource(Res.string.ui_play)
    val gif = stringResource(Res.string.ui_gif)
    if (kind != MediaKind.Video) {
        OrbinBadge(gif, modifier.padding(OrbinMetrics.EDGE.dp))
        return
    }
    Box(
        modifier
            .padding(OrbinMetrics.EDGE.dp)
            .clip(RoundedCornerShape(OrbinMetrics.BADGE_RADIUS.dp))
            .background(scheme.badge)
            .padding(horizontal = OrbinMetrics.TIGHT.dp, vertical = OrbinMetrics.EDGE.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (kind == MediaKind.Video) {
            Canvas(
                Modifier
                    .size(OrbinMetrics.ICON_BADGE.dp)
                    .semantics { contentDescription = play },
            ) {
                val path =
                    Path().apply {
                        moveTo(0f, 0f)
                        lineTo(size.width, size.height * PLAY_MID)
                        lineTo(0f, size.height)
                        close()
                    }
                drawPath(path, scheme.onMedia)
            }
        }
    }
}

private const val PLAY_MID = 0.5f

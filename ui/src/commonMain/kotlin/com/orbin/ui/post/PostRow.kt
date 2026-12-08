package com.orbin.ui.post

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.orbin.ui.media.LocalMediaRenderer
import com.orbin.ui.media.MediaImage
import com.orbin.ui.media.MediaRenderer
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.ui_replies
import com.orbin.ui.resources.ui_saved
import com.orbin.ui.resources.ui_watched
import com.orbin.ui.text.OrbinUserText
import com.orbin.ui.text.isolateLtr
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.LocalTextRoles
import com.orbin.ui.theme.touchTarget
import com.orbin.ui.tokens.OrbinMetrics
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

object PostTags {
    const val ROW = "post-row"
    const val THUMB = "post-thumb"
    const val CARD = "post-card"
}

/** Compact list row. The thumbnail is a fixed square, so the source aspect cannot change it. */
@Composable
fun PostRow(
    post: PostSummary,
    mediaRevealed: Boolean,
    onClick: () -> Unit,
    onRevealMedia: () -> Unit,
    onRetryMedia: () -> Unit,
    modifier: Modifier = Modifier,
    mediaFailed: Boolean = false,
    renderer: MediaRenderer = LocalMediaRenderer.current,
) {
    val scheme = LocalScheme.current
    val density = OrbinMetrics.compact
    Column(
        modifier
            .testTag(PostTags.ROW)
            .fillMaxWidth()
            .touchTarget()
            .heightIn(min = OrbinMetrics.ROW_LIST_MIN.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .background(scheme.ground),
    ) {
        Row(
            Modifier.padding(horizontal = density.paddingX.dp, vertical = density.paddingY.dp),
            verticalAlignment = Alignment.Top,
        ) {
            post.media?.let { media ->
                MediaImage(
                    media = media,
                    revealed = mediaRevealed,
                    onReveal = onRevealMedia,
                    onRetry = onRetryMedia,
                    failed = mediaFailed,
                    onClick = onClick,
                    modifier =
                        Modifier
                            .size(OrbinMetrics.LIST_THUMB_SIZE.dp)
                            .testTag(PostTags.THUMB),
                    cornerRadius = OrbinMetrics.LIST_THUMB_RADIUS.dp,
                    renderer = renderer,
                )
                Box(Modifier.width(density.gap.dp))
            }
            PostCopy(post, Modifier.weight(1f))
        }
        Box(Modifier.fillMaxWidth().height(OrbinMetrics.DIVIDER.dp).background(scheme.hairline))
    }
}

@Composable
internal fun PostCopy(
    post: PostSummary,
    modifier: Modifier = Modifier,
) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(OrbinMetrics.EDGE.dp)) {
        OrbinUserText(
            text = post.title,
            modifier = Modifier.fillMaxWidth(),
            style = roles.title,
            color = scheme.text,
        )
        PostMeta(post, roles.figures.copy(color = scheme.muted))
    }
}

@Composable
private fun PostMeta(
    post: PostSummary,
    style: androidx.compose.ui.text.TextStyle,
) {
    val replies = pluralStringResource(Res.plurals.ui_replies, post.replies, post.replies)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(OrbinMetrics.TIGHT.dp),
        verticalArrangement = Arrangement.spacedBy(OrbinMetrics.EDGE.dp),
    ) {
        BasicText(text = post.board, style = style)
        BasicText(text = replies.isolateLtr(), style = style)
        BasicText(text = post.time.isolateLtr(), style = style)
        if (post.saved) BasicText(text = stringResource(Res.string.ui_saved), style = style)
        if (post.watched) BasicText(text = stringResource(Res.string.ui_watched), style = style)
    }
}

package com.orbin.ui.post

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.orbin.ui.media.LocalMediaRenderer
import com.orbin.ui.media.MediaImage
import com.orbin.ui.media.MediaRenderer
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.touchTarget
import com.orbin.ui.tokens.OrbinMetrics

/** Card form. Uses the card density tokens so the compact row can stay the default. */
@Composable
fun PostCard(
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
    val density = OrbinMetrics.card
    Column(
        modifier
            .testTag(PostTags.CARD)
            .fillMaxWidth()
            .touchTarget()
            .clip(RoundedCornerShape(OrbinMetrics.CARD_RADIUS.dp))
            .background(scheme.raised)
            .clickable(role = Role.Button, onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(density.gap.dp),
    ) {
        post.media?.let { media ->
            MediaImage(
                media = media,
                revealed = mediaRevealed,
                onReveal = onRevealMedia,
                onRetry = onRetryMedia,
                failed = mediaFailed,
                onClick = onClick,
                modifier = Modifier.fillMaxWidth(),
                renderer = renderer,
            )
        }
        PostCopy(post, Modifier.padding(density.cardPadding.dp))
    }
}

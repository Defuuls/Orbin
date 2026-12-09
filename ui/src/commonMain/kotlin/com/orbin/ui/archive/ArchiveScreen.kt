package com.orbin.ui.archive

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.orbin.presentation.archive.ArchiveFailure
import com.orbin.presentation.archive.ArchiveIntent
import com.orbin.presentation.archive.ArchivePost
import com.orbin.presentation.archive.ArchiveState
import com.orbin.ui.chrome.BarAction
import com.orbin.ui.chrome.OrbinIcons
import com.orbin.ui.chrome.OrbinTopBar
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.archive_anonymous
import com.orbin.ui.resources.archive_loading
import com.orbin.ui.resources.archive_offer_action
import com.orbin.ui.resources.archive_offer_body
import com.orbin.ui.resources.archive_readonly
import com.orbin.ui.resources.archive_retry
import com.orbin.ui.resources.archive_title
import com.orbin.ui.resources.archive_untitled
import com.orbin.ui.resources.ui_back
import com.orbin.ui.state.SkeletonState
import com.orbin.ui.text.OrbinUserText
import com.orbin.ui.text.isolateEmbeds
import com.orbin.ui.text.isolateLtr
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.LocalTextRoles
import com.orbin.ui.theme.touchTarget
import com.orbin.ui.tokens.OrbinMetrics
import org.jetbrains.compose.resources.stringResource

/**
 * The archived copy of a deleted thread. Stateless. Sentences come from `strings_archives.xml`.
 */
@Composable
fun ArchiveScreen(
    state: ArchiveState,
    onIntent: (ArchiveIntent) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = LocalScheme.current
    val back = stringResource(Res.string.ui_back)
    Column(modifier.fillMaxSize().background(scheme.ground)) {
        OrbinTopBar(
            title = stringResource(Res.string.archive_title),
            back =
                BarAction(
                    icon = OrbinIcons.Back,
                    label = back,
                    onClick = onClose,
                ),
            insets = WindowInsets(0.dp, 0.dp, 0.dp, 0.dp),
        )
        if (state is ArchiveState.Copy) {
            ReadOnlyBanner(state.host)
        }
        when (state) {
            is ArchiveState.Offer -> Offer(state.hostName) { onIntent(ArchiveIntent.LookUp) }
            ArchiveState.Loading -> Loading()
            is ArchiveState.Copy -> Copy(state)
            is ArchiveState.Failed -> Failed(state.failure) { onIntent(ArchiveIntent.Retry) }
        }
    }
}

/** Offer, loading, and failure under the thread's own not-found layout. */
@Composable
fun ArchiveFollowUp(
    state: ArchiveState,
    onIntent: (ArchiveIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth()) {
        when (state) {
            is ArchiveState.Offer -> Offer(state.hostName) { onIntent(ArchiveIntent.LookUp) }
            ArchiveState.Loading -> Loading()
            is ArchiveState.Failed -> Failed(state.failure) { onIntent(ArchiveIntent.Retry) }
            is ArchiveState.Copy -> Unit
        }
    }
}

@Composable
private fun ReadOnlyBanner(host: String) {
    val scheme = LocalScheme.current
    val direction = LocalLayoutDirection.current
    BasicText(
        text = stringResource(Res.string.archive_readonly, host.isolateLtr()),
        modifier =
            Modifier
                .fillMaxWidth()
                .background(scheme.raised)
                .padding(OrbinMetrics.SCREEN.dp),
        style =
            LocalTextRoles.current.body.copy(
                color = scheme.muted,
                textAlign = TextAlign.Start,
                textDirection = if (direction == LayoutDirection.Rtl) TextDirection.Rtl else TextDirection.Ltr,
            ),
    )
}

@Composable
private fun Offer(
    hostName: String,
    onLookUp: () -> Unit,
) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    Column(
        Modifier.fillMaxWidth().padding(OrbinMetrics.SECTION.dp),
        verticalArrangement = Arrangement.spacedBy(OrbinMetrics.SCREEN.dp),
    ) {
        OrbinUserText(
            text = stringResource(Res.string.archive_offer_body, hostName.isolateLtr()).isolateEmbeds(),
            style = roles.body,
            color = scheme.muted,
        )
        ArchiveButton(stringResource(Res.string.archive_offer_action), onLookUp)
    }
}

@Composable
private fun Loading() {
    Column(Modifier.fillMaxWidth()) {
        OrbinUserText(
            text = stringResource(Res.string.archive_loading).isolateEmbeds(),
            modifier = Modifier.padding(OrbinMetrics.SCREEN.dp),
            style = LocalTextRoles.current.body,
            color = LocalScheme.current.muted,
        )
        SkeletonState()
    }
}

@Composable
private fun Copy(state: ArchiveState.Copy) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    val title = state.title.ifBlank { stringResource(Res.string.archive_untitled) }
    LazyColumn(
        Modifier.fillMaxSize().testTag(ArchiveTags.POSTS),
        contentPadding =
            PaddingValues(
                horizontal = OrbinMetrics.SCREEN.dp,
                vertical = OrbinMetrics.TIGHT.dp,
            ),
        verticalArrangement = Arrangement.spacedBy(OrbinMetrics.SCREEN.dp),
    ) {
        item(key = "head", contentType = "head") {
            OrbinUserText(
                text = title.isolateEmbeds(),
                style = roles.header,
                color = scheme.text,
            )
        }
        items(state.posts, key = { it.id }, contentType = { "post" }) { post ->
            PostRow(post)
        }
    }
}

@Composable
private fun PostRow(post: ArchivePost) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    val author = post.author.ifBlank { stringResource(Res.string.archive_anonymous) }
    Column(verticalArrangement = Arrangement.spacedBy(OrbinMetrics.EDGE.dp)) {
        OrbinUserText(
            text = author.isolateEmbeds(),
            style = roles.label,
            color = scheme.muted,
        )
        OrbinUserText(
            text = post.body.isolateEmbeds(),
            style = roles.body,
            color = scheme.text,
        )
    }
}

@Composable
private fun Failed(
    failure: ArchiveFailure,
    onRetry: () -> Unit,
) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    Column(
        Modifier.fillMaxWidth().padding(OrbinMetrics.SECTION.dp).testTag(ArchiveTags.ERROR),
        verticalArrangement = Arrangement.spacedBy(OrbinMetrics.SCREEN.dp),
    ) {
        OrbinUserText(
            text = failure.sentence().isolateEmbeds(),
            style = roles.body,
            color = scheme.text,
        )
        ArchiveButton(stringResource(Res.string.archive_retry), onRetry)
    }
}

@Composable
private fun ArchiveButton(
    label: String,
    onClick: () -> Unit,
) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    Box(
        Modifier
            .touchTarget()
            .heightIn(min = OrbinMetrics.BUTTON_PRIMARY.dp)
            .clip(RoundedCornerShape(OrbinMetrics.CONTROL_RADIUS.dp))
            .background(scheme.accent.fill)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = OrbinMetrics.SCREEN.dp)
            .testTag(ArchiveTags.ACTION),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(text = label, style = roles.label.copy(color = scheme.accent.onFill))
    }
}

object ArchiveTags {
    const val ACTION = "orbin-archive-action"
    const val POSTS = "orbin-archive-posts"
    const val ERROR = "orbin-archive-error"
}

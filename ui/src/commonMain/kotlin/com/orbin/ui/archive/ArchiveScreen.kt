package com.orbin.ui.archive

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.orbin.presentation.archive.ArchiveErrorKind
import com.orbin.presentation.archive.ArchiveFailure
import com.orbin.presentation.archive.ArchiveIntent
import com.orbin.presentation.archive.ArchivePost
import com.orbin.presentation.archive.ArchiveState
import com.orbin.ui.chrome.BarAction
import com.orbin.ui.chrome.OrbinIcons
import com.orbin.ui.chrome.OrbinTopBar
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.archive_anonymous
import com.orbin.ui.resources.archive_error_not_found
import com.orbin.ui.resources.archive_error_offline
import com.orbin.ui.resources.archive_error_parse
import com.orbin.ui.resources.archive_error_rate_limited
import com.orbin.ui.resources.archive_error_rate_limited_wait
import com.orbin.ui.resources.archive_error_server
import com.orbin.ui.resources.archive_error_server_code
import com.orbin.ui.resources.archive_error_timeout
import com.orbin.ui.resources.archive_error_unknown
import com.orbin.ui.resources.archive_from
import com.orbin.ui.resources.archive_loading
import com.orbin.ui.resources.archive_offer_action
import com.orbin.ui.resources.archive_offer_body
import com.orbin.ui.resources.archive_offer_title
import com.orbin.ui.resources.archive_retry
import com.orbin.ui.resources.archive_title
import com.orbin.ui.resources.archive_untitled
import com.orbin.ui.resources.ui_back
import com.orbin.ui.state.SkeletonState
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
        when (state) {
            is ArchiveState.Offer -> Offer(state.hostName) { onIntent(ArchiveIntent.LookUp) }
            ArchiveState.Loading -> Loading()
            is ArchiveState.Copy -> Copy(state)
            is ArchiveState.Failed -> Failed(state.failure) { onIntent(ArchiveIntent.Retry) }
        }
    }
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
        BasicText(
            text = stringResource(Res.string.archive_offer_title),
            style = roles.header.copy(color = scheme.text),
        )
        BasicText(
            text = stringResource(Res.string.archive_offer_body, hostName),
            style = roles.body.copy(color = scheme.muted),
        )
        ArchiveButton(stringResource(Res.string.archive_offer_action), onLookUp)
    }
}

@Composable
private fun Loading() {
    Column(Modifier.fillMaxWidth()) {
        BasicText(
            text = stringResource(Res.string.archive_loading),
            modifier = Modifier.padding(horizontal = OrbinMetrics.SCREEN.dp, vertical = OrbinMetrics.TIGHT.dp),
            style = LocalTextRoles.current.body.copy(color = LocalScheme.current.muted),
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
            androidx.compose.foundation.layout.PaddingValues(
                horizontal = OrbinMetrics.SCREEN.dp,
                vertical = OrbinMetrics.TIGHT.dp,
            ),
        verticalArrangement = Arrangement.spacedBy(OrbinMetrics.SCREEN.dp),
    ) {
        item(key = "head", contentType = "head") {
            Column(verticalArrangement = Arrangement.spacedBy(OrbinMetrics.TIGHT.dp)) {
                BasicText(
                    text = stringResource(Res.string.archive_from, state.host),
                    style = roles.label.copy(color = scheme.muted),
                )
                BasicText(text = title, style = roles.header.copy(color = scheme.text))
            }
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
        BasicText(text = author, style = roles.label.copy(color = scheme.muted))
        BasicText(text = post.body, style = roles.body.copy(color = scheme.text))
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
        BasicText(text = failure.sentence(), style = roles.body.copy(color = scheme.text))
        ArchiveButton(stringResource(Res.string.archive_retry), onRetry)
    }
}

@Composable
private fun ArchiveFailure.sentence(): String {
    val seconds = retryAfterSeconds
    val code = statusCode
    return when (kind) {
        ArchiveErrorKind.Offline ->
            stringResource(Res.string.archive_error_offline)
        ArchiveErrorKind.Timeout ->
            stringResource(Res.string.archive_error_timeout)
        ArchiveErrorKind.NotFound ->
            stringResource(Res.string.archive_error_not_found)
        ArchiveErrorKind.RateLimited ->
            if (seconds != null) {
                stringResource(Res.string.archive_error_rate_limited_wait, seconds.toString())
            } else {
                stringResource(Res.string.archive_error_rate_limited)
            }
        ArchiveErrorKind.Server ->
            if (code != null) {
                stringResource(Res.string.archive_error_server_code, code.toString())
            } else {
                stringResource(Res.string.archive_error_server)
            }
        ArchiveErrorKind.Parse ->
            stringResource(Res.string.archive_error_parse)
        ArchiveErrorKind.Unknown ->
            stringResource(Res.string.archive_error_unknown)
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

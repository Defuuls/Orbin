package com.orbin.ui.media

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.orbin.presentation.copy.MessageKey
import com.orbin.presentation.media.PageLoad
import com.orbin.presentation.media.ViewerActions
import com.orbin.presentation.media.ViewerFile
import com.orbin.presentation.media.ViewerIntent
import com.orbin.presentation.media.ViewerKind
import com.orbin.presentation.media.ViewerLoad
import com.orbin.presentation.media.opensExistingPlayer
import com.orbin.presentation.media.viewerDrawsStill
import com.orbin.presentation.media.viewerZoomable
import com.orbin.ui.chrome.OrbinIcons
import com.orbin.ui.keyboard.keyboardFocusRing
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.ui_error_body
import com.orbin.ui.resources.ui_loading
import com.orbin.ui.resources.ui_spoiler_reveal
import com.orbin.ui.resources.ui_try_again
import com.orbin.ui.resources.viewer_play_video
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.LocalTextRoles
import com.orbin.ui.theme.touchTarget
import com.orbin.ui.tokens.OrbinMetrics
import org.jetbrains.compose.resources.stringResource

class ViewerFrames(
    val content: @Composable (ViewerFile, Int, () -> Unit, (Boolean) -> Unit) -> Unit,
) {
    @Composable
    fun Frame(
        file: ViewerFile,
        attempt: Int,
        onReady: () -> Unit,
        onFailed: (Boolean) -> Unit,
    ) = content(file, attempt, onReady, onFailed)
}

val LocalViewerFrames = staticCompositionLocalOf { CoilViewerFrames }

private val CoilViewerFrames =
    ViewerFrames { file, attempt, onReady, onFailed ->
        val loader = LocalCoilImageLoader.current
        key(file.key, attempt) {
            if (loader == null) {
                AsyncImage(
                    model = file.still,
                    contentDescription = file.name,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit,
                    onSuccess = { onReady() },
                    onError = { error -> onFailed(error.result.throwable.viewerNetworkFailure()) },
                )
            } else {
                AsyncImage(
                    model = file.still,
                    contentDescription = file.name,
                    imageLoader = loader,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit,
                    onSuccess = { onReady() },
                    onError = { error -> onFailed(error.result.throwable.viewerNetworkFailure()) },
                )
            }
        }
    }

@Composable
internal fun ViewerPage(
    file: ViewerFile,
    load: PageLoad,
    covered: Boolean,
    scale: Float,
    requestBytes: Boolean,
    focused: MutableList<String>,
    actions: ViewerActions,
    onIntent: (ViewerIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val ready = load.phase == ViewerLoad.Ready
    val zoomable = viewerZoomable(file.kind) && !covered && ready
    val drawsStill = viewerDrawsStill(file)
    if (!drawsStill && !ready) {
        LaunchedEffect(file.key) { onIntent(ViewerIntent.LoadReady(file.key)) }
    }
    val transform =
        rememberTransformableState { _, zoomChange, _, _ ->
            if (zoomable) onIntent(ViewerIntent.Pinch(zoomChange))
        }
    Box(modifier.fillMaxSize()) {
        when {
            covered -> ViewerSpoiler(file, focused, onIntent)
            load.phase == ViewerLoad.Failed -> ViewerFailure(file, load.network, focused, actions, onIntent)
            else -> {
                if ((ready || requestBytes) && drawsStill) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                            }.transformable(state = transform)
                            .pointerInput(file.key, zoomable) {
                                detectTapGestures(
                                    onDoubleTap = { if (zoomable) onIntent(ViewerIntent.ToggleZoom) },
                                    onTap = { onIntent(ViewerIntent.ToggleChrome) },
                                )
                            },
                    ) {
                        LocalViewerFrames.current.Frame(
                            file = file,
                            attempt = load.failures,
                            onReady = { onIntent(ViewerIntent.LoadReady(file.key)) },
                            onFailed = { network ->
                                // A player page's still is only a preview: when it fails, the
                                // page is still ready so Play stays reachable.
                                if (opensExistingPlayer(file.kind)) {
                                    onIntent(ViewerIntent.LoadReady(file.key))
                                } else {
                                    onIntent(ViewerIntent.LoadFailed(file.key, network))
                                }
                            },
                        )
                    }
                }
                if (!ready) {
                    ViewerLoading(onIntent)
                } else {
                    if (file.kind == ViewerKind.Gif) {
                        MediaKindBadge(
                            MediaKind.Gif,
                            Modifier.align(Alignment.TopEnd).padding(OrbinMetrics.EDGE.dp),
                        )
                    }
                    if (opensExistingPlayer(file.kind)) {
                        ViewerPlayBadge(onClick = { actions.onPlay(file) }, modifier = Modifier.align(Alignment.Center))
                    }
                }
            }
        }
    }
}

@Composable
private fun ViewerSpoiler(
    file: ViewerFile,
    focused: MutableList<String>,
    onIntent: (ViewerIntent) -> Unit,
) {
    val scheme = LocalScheme.current
    val reveal = stringResource(Res.string.ui_spoiler_reveal)
    val held = ViewerTags.REVEAL in focused
    Box(
        Modifier
            .fillMaxSize()
            .background(scheme.placeholder)
            .pointerInput(file.key) {
                detectTapGestures(onTap = { onIntent(ViewerIntent.ToggleChrome) })
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(OrbinMetrics.TIGHT.dp),
        ) {
            Image(
                imageVector = OrbinIcons.EyeOff,
                contentDescription = null,
                modifier = Modifier.size(OrbinMetrics.ICON_DEFAULT.dp),
                colorFilter = ColorFilter.tint(scheme.muted),
            )
            Box(
                Modifier
                    .testTag(ViewerTags.REVEAL)
                    .touchTarget()
                    .onFocusChanged { change -> trackFocus(focused, ViewerTags.REVEAL, change.isFocused) }
                    .keyboardFocusRing(held)
                    .clip(RoundedCornerShape(OrbinMetrics.CONTROL_RADIUS.dp))
                    .semantics { contentDescription = reveal }
                    .clickable(role = Role.Button) { onIntent(ViewerIntent.Reveal(file.key)) },
                contentAlignment = Alignment.Center,
            ) {
                BasicText(text = reveal, style = LocalTextRoles.current.label.copy(color = scheme.onMedia))
            }
        }
    }
}

@Composable
internal fun ViewerLoading(onIntent: (ViewerIntent) -> Unit) {
    val scheme = LocalScheme.current
    val loading = stringResource(Res.string.ui_loading)
    Box(
        Modifier
            .fillMaxSize()
            .pointerInput(Unit) { detectTapGestures(onTap = { onIntent(ViewerIntent.ToggleChrome) }) },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            Modifier
                .size(OrbinMetrics.ICON_DEFAULT.dp)
                .testTag(ViewerTags.LOADING)
                .semantics { contentDescription = loading },
        ) {
            drawArc(
                color = scheme.onMedia,
                startAngle = 0f,
                sweepAngle = LOADING_SWEEP,
                useCenter = false,
                style = Stroke(width = OrbinMetrics.REPLY_RAIL.dp.toPx()),
            )
        }
    }
}

@Composable
internal fun ViewerFailure(
    file: ViewerFile,
    network: Boolean,
    focused: MutableList<String>,
    actions: ViewerActions,
    onIntent: (ViewerIntent) -> Unit,
) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    val body = stringResource(Res.string.ui_error_body)
    val hint = if (network) MessageKey.ERROR_NETWORK_DNS_HINT.text() else null
    val retry = stringResource(Res.string.ui_try_again)
    val held = ViewerTags.RETRY in focused
    Column(
        Modifier
            .fillMaxSize()
            .pointerInput(file.key) { detectTapGestures(onTap = { onIntent(ViewerIntent.ToggleChrome) }) }
            .padding(OrbinMetrics.SCREEN.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(OrbinMetrics.SCREEN.dp, Alignment.CenterVertically),
    ) {
        BasicText(
            text = listOfNotNull(body, hint).joinToString("\n"),
            modifier = Modifier.widthIn(max = OrbinMetrics.SHEET_CONTENT_MAX.dp).testTag(ViewerTags.FAILURE),
            style = roles.body.copy(color = scheme.onMedia, textAlign = TextAlign.Center),
        )
        Box(
            Modifier
                .testTag(ViewerTags.RETRY)
                .touchTarget()
                .heightIn(min = OrbinMetrics.BUTTON_PRIMARY.dp)
                .onFocusChanged { change -> trackFocus(focused, ViewerTags.RETRY, change.isFocused) }
                .keyboardFocusRing(held)
                .clip(RoundedCornerShape(OrbinMetrics.CONTROL_RADIUS.dp))
                .background(scheme.accent.fill)
                .semantics { contentDescription = retry }
                .clickable(role = Role.Button) {
                    onIntent(ViewerIntent.ManualRetry(file.key))
                    actions.onRetry()
                },
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                text = retry,
                modifier = Modifier.padding(horizontal = OrbinMetrics.SCREEN.dp),
                style = roles.label.copy(color = scheme.accent.onFill),
            )
        }
    }
}

@Composable
private fun ViewerPlayBadge(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = LocalScheme.current
    val label = stringResource(Res.string.viewer_play_video)
    Box(
        modifier
            .size(OrbinMetrics.VIDEO_PLAY.dp)
            .testTag(ViewerTags.PLAY)
            .clip(CircleShape)
            .background(scheme.scrim)
            .semantics { contentDescription = label }
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(OrbinMetrics.ICON_DEFAULT.dp)) {
            val path =
                Path().apply {
                    moveTo(size.width * PLAY_INSET, 0f)
                    lineTo(size.width, size.height / 2f)
                    lineTo(size.width * PLAY_INSET, size.height)
                    close()
                }
            drawPath(path, scheme.onMedia)
        }
    }
}

private fun trackFocus(
    focused: MutableList<String>,
    id: String,
    active: Boolean,
) {
    if (active) {
        if (id !in focused) focused.add(id)
    } else {
        focused.remove(id)
    }
}

private fun Throwable.viewerNetworkFailure(): Boolean {
    var current: Throwable? = this
    while (current != null) {
        val name = current::class.simpleName.orEmpty()
        if (NETWORK_TYPES.any { name.contains(it) }) return true
        current = current.cause
    }
    return false
}

private val NETWORK_TYPES = listOf("UnknownHost", "SocketTimeout", "ConnectException", "IOException", "SSL")

private const val LOADING_SWEEP = 270f
private const val PLAY_INSET = 0.2f

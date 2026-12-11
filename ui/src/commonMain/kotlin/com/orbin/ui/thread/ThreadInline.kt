package com.orbin.ui.thread

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.orbin.presentation.thread.INLINE_VIDEO_MANUAL_FRACTION
import com.orbin.presentation.thread.INLINE_VIDEO_SETTLE_MILLIS
import com.orbin.presentation.thread.InlineCandidate
import com.orbin.presentation.thread.ThreadIntent
import com.orbin.presentation.thread.ThreadMedia
import com.orbin.presentation.thread.ThreadPlayback
import com.orbin.presentation.thread.ThreadPost
import com.orbin.presentation.thread.inlineVideoId
import com.orbin.presentation.thread.playsInline
import com.orbin.presentation.thread.selectInlineVideo
import com.orbin.ui.chrome.OrbinIconButton
import com.orbin.ui.chrome.OrbinIcons
import com.orbin.ui.media.MediaImage
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.thread_fullscreen
import com.orbin.ui.resources.ui_play
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.LocalTextRoles
import com.orbin.ui.tokens.OrbinMetrics
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs

/**
 * The host's player for one inline video. Null means the tile stays a thumbnail and opens the viewer.
 * Android supplies the existing player. iOS leaves this empty until that player can be embedded.
 */
fun interface InlineVideoSurface {
    @Composable
    fun Frame(request: InlineVideoRequest)
}

/** What the host player needs. Mute and play come back so a rebuild keeps the reader's choice. */
class InlineVideoRequest(
    val url: String,
    val playing: Boolean,
    val muted: Boolean,
    val loop: Boolean,
    val onPlaying: (Boolean) -> Unit,
    val onMuted: (Boolean) -> Unit,
)

val LocalInlineVideo = staticCompositionLocalOf<InlineVideoSurface?> { null }

internal val LocalThreadPlayback = staticCompositionLocalOf { ThreadPlayback() }

internal val LocalThreadInline = staticCompositionLocalOf<ThreadInlineState?> { null }

@Composable
internal fun rememberThreadInlineState(): ThreadInlineState = remember { ThreadInlineState() }

/**
 * One election for the thread. Tiles report bounds; only the winner is told it may play,
 * and only after it has held the election long enough that a fling does not build a player per tile.
 */
internal class ThreadInlineState {
    private val candidates = mutableStateMapOf<String, InlineCandidate>()
    private var requested by mutableStateOf<String?>(null)
    private val elected by derivedStateOf { selectInlineVideo(candidates.values, requested) }
    val activeId: String? get() = elected

    fun requestPlay(id: String) {
        requested = id
    }

    fun isRequested(id: String): Boolean = requested == id

    fun update(candidate: InlineCandidate) {
        if (candidates[candidate.id] != candidate) candidates[candidate.id] = candidate
        if (requested == candidate.id && candidate.fraction < INLINE_VIDEO_MANUAL_FRACTION) requested = null
    }

    fun remove(id: String) {
        candidates.remove(id)
        if (requested == id) requested = null
    }
}

@Composable
internal fun ThreadMediaTile(
    post: ThreadPost,
    media: ThreadMedia,
    onIntent: (ThreadIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val surface = LocalInlineVideo.current
    val tagged = modifier.testTag(ThreadTags.media(post.id, media.viewerIndex))
    if (surface == null || !media.playsInline()) {
        PostMediaImage(post, media, onIntent, tagged)
        return
    }
    val inline = LocalThreadInline.current
    if (inline == null) {
        PostMediaImage(post, media, onIntent, tagged)
        return
    }
    InlineVideoTile(post, media, surface, inline, LocalThreadPlayback.current, onIntent, tagged)
}

@Composable
private fun InlineVideoTile(
    post: ThreadPost,
    media: ThreadMedia,
    surface: InlineVideoSurface,
    inline: ThreadInlineState,
    playback: ThreadPlayback,
    onIntent: (ThreadIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val id = inlineVideoId(post.id, media.viewerIndex)
    var started by rememberSaveable(id, playback.autoplay) { mutableStateOf(playback.autoplay) }
    var playing by rememberSaveable(id, playback.autoplay) { mutableStateOf(playback.autoplay) }
    var muted by rememberSaveable(id, playback.startMuted) { mutableStateOf(playback.startMuted) }
    val open = { onIntent(ThreadIntent.OpenMedia(post.id, media.viewerIndex)) }
    InlineVideoFrame(inline, id, modifier) { active ->
        val showPlayer = active && started && playing
        if (showPlayer) {
            Box(Modifier.fillMaxSize().testTag(ThreadTags.PLAYER)) {
                surface.Frame(
                    InlineVideoRequest(
                        url = media.url,
                        playing = true,
                        muted = muted,
                        loop = playback.loop,
                        onPlaying = { playing = it },
                        onMuted = { muted = it },
                    ),
                )
            }
            FullscreenButton(id, open, Modifier.align(Alignment.TopEnd))
        } else {
            PostMediaImage(post, media, onIntent, Modifier.fillMaxSize())
            PlayButton(id, Modifier.align(Alignment.Center)) {
                inline.requestPlay(id)
                started = true
                playing = true
            }
        }
    }
}

@Composable
private fun InlineVideoFrame(
    state: ThreadInlineState,
    id: String,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.(active: Boolean) -> Unit,
) {
    val window = LocalWindowInfo.current.containerSize
    DisposableEffect(state, id) { onDispose { state.remove(id) } }
    val elected by remember(state, id) { derivedStateOf { state.activeId == id } }
    var settled by remember(state, id) { mutableStateOf(false) }
    LaunchedEffect(state, id, elected) {
        if (!elected) {
            settled = false
            return@LaunchedEffect
        }
        if (!state.isRequested(id)) delay(INLINE_VIDEO_SETTLE_MILLIS)
        settled = true
    }
    Box(
        modifier.onGloballyPositioned { coordinates ->
            val bounds = coordinates.boundsInWindow()
            val visibleWidth =
                (bounds.right.coerceAtMost(window.width.toFloat()) - bounds.left.coerceAtLeast(0f)).coerceAtLeast(0f)
            val visibleHeight =
                (bounds.bottom.coerceAtMost(window.height.toFloat()) - bounds.top.coerceAtLeast(0f)).coerceAtLeast(0f)
            val area = coordinates.size.width.toFloat() * coordinates.size.height
            val fraction = if (area > 0f) (visibleWidth * visibleHeight / area).coerceIn(0f, 1f) else 0f
            val distance = abs(bounds.center.y - window.height / 2f)
            state.update(InlineCandidate(id, fraction, distance))
        },
    ) { content(elected && settled) }
}

@Composable
private fun PlayButton(
    id: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val label = stringResource(Res.string.ui_play)
    val scheme = LocalScheme.current
    Box(
        modifier
            .size(OrbinMetrics.ICON_BUTTON.dp)
            .clip(CircleShape)
            .background(scheme.badge)
            .testTag(ThreadTags.play(id))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        BasicText(text = label, style = LocalTextRoles.current.caption.copy(color = scheme.onMedia))
    }
}

@Composable
private fun FullscreenButton(
    id: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OrbinIconButton(
        icon = OrbinIcons.OpenExternal,
        label = stringResource(Res.string.thread_fullscreen),
        onClick = onClick,
        modifier = modifier.padding(OrbinMetrics.EDGE.dp).testTag(ThreadTags.fullscreen(id)),
        tint = LocalScheme.current.onMedia,
    )
}

@Composable
private fun PostMediaImage(
    post: ThreadPost,
    media: ThreadMedia,
    onIntent: (ThreadIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    MediaImage(
        media = media.visual(),
        revealed = !media.spoiler || media.revealed,
        onReveal = { onIntent(ThreadIntent.RevealMedia(post.id, media.viewerIndex)) },
        onRetry = { onIntent(ThreadIntent.RevealMedia(post.id, media.viewerIndex)) },
        onClick = { onIntent(ThreadIntent.OpenMedia(post.id, media.viewerIndex)) },
        modifier = modifier,
        cornerRadius = OrbinMetrics.LIST_THUMB_RADIUS.dp,
    )
}

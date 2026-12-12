package com.orbin.media.image

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BrokenImage
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import co.touchlab.kermit.Logger
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.compose.rememberConstraintsSizeResolver
import coil3.request.ImageRequest
import coil3.size.Precision
import com.orbin.core.model.MediaAttachment
import com.orbin.core.model.MediaType
import com.orbin.media.R
import com.orbin.media.hasHttpStatus
import com.orbin.media.video.InlineLoop
import com.orbin.media.video.canAutoplayInFeed
import com.orbin.network.interceptor.RetryAfter

/**
 * Thin wrapper over Coil's [AsyncImage] with visible failure state and request diagnostics.
 *
 * [placeholderUrl] names a cheaper image to paint underneath while [url] loads. Without it a cell
 * showing a full-resolution source stays blank for the whole fetch, which is a slower first paint
 * than the low-resolution thumbnail it replaced — noticeably so on a poor connection. The
 * placeholder is dropped once the real image succeeds, so nothing is retained behind it.
 */
@Composable
fun OrbinAsyncImage(
    url: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    placeholderUrl: String? = null,
    model: Any? = null,
    filterQuality: FilterQuality = FilterQuality.Medium,
    showRetryOnFailure: Boolean = false,
) {
    val context = LocalPlatformContext.current
    val sizeResolver = rememberConstraintsSizeResolver()
    val distinctPlaceholder = placeholderUrl?.takeUnless { it == url }
    val request =
        model ?: remember(context, url, distinctPlaceholder, sizeResolver) {
            url?.let {
                ImageRequest
                    .Builder(context)
                    .data(it)
                    .size(sizeResolver)
                    .precision(Precision.INEXACT)
                    .apply {
                        if (distinctPlaceholder != null) {
                            placeholderMemoryCacheKey(distinctPlaceholder)
                        }
                    }.build()
            }
        }
    // remember(url) already resets these when the URL changes; no effect needed.
    var loadFailed by remember(request) { mutableStateOf(false) }
    var failureMessage by remember(request) { mutableStateOf<String?>(null) }
    var loaded by remember(request) { mutableStateOf(false) }
    // Bumped by Retry: re-creating the image restarts its load even when the request is unchanged.
    var retryAttempt by remember(request) { mutableIntStateOf(0) }

    Box(modifier = modifier.then(sizeResolver), contentAlignment = Alignment.Center) {
        if (distinctPlaceholder != null && request != null && !loaded) {
            AsyncImage(
                model =
                    remember(context, distinctPlaceholder, sizeResolver) {
                        ImageRequest
                            .Builder(context)
                            .data(distinctPlaceholder)
                            .size(sizeResolver)
                            .precision(Precision.INEXACT)
                            .build()
                    },
                // Described by the image drawn over it; announcing both would duplicate it.
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = contentScale,
                filterQuality = filterQuality,
            )
        }

        val loadingLabel = stringResource(R.string.media_image_loading)
        val unavailableLabel = stringResource(R.string.media_image_unavailable)
        if (request != null) {
            key(retryAttempt) {
                AsyncImage(
                    model = request,
                    // While loading, keep TalkBack from going silent on an empty cell.
                    contentDescription =
                        when {
                            loadFailed -> failureMessage ?: unavailableLabel
                            !loaded && contentDescription.isNullOrBlank() -> loadingLabel
                            !loaded -> "$loadingLabel. $contentDescription"
                            else -> contentDescription
                        },
                    modifier = Modifier.fillMaxSize(),
                    contentScale = contentScale,
                    filterQuality = filterQuality,
                    onSuccess = {
                        loadFailed = false
                        failureMessage = null
                        loaded = true
                    },
                    onError = { state ->
                        val throwable = state.result.throwable
                        Logger.w(tag = TAG) { "Image failed to load (${throwable::class.simpleName})" }
                        loadFailed = true
                        failureMessage = throwable.imageLoadMessage()
                    },
                )
            }
        }

        if (loadFailed) {
            Box(
                modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = ERROR_OVERLAY_ALPHA)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.BrokenImage,
                    contentDescription = failureMessage ?: unavailableLabel,
                    tint = Color.White,
                )
                Column(
                    modifier = Modifier.align(Alignment.BottomCenter).padding(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = failureMessage ?: unavailableLabel,
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall,
                        textAlign = TextAlign.Center,
                    )
                    if (showRetryOnFailure) {
                        TextButton(
                            onClick = {
                                loadFailed = false
                                failureMessage = null
                                retryAttempt++
                            },
                        ) {
                            Text(
                                text = stringResource(R.string.media_retry),
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * A post thumbnail: shows the attachment's thumbnail, a play badge for video/audio, and a
 * blur-style overlay for spoilers. When [onClick] is non-null, tapping invokes it (open full media / gallery / start playback). Omit it so a parent clickable can own the gesture.
 *
 * Sized entirely by [modifier] (defaults to the classic 120dp square) so callers can render it
 * as a fixed size or have it fill its container, e.g. a full-width grid cell.
 */
@Composable
fun MediaThumbnail(
    attachment: MediaAttachment,
    modifier: Modifier = Modifier,
    fullResolution: Boolean = false,
    contentScale: ContentScale = ContentScale.Crop,
    onClick: (() -> Unit)? = null,
    // The one tile in view plays: a GIF animates from its source, a video loops muted in place.
    playing: Boolean = false,
    showPlayBadge: Boolean = true,
    badgeVideo: Boolean = false,
    cornerRadius: androidx.compose.ui.unit.Dp = 8.dp,
) {
    val finalModifier = if (modifier == Modifier) modifier.size(120.dp) else modifier
    var revealed by rememberSaveable(attachment.id, attachment.thumbnailUrl) { mutableStateOf(false) }
    val covered = attachment.isSpoiler && !revealed
    // Provider thumbnails are only ~250px wide, so they look soft in the larger layouts. Those
    // callers pass [fullResolution] to pull the original file instead; AsyncImage sizes the
    // request from the layout constraints, so the bitmap is still downsampled to the cell and
    // memory stays bounded by display size. Small/many-tile layouts keep the cheap thumbnail —
    // fetching full originals for dozens of concurrently-visible tiles costs more in network and
    // decode contention than the extra sharpness is worth.
    val wantsSource =
        (fullResolution && attachment.type == MediaType.IMAGE) ||
            (playing && attachment.type == MediaType.ANIMATED_IMAGE && !attachment.isSpoiler)
    val imageUrl =
        if (wantsSource &&
            attachment.sourceUrl.isNotBlank()
        ) {
            attachment.sourceUrl
        } else {
            attachment.thumbnailUrl
        }
    val loopsInPlace = playing && canAutoplayInFeed(attachment, autoplayEnabled = true)
    var hasStartedLoop by remember(attachment.id, attachment.sourceUrl) { mutableStateOf(false) }
    if (loopsInPlace) hasStartedLoop = true

    Box(
        modifier =
            finalModifier
                .clip(RoundedCornerShape(cornerRadius))
                .then(if (!covered && onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        if (covered) {
            SpoilerOverlay(modifier = Modifier.fillMaxSize().clickable { revealed = true })
        } else {
            OrbinAsyncImage(
                url = imageUrl,
                contentDescription = attachment.originalFileName,
                modifier = Modifier.fillMaxSize(),
                contentScale = contentScale,
                // Only meaningful when imageUrl is the full-resolution source; otherwise it is the
                // same URL and the placeholder is skipped.
                placeholderUrl = attachment.thumbnailUrl,
            )
            if (hasStartedLoop && !attachment.isSpoiler) {
                InlineLoop(
                    url = attachment.sourceUrl,
                    active = loopsInPlace,
                    modifier = Modifier.fillMaxSize(),
                    // Scaled like the thumbnail it plays over, so none of the still image shows.
                    contentScale = contentScale,
                )
            }
        }

        val showVideoBadge = showPlayBadge && !loopsInPlace && (attachment.isPlayable || badgeVideo)
        if (!covered && showVideoBadge) {
            Icon(
                imageVector = Icons.Filled.PlayArrow,
                contentDescription = stringResource(R.string.media_play),
                tint = Color.White,
                modifier =
                    Modifier
                        .background(Color.Black.copy(alpha = 0.5f), RoundedCornerShape(50))
                        .size(36.dp),
            )
        }
    }
}

/**
 * The blackout drawn over a spoilered attachment.
 *
 * Every surface that paints a thumbnail has to draw this, and each one that wrote its own drew it
 * a little differently — one of them at a lighter alpha, and one not at all, which showed the file
 * in the clear. It is one composable now: a surface either draws it or visibly does not.
 */
@Composable
fun SpoilerOverlay(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.fillMaxSize().background(Color.Black.copy(alpha = SPOILER_SCRIM_ALPHA)),
        contentAlignment = Alignment.Center,
    ) {
        // Named in words as well as by the icon: a crossed-out eye alone reads as "hidden", not why.
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = Icons.Filled.VisibilityOff,
                contentDescription = null,
                tint = Color.White,
            )
            Text(
                text = stringResource(R.string.media_spoiler),
                color = Color.White,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

// Opaque enough that shape and colour do not read through it. A spoiler that can be guessed from
// its own blackout has not been hidden.
private const val SPOILER_SCRIM_ALPHA = 0.85f

internal fun Throwable.imageLoadMessage(): String =
    if (hasHttpStatus(RetryAfter.HTTP_TOO_MANY_REQUESTS)) {
        "Image rate limited"
    } else {
        "Image unavailable"
    }

private const val TAG = "OrbinAsyncImage"
private const val ERROR_OVERLAY_ALPHA = 0.62f

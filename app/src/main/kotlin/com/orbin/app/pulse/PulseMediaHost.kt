package com.orbin.app.pulse

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import com.orbin.app.R
import com.orbin.core.model.stream.PostText
import com.orbin.media.image.OrbinAsyncImage
import com.orbin.media.image.ZoomableImage
import com.orbin.media.video.VideoPlayer
import com.orbin.uipulse.PulseMediaLabels
import com.orbin.uipulse.PulseMediaSlots
import com.orbin.uipulse.PulseMediaUi

/**
 * The Android loaders behind Pulse media: the existing Coil pipeline from `:media`, so caching,
 * request throttling and decode limits are the ones the rest of the app already uses. Inline
 * loads only the preview the mapping chose; the viewer loads the full file for the settled page.
 */
internal val PulseAndroidMediaSlots =
    PulseMediaSlots(
        preview = { media, modifier ->
            OrbinAsyncImage(
                url = media.previewUrl,
                contentDescription = null,
                modifier = modifier,
                contentScale = ContentScale.Crop,
            )
        },
        full = { media, active, modifier -> PulseFullMedia(media, active, modifier) },
    )

@Composable
private fun PulseFullMedia(
    media: PulseMediaUi,
    active: Boolean,
    modifier: Modifier,
) {
    val still = media.previewUrl.takeIf { it.isNotBlank() }
    val safeSource = media.sourceUrl.takeIf { PostText.isSafeLink(it) }
    when {
        media.video && active && safeSource != null ->
            VideoPlayer(
                url = safeSource,
                modifier = modifier,
                autoPlay = true,
                active = active,
            )
        media.video ->
            OrbinAsyncImage(
                url = still,
                contentDescription = null,
                modifier = modifier,
                contentScale = ContentScale.Fit,
            )
        else ->
            ZoomableImage(
                url = media.sourceUrl,
                contentDescription = null,
                modifier = modifier,
                placeholderUrl = still,
                active = active,
            )
    }
}

@Composable
internal fun pulseMediaLabels(): PulseMediaLabels {
    val resources = LocalResources.current
    val image = stringResource(R.string.pulse_media_image)
    val video = stringResource(R.string.pulse_media_video)
    val covered = stringResource(R.string.pulse_media_covered)
    val noPreview = stringResource(R.string.pulse_media_no_preview)
    val close = stringResource(R.string.pulse_close)
    return remember(resources, image, video, covered, noPreview, close) {
        PulseMediaLabels(
            image = image,
            video = video,
            covered = covered,
            noPreview = noPreview,
            close = close,
            more = { count -> resources.getQuantityString(R.plurals.pulse_media_more, count, count) },
        )
    }
}

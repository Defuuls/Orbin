package com.orbin.media.image

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.size.Size

private const val MIN_SCALE = 1f
private const val MAX_SCALE = 5f
private const val DOUBLE_TAP_SCALE = 2.5f

/**
 * Where to translate so the tapped point stays under the finger after zooming to
 * [DOUBLE_TAP_SCALE] (the layer scales around its centre).
 */
internal fun doubleTapOffset(
    tap: Offset,
    width: Float,
    height: Float,
): Offset = (Offset(width / 2f, height / 2f) - tap) * (DOUBLE_TAP_SCALE - 1f)

/** Cap decode edge so huge sourceUrl bitmaps cannot allocate full-resolution in the gallery pager. */
private const val GALLERY_MAX_DECODE_DP = 1600

/**
 * A pinch-to-zoom, pan-able image for the gallery. Scale is clamped to [MIN_SCALE]..[MAX_SCALE];
 * panning is only meaningful while zoomed in. Double tap zooms to [DOUBLE_TAP_SCALE] around the
 * tapped point and back out again; double tap and drag zooms with one finger (down in, up out); a
 * long press hands off to [onLongPress]. Pure Compose gestures.
 *
 * Decodes are capped to roughly the display's longer edge (and never above [GALLERY_MAX_DECODE_DP])
 * so off-screen pager neighbours do not pin multi-megapixel bitmaps in memory. Pass
 * [placeholderUrl] (usually the thumbnail) for a progressive first paint. When [active] is false
 * only the cheap placeholder is kept composition-ready.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ZoomableImage(
    url: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    placeholderUrl: String? = null,
    active: Boolean = true,
    onTap: (() -> Unit)? = null,
    onLongPress: (() -> Unit)? = null,
    onDoubleTapSave: (() -> Unit)? = null,
) {
    var scale by remember { mutableFloatStateOf(MIN_SCALE) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    // A page swiped away and back starts unzoomed.
    LaunchedEffect(active) {
        if (!active) {
            scale = MIN_SCALE
            offset = Offset.Zero
        }
    }

    val density = LocalDensity.current
    val windowSize = LocalWindowInfo.current.containerSize
    val transformableState =
        rememberTransformableState { _, zoomChange, panChange, _ ->
            scale = (scale * zoomChange).coerceIn(MIN_SCALE, MAX_SCALE)
            if (scale > MIN_SCALE) {
                val maxX = ((windowSize.width * (scale - 1f)) / 2f).coerceAtLeast(0f)
                val maxY = ((windowSize.height * (scale - 1f)) / 2f).coerceAtLeast(0f)
                val next = offset + panChange
                offset = Offset(next.x.coerceIn(-maxX, maxX), next.y.coerceIn(-maxY, maxY))
            } else {
                offset = Offset.Zero
            }
        }
    val maxEdgePx =
        remember(windowSize, density) {
            val longerPx = maxOf(windowSize.width, windowSize.height)
            val capPx = with(density) { GALLERY_MAX_DECODE_DP.dp.roundToPx() }
            longerPx.coerceAtMost(capPx).coerceAtLeast(1)
        }
    val context = LocalPlatformContext.current
    val fullModel =
        remember(url, maxEdgePx, active) {
            if (!active || url.isNullOrBlank()) {
                null
            } else {
                ImageRequest
                    .Builder(context)
                    .data(url)
                    .size(Size(maxEdgePx, maxEdgePx))
                    .build()
            }
        }

    OrbinAsyncImage(
        url = if (active) url else placeholderUrl,
        model = fullModel,
        contentDescription = contentDescription,
        contentScale = ContentScale.Fit,
        placeholderUrl = placeholderUrl,
        // Gestures sit outside the layer so they read screen positions, not zoomed ones: a
        // one-finger zoom would otherwise chase its own scaling.
        modifier =
            modifier
                .transformable(
                    state = transformableState,
                    canPan = { scale > MIN_SCALE },
                ).pointerInput(onTap, onLongPress, onDoubleTapSave) {
                    // Inside transformable, so a one-finger zoom drag is claimed before it pans.
                    detectTapsAndOneFingerZoom(
                        onTap = onTap,
                        onDoubleTap = { tap ->
                            if (onDoubleTapSave != null) {
                                onDoubleTapSave()
                            } else if (scale > MIN_SCALE) {
                                scale = MIN_SCALE
                                offset = Offset.Zero
                            } else {
                                scale = DOUBLE_TAP_SCALE
                                offset = doubleTapOffset(tap, size.width.toFloat(), size.height.toFloat())
                            }
                        },
                        onLongPress = onLongPress,
                        onZoom = { zoom, anchor ->
                            val next = (scale * zoom).coerceIn(MIN_SCALE, MAX_SCALE)
                            val center = Offset(size.width / 2f, size.height / 2f)
                            val zoomed = next > MIN_SCALE
                            offset = if (zoomed) zoomAroundOffset(offset, anchor, center, next / scale) else Offset.Zero
                            scale = next
                        },
                    )
                }.graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offset.x
                    translationY = offset.y
                },
        showRetryOnFailure = true,
    )
}

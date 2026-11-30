package com.orbin.media.image

import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import coil3.SingletonImageLoader
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap

/** How much of a picture's average color shows through the black behind it. */
private const val TINT_STRENGTH = 0.32f

/** The sample is decoded this small: one average color needs no detail. */
private const val TINT_SAMPLE_PX = 32

/** The dark backdrop for a picture whose average color is [average]. */
fun mediaTint(average: Color): Color = lerp(Color.Black, average.copy(alpha = 1f), TINT_STRENGTH)

/**
 * A dark shade of [url]'s colors to sit behind it full screen, or black while [enabled] is false
 * or the picture has not loaded. [url] should be the thumbnail: it is usually cached already, and it
 * is fetched through the app's image loader and so its client, never a connection of its own.
 */
@Composable
fun rememberMediaTint(
    url: String?,
    enabled: Boolean,
): Color {
    val context = LocalPlatformContext.current
    val target by produceState(Color.Black, url, enabled) {
        value = Color.Black
        if (!enabled || url.isNullOrBlank()) return@produceState
        val request =
            ImageRequest
                .Builder(context)
                .data(url)
                .size(TINT_SAMPLE_PX)
                .allowHardware(false)
                .build()
        val result = SingletonImageLoader.get(context).execute(request) as? SuccessResult ?: return@produceState
        value = mediaTint(averageColor(result.image.toBitmap()))
    }
    val tint by animateColorAsState(target, label = "mediaTint")
    return tint
}

private fun averageColor(bitmap: Bitmap): Color {
    val pixel = Bitmap.createScaledBitmap(bitmap, 1, 1, true)
    val argb = pixel.getPixel(0, 0)
    if (pixel !== bitmap) pixel.recycle()
    return Color(argb)
}

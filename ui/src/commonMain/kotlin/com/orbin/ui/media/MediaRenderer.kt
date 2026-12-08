package com.orbin.ui.media

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import coil3.ImageLoader
import coil3.compose.AsyncImage
import com.orbin.ui.theme.LocalScheme

class MediaRenderer(
    val content: @Composable (MediaVisual, ContentScale) -> Unit,
) {
    @Composable
    fun Render(
        media: MediaVisual,
        scale: ContentScale,
    ) = content(media, scale)
}

val LocalMediaRenderer =
    staticCompositionLocalOf {
        MediaRenderer { _, _ ->
            Box(Modifier.fillMaxSize().background(LocalScheme.current.placeholder))
        }
    }

/** Set by tests and by the host when the app's encrypted-DNS loader should serve bytes. */
val LocalCoilImageLoader = staticCompositionLocalOf<ImageLoader?> { null }

/** Coil 3. A spoiler never composes this until the reader reveals it. Images are centre-cropped. */
val CoilMediaRenderer =
    MediaRenderer { media, scale ->
        val loader = LocalCoilImageLoader.current
        if (loader == null) {
            AsyncImage(
                model = media.model,
                contentDescription = media.description,
                modifier = Modifier.fillMaxSize(),
                contentScale = scale,
            )
        } else {
            AsyncImage(
                model = media.model,
                contentDescription = media.description,
                imageLoader = loader,
                modifier = Modifier.fillMaxSize(),
                contentScale = scale,
            )
        }
    }

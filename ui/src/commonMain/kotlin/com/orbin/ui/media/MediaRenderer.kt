package com.orbin.ui.media

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import com.orbin.ui.theme.LocalScheme

class MediaRenderer(
    val content: @Composable (MediaVisual) -> Unit,
) {
    @Composable
    fun Render(media: MediaVisual) = content(media)
}

val LocalMediaRenderer =
    staticCompositionLocalOf {
        MediaRenderer {
            Box(Modifier.fillMaxSize().background(LocalScheme.current.raised))
        }
    }

/** Coil 3. The host installs an image loader; a spoiler never reaches this until it is revealed. */
val CoilMediaRenderer =
    MediaRenderer { media ->
        AsyncImage(
            model = media.model,
            contentDescription = media.description,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
        )
    }

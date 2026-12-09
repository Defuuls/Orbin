package com.orbin.ui.media

import androidx.compose.runtime.Immutable

@Immutable
data class MediaVisual(
    val width: Int,
    val height: Int,
    val kind: MediaKind,
    val spoiler: Boolean,
    val description: String,
    val model: Any? = null,
)

enum class MediaKind {
    Still,
    Gif,
    Video,
}

/** Covered media does not ask for bytes until the reader reveals it. */
fun mediaRequestAllowed(
    spoiler: Boolean,
    revealed: Boolean,
): Boolean = !spoiler || revealed

/** Reported pixel size, or a square when the post did not include one. */
fun mediaAspect(
    width: Int,
    height: Int,
): Float {
    if (width <= 0 || height <= 0) return 1f
    return width.toFloat() / height.toFloat()
}

object MediaTags {
    const val FRAME = "media-frame"
    const val SPOILER = "media-spoiler"
    const val REQUEST = "media-request"
    const val RETRY = "media-retry"
    const val KIND = "media-kind"
}

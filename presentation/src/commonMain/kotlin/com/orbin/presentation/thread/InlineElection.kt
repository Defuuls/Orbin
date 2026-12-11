package com.orbin.presentation.thread

/**
 * How much of a video is on screen, and how far its center is from the middle of the window.
 * The thread elects one of these. A fling must not start a player for every tile it crosses.
 */
data class InlineCandidate(
    val id: String,
    val fraction: Float,
    val centerDistance: Float,
)

/**
 * The one video that may play.
 *
 * A tile the reader asked to play wins while at least [INLINE_VIDEO_MANUAL_FRACTION] of it is
 * visible. Otherwise the most visible tile wins, and only at [INLINE_VIDEO_AUTOPLAY_FRACTION]
 * or more. Ties break toward the center of the window, then by id, so the choice does not flicker.
 */
fun selectInlineVideo(
    candidates: Collection<InlineCandidate>,
    requestedId: String? = null,
): String? {
    candidates.firstOrNull { it.id == requestedId && it.fraction >= INLINE_VIDEO_MANUAL_FRACTION }?.let { return it.id }
    return candidates
        .filter { it.fraction >= INLINE_VIDEO_AUTOPLAY_FRACTION }
        .sortedWith(
            compareByDescending<InlineCandidate> { it.fraction }
                .thenBy { it.centerDistance }
                .thenBy { it.id },
        ).firstOrNull()
        ?.id
}

/** How long a tile must stay elected before its player is built. Shorter than a glance during a fling. */
const val INLINE_VIDEO_SETTLE_MILLIS = 150L

/** A tap starts a video that is only partly on screen. */
const val INLINE_VIDEO_MANUAL_FRACTION = 0.25f

/** Autoplay waits until most of the video is on screen, so a passing tile does not start. */
const val INLINE_VIDEO_AUTOPLAY_FRACTION = 0.6f

/** Stable id for one file on one post. The same file keeps the same id across a refresh. */
fun inlineVideoId(
    postId: Long,
    viewerIndex: Int,
): String = "$postId:$viewerIndex"

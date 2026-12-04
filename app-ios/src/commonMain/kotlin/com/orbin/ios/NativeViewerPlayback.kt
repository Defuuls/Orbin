package com.orbin.ios

import com.orbin.core.model.MediaType
import com.orbin.core.model.Post
import com.orbin.core.model.isPermanentlyFiltered
import kotlin.math.abs

/*
 * Decisions the native SwiftUI media viewer asks Kotlin for, so the same rules run on iPhone and
 * iPad and are covered by host tests: which player a file gets, where the pager is, when to retry,
 * how autoplay, mute and loop start, and which viewer gesture a drag belongs to.
 */

/** What a file in the viewer is, by its address and the post's own media type. */
enum class NativeViewerMediaKind {
    IMAGE,
    ANIMATED_IMAGE,
    VIDEO,
    WEBM,
    AUDIO,
}

/** The player the viewer uses for a file. */
enum class NativeViewerEngine {
    /** A still image through the app's image loader. */
    IMAGE,

    /** An animated GIF, APNG or WebP, played frame by frame from bytes the app fetched. */
    ANIMATED_IMAGE,

    /** AVPlayer, for MP4, MOV, M4V and audio. */
    SYSTEM_VIDEO,

    /** The WebKit WebM page, on systems whose WebKit decodes WebM (iOS 17.4 and later). */
    WEBM_PAGE,

    /** WebM on an older system: converted to H.264 MP4 by the bundled converter, then AVPlayer. */
    CONVERTED_VIDEO,
}

private val ANIMATED_IMAGE_EXTENSIONS = setOf("gif", "apng")
private val AUDIO_EXTENSIONS = setOf("mp3", "m4a", "aac", "ogg", "opus", "flac", "wav")
private val VIDEO_EXTENSIONS = setOf("mp4", "m4v", "mov")

/** The lower-case extension of [url], without query or fragment, or empty. */
internal fun nativeViewerExtension(url: String): String {
    val path = url.substringBefore('#').substringBefore('?')
    val name = path.substringAfterLast('/')
    return if ('.' in name) name.substringAfterLast('.').lowercase() else ""
}

/**
 * Classifies [url]. [isVideo] and [isAnimated] are the post's own flags when the caller has them;
 * the extension decides otherwise, so a WebM is a WebM even when it is flagged as a video.
 */
fun nativeViewerMediaKind(
    url: String,
    isVideo: Boolean,
    isAnimated: Boolean = false,
): NativeViewerMediaKind {
    val extension = nativeViewerExtension(url)
    return when {
        extension == "webm" -> NativeViewerMediaKind.WEBM
        isVideo || extension in VIDEO_EXTENSIONS -> NativeViewerMediaKind.VIDEO
        isAnimated || extension in ANIMATED_IMAGE_EXTENSIONS -> NativeViewerMediaKind.ANIMATED_IMAGE
        extension in AUDIO_EXTENSIONS -> NativeViewerMediaKind.AUDIO
        else -> NativeViewerMediaKind.IMAGE
    }
}

/** Picks the player for [kind]. [webMPageSupported] is whether this system's WebKit decodes WebM. */
fun nativeViewerEngine(
    kind: NativeViewerMediaKind,
    webMPageSupported: Boolean,
): NativeViewerEngine =
    when (kind) {
        NativeViewerMediaKind.IMAGE -> NativeViewerEngine.IMAGE
        NativeViewerMediaKind.ANIMATED_IMAGE -> NativeViewerEngine.ANIMATED_IMAGE
        NativeViewerMediaKind.VIDEO, NativeViewerMediaKind.AUDIO -> NativeViewerEngine.SYSTEM_VIDEO
        NativeViewerMediaKind.WEBM ->
            if (webMPageSupported) NativeViewerEngine.WEBM_PAGE else NativeViewerEngine.CONVERTED_VIDEO
    }

/** [index] kept inside a pager of [count] pages; 0 for an empty pager. */
fun nativeViewerClampIndex(
    index: Int,
    count: Int,
): Int = if (count <= 0) 0 else index.coerceIn(0, count - 1)

/** The page [delta] steps from [index], or -1 when there is none (the pager does not wrap). */
fun nativeViewerPageStep(
    index: Int,
    delta: Int,
    count: Int,
): Int {
    val target = index + delta
    return if (count <= 0 || target < 0 || target >= count) -1 else target
}

/** Automatic retries after a failed load, before the reader has to tap Retry. */
const val NATIVE_VIEWER_MAX_AUTO_RETRIES = 2

private const val RETRY_FIRST_DELAY_MS = 800L
private const val RETRY_SECOND_DELAY_MS = 2_400L

/**
 * How long to wait before automatic retry number [failedAttempts] (1 for the first failure), or -1
 * when the automatic retries are used up and the viewer shows its Retry button.
 */
fun nativeViewerRetryDelayMillis(failedAttempts: Int): Long =
    when (failedAttempts) {
        1 -> RETRY_FIRST_DELAY_MS
        NATIVE_VIEWER_MAX_AUTO_RETRIES -> RETRY_SECOND_DELAY_MS
        else -> -1L
    }

/** Starts muted when the playback setting says so, or when the reader muted earlier this session. */
fun nativeViewerStartsMuted(
    startMutedSetting: Boolean,
    sessionMuted: Boolean,
): Boolean = startMutedSetting || sessionMuted

/** A video starts playing by itself only when autoplay is on and its spoiler cover is not showing. */
fun nativeViewerAutoplays(
    autoplaySetting: Boolean,
    covered: Boolean,
): Boolean = autoplaySetting && !covered

/** Loops unless the reader turned looping off, or auto-advance moves on when a video ends. */
fun nativeViewerLoops(
    loopSetting: Boolean,
    autoAdvance: Boolean,
): Boolean = loopSetting && !autoAdvance

/** What a one-finger drag in the viewer does. */
enum class NativeViewerDrag {
    NONE,

    /** Moves between files (vertical pager). */
    PAGE,

    /** Moves a zoomed image or video around. */
    PAN,

    /** Scrubs the video on screen (horizontal, on a video page, not zoomed). */
    SCRUB,

    /** Closes the viewer (a downward drag on the first file, not zoomed). */
    CLOSE,
}

private const val DRAG_AXIS_DOMINANCE = 1.25f

/**
 * Classifies a drag by its translation. The pager is vertical, so a horizontal drag on a video is
 * free for scrubbing (on an image it does nothing). A downward drag on the first file has no page
 * before it, so it closes the viewer; elsewhere a vertical drag pages.
 */
@Suppress("LongParameterList")
fun nativeViewerDrag(
    dx: Float,
    dy: Float,
    isVideo: Boolean,
    zoomed: Boolean,
    pageIndex: Int,
): NativeViewerDrag {
    val horizontal = abs(dx) > abs(dy) * DRAG_AXIS_DOMINANCE
    val vertical = abs(dy) > abs(dx) * DRAG_AXIS_DOMINANCE
    return when {
        zoomed -> NativeViewerDrag.PAN
        horizontal && isVideo -> NativeViewerDrag.SCRUB
        horizontal -> NativeViewerDrag.NONE
        vertical && dy > 0f && pageIndex == 0 -> NativeViewerDrag.CLOSE
        vertical -> NativeViewerDrag.PAGE
        else -> NativeViewerDrag.NONE
    }
}

private const val CLOSE_DISTANCE_POINTS = 120f
private const val CLOSE_VELOCITY_POINTS = 900f

/** Whether a close drag has gone far or fast enough to close the viewer. */
fun nativeViewerCloseCommits(
    dy: Float,
    velocityY: Float,
): Boolean = dy > CLOSE_DISTANCE_POINTS || (dy > 0f && velocityY > CLOSE_VELOCITY_POINTS)

private const val SCRUB_FULL_WIDTH_SECONDS = 90.0

/**
 * Where a horizontal scrub of [dx] points across a view [width] points wide lands, starting from
 * [startSeconds]. A full-width drag scrubs the whole clip, or 90 seconds for longer clips.
 */
fun nativeViewerScrubTarget(
    startSeconds: Double,
    dx: Float,
    width: Float,
    durationSeconds: Double,
): Double {
    if (width <= 0f || !durationSeconds.isFinite() || durationSeconds <= 0.0) return startSeconds.coerceAtLeast(0.0)
    val span = minOf(durationSeconds, SCRUB_FULL_WIDTH_SECONDS)
    val target = startSeconds + (dx / width) * span
    return target.coerceIn(0.0, durationSeconds)
}

/** Playback speeds the viewer's menu offers. */
val nativeViewerSpeeds: List<Float> = listOf(0.5f, 1f, 1.25f, 1.5f, 2f)

/** How many speeds [nativeViewerSpeeds] offers; [nativeViewerSpeedAt] reads one, so Swift needs no boxed list. */
fun nativeViewerSpeedCount(): Int = nativeViewerSpeeds.size

/** The speed at [index] in [nativeViewerSpeeds], or 1x when [index] is out of range. */
fun nativeViewerSpeedAt(index: Int): Float = nativeViewerSpeeds.getOrElse(index) { 1f }

/** The speed while the reader holds a finger on a video. */
const val NATIVE_VIEWER_HOLD_SPEED = 2f

/** The playback settings the native viewer opens with, resolved for the thread's board. */
data class NativeViewerOptions(
    val autoplay: Boolean,
    val startMuted: Boolean,
    val loop: Boolean,
    val autoAdvance: Boolean,
    /** Whether this system's WebKit decodes WebM (iOS 17.4 and later). */
    val webMPageSupported: Boolean,
)

/** One file in the native viewer's pager, from any post of the thread. */
data class NativeViewerMediaItem(
    val id: String,
    val postId: Long,
    val url: String,
    /** A [NativeViewerMediaKind] name. */
    val kind: String,
    val isSpoiler: Boolean,
    val fileName: String,
)

/**
 * Every file of [posts] in thread order, all attachments of a post included, minus anything the
 * permanent filter catches. The pager walks this list, so no file in the thread is skipped.
 */
fun nativeViewerThreadMedia(posts: List<Post>): List<NativeViewerMediaItem> =
    posts.flatMap { post ->
        post.attachments
            .filterNot { it.isPermanentlyFiltered() }
            .mapIndexed { index, file ->
                val kind =
                    nativeViewerMediaKind(
                        file.sourceUrl.substringBefore('?').let { url ->
                            if (nativeViewerExtension(url).isEmpty() && file.extension.isNotBlank()) {
                                "$url.${file.extension}"
                            } else {
                                url
                            }
                        },
                        isVideo = file.type == MediaType.VIDEO,
                        isAnimated = file.type == MediaType.ANIMATED_IMAGE,
                    )
                NativeViewerMediaItem(
                    id = "${post.id.value}-$index-${file.sourceUrl}",
                    postId = post.id.value,
                    url = file.sourceUrl,
                    kind = kind.name,
                    isSpoiler = file.isSpoiler,
                    fileName = file.originalFileName,
                )
            }
    }

/**
 * The page to open for a tap on [postId]'s file at [url] ([postId] below 0 when unknown):
 * that post's file, else the first file with the same address, else the first page.
 */
fun nativeViewerStartIndex(
    items: List<NativeViewerMediaItem>,
    postId: Long,
    url: String,
): Int {
    val exact = items.indexOfFirst { postId >= 0 && it.postId == postId && it.url == url }
    if (exact >= 0) return exact
    val sameUrl = items.indexOfFirst { it.url == url }
    return if (sameUrl >= 0) sameUrl else 0
}

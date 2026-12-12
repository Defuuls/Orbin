package com.orbin.presentation.media

import com.orbin.core.model.MediaAttachment
import com.orbin.core.model.MediaType

/** A file the shared viewer can page. [key] is [com.orbin.domain.media.ThreadFile.key] when the host has one. */
data class ViewerFile(
    val key: String,
    val name: String,
    val url: String,
    val still: String,
    val width: Int,
    val height: Int,
    val sizeBytes: Long,
    val kind: ViewerKind,
    val spoiler: Boolean,
    val caption: String = "",
)

enum class ViewerKind { Image, Gif, Video, Audio }

enum class ViewerLoad { Loading, Waiting, Ready, Failed }

data class PageLoad(
    val phase: ViewerLoad = ViewerLoad.Loading,
    val failures: Int = 0,
    val network: Boolean = false,
)

data class ViewerState(
    val index: Int = 0,
    val chrome: Boolean = true,
    val scale: Float = ViewerMetrics.FIT_SCALE,
    val revealed: Set<String> = emptySet(),
    val loads: Map<String, PageLoad> = emptyMap(),
    val menu: Boolean = false,
    val info: Boolean = false,
)

/** Root coordinates of the share control, in pixels. The host maps this onto the system sheet. */
data class ViewerAnchor(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
)

/**
 * What the host does for the viewer. Save goes through SaveToLibrary: private Downloads by default,
 * and the system Photos library only after the reader confirms. Play opens the existing player.
 * Share, copy, and the browser stay with the host because those are system surfaces.
 */
class ViewerActions(
    val allowBrowser: Boolean = true,
    val onClose: () -> Unit = {},
    val onSave: (ViewerFile) -> Unit = {},
    val onShare: (ViewerFile, ViewerAnchor?) -> Unit = { _, _ -> },
    val onCopyLink: (ViewerFile) -> Unit = {},
    val onOpenBrowser: (ViewerFile) -> Unit = {},
    val onPlay: (ViewerFile) -> Unit = {},
    val onRetry: () -> Unit = {},
)

sealed interface ViewerIntent {
    data object ToggleChrome : ViewerIntent

    data class ShowPage(
        val index: Int,
    ) : ViewerIntent

    data class Step(
        val delta: Int,
    ) : ViewerIntent

    data object ZoomIn : ViewerIntent

    data object ZoomOut : ViewerIntent

    data object ToggleZoom : ViewerIntent

    data class Pinch(
        val zoomChange: Float,
    ) : ViewerIntent

    data class Reveal(
        val key: String,
    ) : ViewerIntent

    data class LoadReady(
        val key: String,
    ) : ViewerIntent

    data class LoadFailed(
        val key: String,
        val network: Boolean,
    ) : ViewerIntent

    data class Retry(
        val key: String,
    ) : ViewerIntent

    data class ManualRetry(
        val key: String,
    ) : ViewerIntent

    data object OpenMenu : ViewerIntent

    data object CloseMenu : ViewerIntent

    data object OpenInfo : ViewerIntent

    data object CloseInfo : ViewerIntent
}

/** Distances, scale, and delays that belong to this viewer and not to the shared token table. */
object ViewerMetrics {
    const val DISMISS_DP = 96
    const val FLING_DP_PER_SEC = 900
    const val FIT_SCALE = 1f
    const val DOUBLE_TAP_SCALE = 2f
    const val PINCH_MAX = 8f
    const val ARROW_WINDOW_DP = 700
    const val RETRY_FIRST_MS = 800L
    const val RETRY_SECOND_MS = 2_400L
    const val BYTE = 1024L
}

fun ViewerState.pageLoad(key: String): PageLoad = loads[key] ?: PageLoad()

fun ViewerFile.spoilerCovered(revealed: Set<String>): Boolean = spoiler && key !in revealed

fun viewerZoomable(kind: ViewerKind): Boolean = kind == ViewerKind.Image || kind == ViewerKind.Gif

fun opensExistingPlayer(kind: ViewerKind): Boolean = kind == ViewerKind.Video || kind == ViewerKind.Audio

fun canOfferShare(file: ViewerFile): Boolean = file.url.isNotBlank()

/**
 * The picture the viewer draws for a file. A video or audio source is not a picture, so a file the
 * existing player opens never falls back to it. With no thumbnail, that page draws no picture and
 * still offers Play (see [viewerDrawsStill]). An image with no thumbnail draws its source.
 */
fun viewerStill(
    kind: ViewerKind,
    thumbnailUrl: String,
    sourceUrl: String,
): String = thumbnailUrl.ifBlank { if (opensExistingPlayer(kind)) "" else sourceUrl }

/**
 * Whether a page waits for its picture before it is ready. A page the existing player opens with
 * no still is ready at once, so its Play badge shows instead of a failure.
 */
fun viewerDrawsStill(file: ViewerFile): Boolean = file.still.isNotBlank() || !opensExistingPlayer(file.kind)

fun MediaAttachment.toViewerFile(key: String): ViewerFile {
    val kind =
        when (type) {
            MediaType.ANIMATED_IMAGE -> ViewerKind.Gif
            MediaType.VIDEO -> ViewerKind.Video
            MediaType.AUDIO -> ViewerKind.Audio
            MediaType.IMAGE, MediaType.UNKNOWN -> ViewerKind.Image
        }
    return ViewerFile(
        key = key,
        name = originalFileName.ifBlank { sourceUrl.substringAfterLast('/') },
        url = sourceUrl,
        still = viewerStill(kind, thumbnailUrl, sourceUrl),
        width = width,
        height = height,
        sizeBytes = sizeBytes,
        kind = kind,
        spoiler = isSpoiler,
    )
}

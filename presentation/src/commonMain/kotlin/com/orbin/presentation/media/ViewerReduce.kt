package com.orbin.presentation.media

import kotlin.math.abs

/** One step of viewer state. Paging does not wrap. Reveal is kept across chrome and page changes. */
fun reduceViewer(
    state: ViewerState,
    intent: ViewerIntent,
    files: List<ViewerFile>,
): ViewerState {
    val count = files.size
    return when (intent) {
        ViewerIntent.ToggleChrome -> toggleChrome(state)
        is ViewerIntent.ShowPage -> showPage(state, intent.index, count)
        is ViewerIntent.Step -> showPage(state, steppedIndex(state.index, count, intent.delta), count)
        ViewerIntent.ZoomIn -> zoom(state, files, ViewerMetrics.DOUBLE_TAP_SCALE)
        ViewerIntent.ZoomOut -> zoom(state, files, ViewerMetrics.FIT_SCALE)
        ViewerIntent.ToggleZoom ->
            zoom(state, files, doubleTapScale(state.scale))
        is ViewerIntent.Pinch ->
            zoom(state, files, pinchScale(state.scale, intent.zoomChange))
        is ViewerIntent.Reveal -> state.copy(revealed = state.revealed + intent.key)
        is ViewerIntent.LoadReady -> state.withLoad(intent.key) { it.ready() }
        is ViewerIntent.LoadFailed -> state.withLoad(intent.key) { it.failed(intent.network) }
        is ViewerIntent.Retry -> state.withLoad(intent.key) { it.retrying() }
        is ViewerIntent.ManualRetry -> state.withLoad(intent.key) { PageLoad() }
        ViewerIntent.OpenMenu -> state.copy(menu = true, info = false)
        ViewerIntent.CloseMenu -> state.copy(menu = false)
        ViewerIntent.OpenInfo -> state.copy(menu = false, info = true)
        ViewerIntent.CloseInfo -> state.copy(info = false)
    }
}

fun doubleTapScale(scale: Float): Float =
    if (scale > ViewerMetrics.FIT_SCALE) ViewerMetrics.FIT_SCALE else ViewerMetrics.DOUBLE_TAP_SCALE

fun pinchScale(
    scale: Float,
    zoomChange: Float,
): Float = (scale * zoomChange).coerceIn(ViewerMetrics.FIT_SCALE, ViewerMetrics.PINCH_MAX)

fun pagingEnabled(scale: Float): Boolean = scale <= ViewerMetrics.FIT_SCALE

fun steppedIndex(
    index: Int,
    count: Int,
    delta: Int,
): Int {
    if (count <= 0) return 0
    return (index + delta).coerceIn(0, count - 1)
}

/** Left and Right follow the visual edge. In RTL, Left moves toward the higher index. */
fun horizontalDelta(
    towardLeft: Boolean,
    rtl: Boolean,
): Int =
    when {
        towardLeft && rtl -> 1
        towardLeft -> -1
        rtl -> -1
        else -> 1
    }

fun showArrows(widthDp: Int): Boolean = widthDp >= ViewerMetrics.ARROW_WINDOW_DP

fun dismissCommits(
    distanceDp: Float,
    velocityDpPerSec: Float,
): Boolean = abs(distanceDp) >= ViewerMetrics.DISMISS_DP || abs(velocityDpPerSec) > ViewerMetrics.FLING_DP_PER_SEC

/** Fully opaque at rest, clear at the dismiss distance. */
fun groundAlpha(distanceDp: Float): Float {
    val travel = abs(distanceDp) / ViewerMetrics.DISMISS_DP.toFloat()
    return (1f - travel).coerceIn(0f, 1f)
}

/** Null after the second automatic failure, which is when the retry button is shown. */
fun retryDelayMillis(failures: Int): Long? =
    when (failures) {
        1 -> ViewerMetrics.RETRY_FIRST_MS
        2 -> ViewerMetrics.RETRY_SECOND_MS
        else -> null
    }

fun viewerSizeLabel(bytes: Long): String? {
    if (bytes <= 0L) return null
    val unit = ViewerMetrics.BYTE
    val mega = unit * unit
    return when {
        bytes < unit -> "$bytes B"
        bytes < mega -> "${bytes / unit} KB"
        else -> "${bytes / mega} MB"
    }
}

fun viewerDimensions(
    width: Int,
    height: Int,
): String? = if (width > 0 && height > 0) "$width×$height" else null

private fun toggleChrome(state: ViewerState): ViewerState {
    val show = !state.chrome
    return state.copy(
        chrome = show,
        menu = if (show) state.menu else false,
        info = if (show) state.info else false,
    )
}

private fun showPage(
    state: ViewerState,
    index: Int,
    count: Int,
): ViewerState {
    val next = if (count <= 0) 0 else index.coerceIn(0, count - 1)
    val scale = if (next == state.index) state.scale else ViewerMetrics.FIT_SCALE
    return state.copy(index = next, scale = scale, menu = false, info = false)
}

private fun zoom(
    state: ViewerState,
    files: List<ViewerFile>,
    scale: Float,
): ViewerState {
    val kind = files.getOrNull(state.index)?.kind ?: return state
    if (!viewerZoomable(kind)) return state
    return state.copy(scale = scale)
}

private fun ViewerState.withLoad(
    key: String,
    update: (PageLoad) -> PageLoad,
): ViewerState = copy(loads = loads + (key to update(pageLoad(key))))

private fun PageLoad.ready(): PageLoad = copy(phase = ViewerLoad.Ready, network = false)

private fun PageLoad.retrying(): PageLoad = copy(phase = ViewerLoad.Loading)

private fun PageLoad.failed(network: Boolean): PageLoad {
    val attempts = failures + 1
    val waiting = retryDelayMillis(attempts) != null
    return copy(
        phase = if (waiting) ViewerLoad.Waiting else ViewerLoad.Failed,
        failures = attempts,
        network = network,
    )
}

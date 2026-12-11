package com.orbin.ui.media

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import com.orbin.presentation.media.ViewerActions
import com.orbin.presentation.media.ViewerFile
import com.orbin.presentation.media.ViewerIntent
import com.orbin.presentation.media.ViewerKind
import com.orbin.presentation.media.ViewerLoad
import com.orbin.presentation.media.ViewerMetrics
import com.orbin.presentation.media.ViewerState
import com.orbin.presentation.media.dismissCommits
import com.orbin.presentation.media.groundAlpha
import com.orbin.presentation.media.horizontalDelta
import com.orbin.presentation.media.pageLoad
import com.orbin.presentation.media.pagingEnabled
import com.orbin.presentation.media.retryDelayMillis
import com.orbin.presentation.media.showArrows
import com.orbin.presentation.media.spoilerCovered
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.viewer_next
import com.orbin.ui.resources.viewer_page_count
import com.orbin.ui.resources.viewer_previous
import com.orbin.ui.resources.viewer_zoom_in
import com.orbin.ui.resources.viewer_zoom_out
import com.orbin.ui.text.isolateLtr
import com.orbin.ui.theme.LocalReduceMotion
import com.orbin.ui.tokens.Accents
import com.orbin.ui.tokens.PaletteMode
import com.orbin.ui.tokens.schemeFor
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * Shared media viewer. Images page and zoom. Video and audio stay a still plus a play badge that
 * opens the existing player. [ScreenFlags.MEDIA_VIEWER] stays off, so this screen is not what
 * readers see until that flag flips.
 */
@Composable
fun MediaViewerScreen(
    files: List<ViewerFile>,
    state: ViewerState,
    onIntent: (ViewerIntent) -> Unit,
    actions: ViewerActions,
    modifier: Modifier = Modifier,
    busy: Boolean = false,
    failedEmpty: Boolean = false,
    requestBytes: Boolean = true,
    animateOpen: Boolean = false,
) {
    val reduceMotion = LocalReduceMotion.current
    val scope = rememberCoroutineScope()
    val openAlpha = remember { Animatable(if (animateOpen) 0f else 1f) }
    var closing by remember { mutableStateOf(false) }
    val requestClose: () -> Unit = {
        if (!closing) {
            closing = true
            scope.launch {
                openAlpha.animateTo(0f, viewerCloseSpec(reduceMotion))
                actions.onClose()
            }
        }
    }
    LaunchedEffect(animateOpen) {
        if (animateOpen && !closing) openAlpha.animateTo(1f, viewerOpenSpec(reduceMotion))
    }
    val ground = schemeFor(PaletteMode.Amoled, Accents.Violet, immersive = true).ground
    if (files.isEmpty()) {
        ViewerEmpty(
            busy = busy,
            failed = failedEmpty,
            openAlpha = { openAlpha.value },
            ground = ground,
            actions = actions,
            onClose = requestClose,
            modifier = modifier,
        )
        return
    }
    val index = state.index.coerceIn(0, files.lastIndex)
    val file = files[index]
    files.forEach { page ->
        val load = state.pageLoad(page.key)
        LaunchedEffect(page.key, load.phase, load.failures) {
            if (load.phase != ViewerLoad.Waiting) return@LaunchedEffect
            val wait = retryDelayMillis(load.failures) ?: return@LaunchedEffect
            delay(wait)
            onIntent(ViewerIntent.Retry(page.key))
        }
    }
    ViewerPager(
        files = files,
        file = file,
        state = state,
        index = index,
        actions = actions,
        onIntent = onIntent,
        requestBytes = requestBytes,
        openAlpha = { openAlpha.value },
        ground = ground,
        onClose = requestClose,
        modifier = modifier,
    )
}

@Composable
private fun ViewerPager(
    files: List<ViewerFile>,
    file: ViewerFile,
    state: ViewerState,
    index: Int,
    actions: ViewerActions,
    onIntent: (ViewerIntent) -> Unit,
    requestBytes: Boolean,
    openAlpha: () -> Float,
    ground: Color,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val reduceMotion = LocalReduceMotion.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val focused = remember { mutableStateListOf<String>() }
    val focus = remember { FocusRequester() }
    val pager = rememberPagerState(initialPage = index, pageCount = { files.size })
    var drag by remember { mutableFloatStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    val count =
        stringResource(
            Res.string.viewer_page_count,
            (index + 1).toString().isolateLtr(),
            files.size.toString().isolateLtr(),
        )
    val nextLabel = stringResource(Res.string.viewer_next)
    val previousLabel = stringResource(Res.string.viewer_previous)
    val zoomIn = stringResource(Res.string.viewer_zoom_in)
    val zoomOut = stringResource(Res.string.viewer_zoom_out)
    LaunchedEffect(Unit) { focus.requestFocus() }
    LaunchedEffect(index, files.size) {
        val target = index.coerceIn(0, files.lastIndex)
        if (pager.currentPage != target) {
            if (reduceMotion) pager.scrollToPage(target) else pager.animateScrollToPage(target)
        }
    }
    LaunchedEffect(pager, files.size) {
        snapshotFlow { pager.settledPage }.collect { page ->
            if (page != index) onIntent(ViewerIntent.ShowPage(page))
        }
    }
    val dragDp = with(density) { drag.toDp().value }
    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .testTag(ViewerTags.ROOT)
            .focusRequester(focus)
            .focusable()
            .semantics {
                customActions =
                    listOf(
                        CustomAccessibilityAction(nextLabel) {
                            if (index >= files.lastIndex) {
                                false
                            } else {
                                onIntent(ViewerIntent.Step(1))
                                true
                            }
                        },
                        CustomAccessibilityAction(previousLabel) {
                            if (index <= 0) {
                                false
                            } else {
                                onIntent(ViewerIntent.Step(-1))
                                true
                            }
                        },
                        CustomAccessibilityAction(zoomIn) {
                            onIntent(ViewerIntent.ZoomIn)
                            true
                        },
                        CustomAccessibilityAction(zoomOut) {
                            onIntent(ViewerIntent.ZoomOut)
                            true
                        },
                    )
            }.viewerKeys(state, rtl, focused.isNotEmpty(), onIntent, onClose)
            .background(ground),
    ) {
        val arrows = showArrows(maxWidth.value.toInt())
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationY = drag
                    alpha = groundAlpha(dragDp) * openAlpha()
                }.draggable(
                    state =
                        rememberDraggableState { delta ->
                            dragging = true
                            drag += delta
                        },
                    orientation = Orientation.Vertical,
                    enabled = pagingEnabled(state.scale),
                    onDragStopped = { velocity ->
                        dragging = false
                        val distance = with(density) { drag.toDp().value }
                        val velocityDp = velocity / density.density
                        if (dismissCommits(distance, velocityDp)) {
                            onClose()
                        } else {
                            scope.launch {
                                animate(drag, 0f, animationSpec = viewerDismissSettle(reduceMotion)) { value, _ ->
                                    drag = value
                                }
                            }
                        }
                    },
                ),
        ) {
            HorizontalPager(
                state = pager,
                modifier = Modifier.fillMaxSize(),
                reverseLayout = rtl,
                userScrollEnabled = pagingEnabled(state.scale) && !state.menu && !state.info && !dragging,
                beyondViewportPageCount = 1,
            ) { page ->
                val item = files[page]
                ViewerPage(
                    file = item,
                    load = state.pageLoad(item.key),
                    covered = item.spoilerCovered(state.revealed),
                    scale = if (page == index) state.scale else ViewerMetrics.FIT_SCALE,
                    requestBytes = requestBytes && page == index,
                    focused = focused,
                    actions = actions,
                    onIntent = onIntent,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            AnimatedVisibility(
                visible = state.chrome,
                modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
                enter = fadeIn(viewerChromeSpec(reduceMotion)),
                exit = fadeOut(viewerChromeSpec(reduceMotion)),
            ) {
                ViewerChromeOverlay(
                    file = file,
                    count = count,
                    showArrows = arrows,
                    menu = state.menu,
                    info = state.info,
                    actions = actions,
                    focused = focused,
                    onIntent = onIntent,
                )
            }
        }
        ViewerCloseButton(
            focused = focused,
            onClose = onClose,
            modifier =
                Modifier
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .graphicsLayer { alpha = openAlpha() },
        )
    }
}

@Composable
private fun ViewerEmpty(
    busy: Boolean,
    failed: Boolean,
    openAlpha: () -> Float,
    ground: Color,
    actions: ViewerActions,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val focused = remember { mutableStateListOf<String>() }
    val placeholder =
        ViewerFile(
            key = "empty",
            name = "",
            url = "",
            still = "",
            width = 0,
            height = 0,
            sizeBytes = 0,
            kind = ViewerKind.Image,
            spoiler = false,
        )
    Box(modifier.fillMaxSize().background(ground).graphicsLayer { alpha = openAlpha() }) {
        if (busy) {
            ViewerLoading {}
        } else if (failed) {
            ViewerFailure(placeholder, network = true, focused = focused, actions = actions, onIntent = {})
        }
        ViewerCloseButton(
            focused = focused,
            onClose = onClose,
            modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing),
        )
    }
}

private fun Modifier.viewerKeys(
    state: ViewerState,
    rtl: Boolean,
    buttonFocused: Boolean,
    onIntent: (ViewerIntent) -> Unit,
    onClose: () -> Unit,
): Modifier =
    onPreviewKeyEvent { event ->
        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
        if (event.isCtrlPressed || event.isMetaPressed || event.isAltPressed) return@onPreviewKeyEvent false
        when (event.key) {
            Key.Escape -> {
                when {
                    state.info -> onIntent(ViewerIntent.CloseInfo)
                    state.menu -> onIntent(ViewerIntent.CloseMenu)
                    else -> onClose()
                }
                true
            }
            Key.DirectionLeft -> {
                onIntent(ViewerIntent.Step(horizontalDelta(towardLeft = true, rtl = rtl)))
                true
            }
            Key.DirectionRight -> {
                onIntent(ViewerIntent.Step(horizontalDelta(towardLeft = false, rtl = rtl)))
                true
            }
            Key.J -> {
                onIntent(ViewerIntent.Step(1))
                true
            }
            Key.K -> {
                onIntent(ViewerIntent.Step(-1))
                true
            }
            Key.Spacebar -> {
                if (buttonFocused || state.menu || state.info) {
                    false
                } else {
                    onIntent(ViewerIntent.ToggleChrome)
                    true
                }
            }
            else -> false
        }
    }

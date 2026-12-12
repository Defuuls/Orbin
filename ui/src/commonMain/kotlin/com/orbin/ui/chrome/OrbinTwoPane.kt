package com.orbin.ui.chrome

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.orbin.core.model.ReaderPaneWidths
import com.orbin.core.model.TWO_PANE_MIN_WIDTH_DP
import com.orbin.core.model.WIDE_SCREEN_MIN_DP
import com.orbin.core.model.paneWidths
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.tokens.OrbinMetrics
import kotlin.math.roundToInt

/** Test tags for [OrbinTwoPane]. [LIST] is the start pane. */
object OrbinTwoPaneTags {
    const val ROOT = "orbin-two-pane"
    const val LIST = "orbin-two-pane-list"
    const val DIVIDER = "orbin-two-pane-divider"
    const val DETAIL = "orbin-two-pane-detail"
}

/**
 * List and detail side by side when [showsTwoPanes] is true on the raw window: at least 700 dp
 * wide and 600 dp tall. The list pane is the start pane. [list], [detail], and [detailEmpty]
 * are the caller's content. This chrome draws no screen copy.
 *
 * The threshold reads [LocalRawWindow] when the root has published the window, so a rail or
 * sidebar leftover is not treated as the window. A pane composed on its own uses its own box,
 * which is that window. The panes then share the width of this box. The list takes five
 * twelfths of that leftover after the divider, capped at 420 dp, and the detail pane takes
 * the rest. Under [OrbinMetrics.DETAIL_MIN] the content is one pane. A divider of 1 dp sits
 * between the panes, in the hairline role. Both panes use the surface role.
 *
 * The detail pane shows [detailEmpty] when [selected] is false and [detail] when a thread is
 * selected.
 *
 * Back closes the open detail first, through [onCloseDetail], and only then calls [onBack].
 * Keep the selected thread in the caller's saved state, with `rememberSaveable` or another
 * hoisted saveable. This layout does not store the selection, and measuring a new width does
 * not clear it.
 *
 * Below the two-pane threshold the split is not applied. The open detail fills the width, or
 * the list does when nothing is selected. That change does not call [onCloseDetail].
 *
 * Back is installed only when [LocalNavigationEventDispatcherOwner] is already set, matching
 * [OrbinSheet].
 */
@Composable
fun OrbinTwoPane(
    selected: Boolean,
    onCloseDetail: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    list: @Composable () -> Unit,
    detail: @Composable () -> Unit,
    detailEmpty: @Composable () -> Unit,
) {
    val closeDetail = rememberUpdatedState(onCloseDetail)
    val leave = rememberUpdatedState(onBack)
    val open = rememberUpdatedState(selected)
    if (LocalNavigationEventDispatcherOwner.current != null) {
        NavigationBackHandler(
            state = rememberNavigationEventState(NavigationEventInfo.None),
            isBackEnabled = true,
            onBackCompleted = {
                if (open.value) closeDetail.value() else leave.value()
            },
        )
    }
    BoxWithConstraints(modifier.fillMaxSize().testTag(OrbinTwoPaneTags.ROOT)) {
        val raw = LocalRawWindow.current
        val windowWidth = raw?.width ?: maxWidth
        val windowHeight = raw?.height ?: maxHeight
        val panes =
            if (showsTwoPanes(windowWidth, windowHeight)) {
                paneWidths(maxWidth.value.roundToInt()).takeIf { it.threadDp >= OrbinMetrics.DETAIL_MIN }
            } else {
                null
            }
        if (panes != null) {
            TwoPaneSplit(
                panes = panes,
                selected = selected,
                list = list,
                detail = detail,
                detailEmpty = detailEmpty,
            )
        } else {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(LocalScheme.current.surface)
                    .testTag(if (selected) OrbinTwoPaneTags.DETAIL else OrbinTwoPaneTags.LIST),
            ) {
                if (selected) detail() else list()
            }
        }
    }
}

@Composable
private fun TwoPaneSplit(
    panes: ReaderPaneWidths,
    selected: Boolean,
    list: @Composable () -> Unit,
    detail: @Composable () -> Unit,
    detailEmpty: @Composable () -> Unit,
) {
    val scheme = LocalScheme.current
    Row(
        Modifier.fillMaxSize().background(scheme.surface),
        horizontalArrangement = Arrangement.Start,
    ) {
        Box(
            Modifier
                .testTag(OrbinTwoPaneTags.LIST)
                .width(panes.catalogDp.dp)
                .fillMaxHeight()
                .background(scheme.surface),
        ) {
            list()
        }
        Box(
            Modifier
                .testTag(OrbinTwoPaneTags.DIVIDER)
                .width(panes.dividerDp.dp)
                .fillMaxHeight()
                .background(scheme.hairline),
        )
        Box(
            Modifier
                .testTag(OrbinTwoPaneTags.DETAIL)
                .weight(1f)
                .fillMaxHeight()
                .background(scheme.surface),
        ) {
            if (selected) detail() else detailEmpty()
        }
    }
}

/**
 * List and thread share the window when [width] is at least 700 dp and [height] is at least 600 dp.
 * The comparison uses the raw values: 699.6 dp stays one pane, and a short window stays one pane
 * however wide it is. Sheet style uses this same function. An integer width converts to [Dp]
 * before the call. This function does not delegate to an Int overload.
 */
fun showsTwoPanes(
    width: Dp,
    height: Dp,
): Boolean = width >= TWO_PANE_MIN_WIDTH_DP.dp && height >= WIDE_SCREEN_MIN_DP.dp

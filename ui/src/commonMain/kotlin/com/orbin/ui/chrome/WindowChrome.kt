package com.orbin.ui.chrome

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.orbin.ui.tokens.OrbinMetrics

/**
 * Expanded-window chrome. [Phone] is the bottom tab bar. [Rail] is icon-only.
 * [Sidebar] and [WideSidebar] are labeled. The class is chosen from the raw window.
 */
enum class WindowChrome {
    Phone,
    Rail,
    Sidebar,
    WideSidebar,
}

/**
 * Phone when [showsTwoPanes] is false. Rail from 700 dp up to, and not including, 840 dp.
 * Labeled sidebar from 840 dp, and the wide sidebar from 1200 dp. Height under 600 dp stays phone.
 * Values are not rounded to an Int first.
 */
fun windowChrome(
    width: Dp,
    height: Dp,
): WindowChrome {
    if (!showsTwoPanes(width, height)) return WindowChrome.Phone
    if (width < OrbinMetrics.EXPANDED_WINDOW_MIN.dp) return WindowChrome.Rail
    if (width < OrbinMetrics.SIDEBAR_WIDE_MIN.dp) return WindowChrome.Sidebar
    return WindowChrome.WideSidebar
}

/** Column width, excluding the start safe inset. Phone has no column. */
fun WindowChrome.columnWidth(): Dp =
    when (this) {
        WindowChrome.Phone -> 0.dp
        WindowChrome.Rail -> OrbinMetrics.RAIL.dp
        WindowChrome.Sidebar -> OrbinMetrics.SIDEBAR.dp
        WindowChrome.WideSidebar -> OrbinMetrics.SIDEBAR_WIDE.dp
    }

/**
 * Raw window size published by the root. [OrbinTwoPane] reads it so a rail or sidebar
 * leftover is not fed back into [showsTwoPanes]. A pane composed on its own has no
 * published window, and its own box is that window.
 */
val LocalRawWindow = staticCompositionLocalOf<DpSize?> { null }

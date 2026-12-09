package com.orbin.ui.search

import com.orbin.ui.tokens.OrbinMetrics

/**
 * Every size a search result row uses. The row composable reads layout size from here only.
 * These are the list-row metrics from the final search sheet: 8 by 16 padding, a 12 dp gap,
 * a 64 dp thumbnail with a 4 dp corner, and an 80 dp row.
 */
object SearchResultsLayout {
    const val ROW_MIN = OrbinMetrics.ROW_LIST_MIN
    const val THUMB = OrbinMetrics.LIST_THUMB_SIZE
    const val THUMB_RADIUS = OrbinMetrics.LIST_THUMB_RADIUS
    const val PADDING_X = OrbinMetrics.SCREEN
    const val PADDING_Y = OrbinMetrics.TIGHT
    const val GAP = OrbinMetrics.INSET
    const val DIVIDER = OrbinMetrics.DIVIDER
}

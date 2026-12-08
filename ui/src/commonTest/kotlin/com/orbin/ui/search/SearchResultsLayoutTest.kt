package com.orbin.ui.search

import com.orbin.ui.tokens.OrbinMetrics
import kotlin.test.Test
import kotlin.test.assertEquals

/** Search rows use the published list-row metrics and nothing else. */
class SearchResultsLayoutTest {
    @Test
    fun resultsUseThePublishedListRow() {
        assertEquals(OrbinMetrics.ROW_LIST_MIN, SearchResultsLayout.ROW_MIN)
        assertEquals(OrbinMetrics.LIST_THUMB_SIZE, SearchResultsLayout.THUMB)
        assertEquals(OrbinMetrics.LIST_THUMB_RADIUS, SearchResultsLayout.THUMB_RADIUS)
        assertEquals(OrbinMetrics.SCREEN, SearchResultsLayout.PADDING_X)
        assertEquals(OrbinMetrics.TIGHT, SearchResultsLayout.PADDING_Y)
        assertEquals(OrbinMetrics.INSET, SearchResultsLayout.GAP)
        assertEquals(OrbinMetrics.DIVIDER, SearchResultsLayout.DIVIDER)
        assertEquals(44, OrbinMetrics.FIELD)
        assertEquals(32, OrbinMetrics.CHIP)
    }
}

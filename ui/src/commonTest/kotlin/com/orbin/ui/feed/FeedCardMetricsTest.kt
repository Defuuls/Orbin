package com.orbin.ui.feed

import com.orbin.presentation.feed.FeedLayout
import com.orbin.ui.chrome.OrbinIcons
import com.orbin.ui.tokens.OrbinMetrics
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotSame
import kotlin.test.assertSame

class FeedCardMetricsTest {
    @Test
    fun cardSizesAreExistingTokens() {
        assertEquals(OrbinMetrics.SCREEN, FeedCardMetrics.screenPadding)
        assertEquals(OrbinMetrics.INSET, FeedCardMetrics.gap)
        assertEquals(OrbinMetrics.INSET, FeedCardMetrics.padding)
        assertEquals(OrbinMetrics.CARD_RADIUS, FeedCardMetrics.radius)
        assertEquals(OrbinMetrics.DIVIDER, FeedCardMetrics.edge)
        assertEquals(OrbinMetrics.THUMB_RADIUS, FeedCardMetrics.mediaRadius)
        assertEquals(OrbinMetrics.TIGHT, FeedCardMetrics.mediaGap)
        assertEquals(OrbinMetrics.NEW_REPLY_EDGE, FeedCardMetrics.titleGapAbove)
        assertEquals(OrbinMetrics.TIGHT, FeedCardMetrics.titleGapBelow)
        assertEquals(OrbinMetrics.TIGHT, FeedCardMetrics.badgeInset)
        assertEquals(OrbinMetrics.ROW_GENERIC_MIN + OrbinMetrics.TIGHT, FeedCardMetrics.sheetRow)
        assertEquals(16, FeedCardMetrics.MEDIA_WIDTH_PARTS)
        assertEquals(9, FeedCardMetrics.MEDIA_HEIGHT_PARTS)
    }

    @Test
    fun layoutSheetUsesTheCorrectGlyph() {
        assertSame(OrbinIcons.Image, layoutIcon(FeedLayout.Card))
        assertSame(OrbinIcons.Boards, layoutIcon(FeedLayout.Compact))
        assertSame(OrbinIcons.Layout, layoutIcon(FeedLayout.Grid))
    }

    @Test
    fun theImmersiveRowHasItsOwnGlyph() {
        val icon = immersiveLayoutIcon()
        assertNotSame(OrbinIcons.Collapse, icon)
        assertNotSame(OrbinIcons.Layout, icon)
        assertNotSame(OrbinIcons.Image, icon)
        assertNotSame(OrbinIcons.Boards, icon)
    }

    @Test
    fun gridThumbRadiusIsEight() {
        assertEquals(OrbinMetrics.THUMB_RADIUS, FeedGridMetrics.radius)
        assertEquals(OrbinMetrics.LIST_THUMB_SIZE, OrbinMetrics.compact.thumbnail)
    }
}

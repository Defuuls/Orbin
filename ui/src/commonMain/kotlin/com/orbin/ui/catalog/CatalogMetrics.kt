package com.orbin.ui.catalog

import com.orbin.ui.tokens.OrbinMetrics

/**
 * Catalog sizes, each one an existing token. The grid's cell width is what is left after the
 * padding and the column gap, and the thumbnail is 4:5. Nothing new is declared in [OrbinMetrics].
 *
 * The board header and the sort-sheet rows use the 56 dp step already defined as
 * [OrbinMetrics.TIGHT] + [OrbinMetrics.SCREEN] + [OrbinMetrics.BLOCK].
 */
object CatalogMetrics {
    val topBar = OrbinMetrics.TOP_BAR
    val icon = OrbinMetrics.ICON_BUTTON
    val glyph = OrbinMetrics.ICON
    val header = OrbinMetrics.TIGHT + OrbinMetrics.SCREEN + OrbinMetrics.BLOCK
    val headerPadding = OrbinMetrics.SCREEN
    val headerGap = OrbinMetrics.INSET
    val leading = OrbinMetrics.LEADING_ICON
    val thumbRadius = OrbinMetrics.THUMB_RADIUS
    val tabs = OrbinMetrics.TABS
    val tabHit = OrbinMetrics.TOUCH_ANDROID
    val tabIndicator = OrbinMetrics.TAB_INDICATOR
    val columnGap = OrbinMetrics.TIGHT
    val rowGap = OrbinMetrics.SCREEN
    val gridPadding = OrbinMetrics.INSET
    val badgeRadius = OrbinMetrics.BADGE_RADIUS
    val badgeInset = OrbinMetrics.EDGE
    val countGap = OrbinMetrics.TIGHT
    val sheetRadius = OrbinMetrics.SHEET_RADIUS
    val sheetRow = header
    val field = OrbinMetrics.FIELD

    const val COLUMNS = 2
    const val THUMB_WIDTH_PARTS = 4
    const val THUMB_HEIGHT_PARTS = 5

    /** Card inset and the gap between cards, both the existing 12 dp step. Not drawn on this grid. */
    val cardInset = OrbinMetrics.INSET
}

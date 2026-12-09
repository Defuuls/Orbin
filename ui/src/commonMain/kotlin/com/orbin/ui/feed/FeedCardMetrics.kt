package com.orbin.ui.feed

import androidx.compose.ui.graphics.Color
import com.orbin.ui.tokens.OrbinMetrics
import com.orbin.ui.tokens.UiScheme

/**
 * Card layout sizes. Every number is an existing token or a ratio of one.
 * The spec's 56 dp sheet row is the 48 dp row plus the 8 dp step. The 16:9 frame is the only ratio.
 */
object FeedCardMetrics {
    val screenPadding: Int = OrbinMetrics.SCREEN
    val gap: Int = OrbinMetrics.INSET
    val padding: Int = OrbinMetrics.INSET
    val radius: Int = OrbinMetrics.CARD_RADIUS
    val edge: Int = OrbinMetrics.DIVIDER
    val mediaRadius: Int = OrbinMetrics.THUMB_RADIUS
    val mediaGap: Int = OrbinMetrics.TIGHT
    val titleGapAbove: Int = OrbinMetrics.NEW_REPLY_EDGE
    val titleGapBelow: Int = OrbinMetrics.TIGHT
    val badgeInset: Int = OrbinMetrics.TIGHT
    val countGap: Int = OrbinMetrics.TIGHT
    val countIcon: Int = OrbinMetrics.ICON
    val sheetRow: Int = OrbinMetrics.ROW_GENERIC_MIN + OrbinMetrics.TIGHT
    val sheetIcon: Int = OrbinMetrics.ICON_DEFAULT
    const val MEDIA_WIDTH_PARTS = 16
    const val MEDIA_HEIGHT_PARTS = 9

    /** Dark and AMOLED use surface. Light uses raised, which is the spec's white card. */
    fun fill(scheme: UiScheme): Color = if (scheme.dark) scheme.surface else scheme.raised

    /** Dark and AMOLED sheets are raised. The light sheet is surface. */
    fun sheetFill(scheme: UiScheme): Color = if (scheme.dark) scheme.raised else scheme.surface
}

/** Grid tile radius is the spec's 8 dp. The minimum cell is two list thumbnails, on the 4 dp grid. */
object FeedGridMetrics {
    val radius: Int = OrbinMetrics.THUMB_RADIUS
    val gap: Int = OrbinMetrics.TIGHT
    val padding: Int = OrbinMetrics.SCREEN
    val minCell: Int = OrbinMetrics.LIST_THUMB_SIZE * 2
}

/** The new-count pill is 36 dp tall and its hit area is the 48 dp touch target. Pull uses that target too. */
object FeedChromeMetrics {
    val pillHeight: Int = OrbinMetrics.PILL_NEW
    val pullDistance: Int = OrbinMetrics.TOUCH_ANDROID
}

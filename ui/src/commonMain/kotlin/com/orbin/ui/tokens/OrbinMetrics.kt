package com.orbin.ui.tokens

import androidx.compose.runtime.Immutable

/**
 * Spacing, corner radius, type, and control sizes.
 *
 * Spacing and layout sizes sit on a 4 dp grid. The Inter roles do not. [gridUnits] is that grid.
 * The 1.5 dp rings, the 22 dp switch thumb, its 3 dp inset, and the system insets are named
 * exceptions and are not on the grid. [SIDEBAR_INDICATOR] is the 3 dp exception.
 * OP and NEW are 11/14 at weight 800; every other role stays in 400–700.
 *
 * [LIST_THUMB_SIZE] is the only 64 dp list thumbnail. [DensitySet.thumbnail] for [compact] reads it.
 */
@Immutable
object OrbinMetrics {
    const val SPACE_0 = 0
    const val EDGE = 4
    const val TIGHT = 8
    const val INSET = 12
    const val SCREEN = 16
    const val SECTION = 24
    const val BLOCK = 32

    const val ICON = 16
    const val ICON_XS = ICON
    const val ICON_SMALL = 20
    const val ICON_DEFAULT = 24
    const val ICON_BADGE = 10
    const val ICON_STATE_MIN = 28
    const val ICON_STATE_MAX = 32
    const val ICON_BUTTON = 48
    const val LEADING_ICON = 32

    const val BADGE_RADIUS = 4
    const val LIST_THUMB_RADIUS = 4

    /** Grid tile, filmstrip tile, toast, and the leading icon tile. */
    const val THUMB_RADIUS = 8

    /** Sheets, dialogs, and choice cards. */
    const val SHEET_RADIUS = 12
    const val CARD_RADIUS = SHEET_RADIUS

    /**
     * Full pill for buttons, chips, search fields, the new-count pill, and the switch track.
     * A radius this large closes every control in the scale into a capsule.
     */
    const val PILL = 999
    const val CONTROL_RADIUS = PILL

    /** List-row thumbnail. [compact] uses this same square. */
    const val LIST_THUMB_SIZE = 64
    const val THUMB_THREAD_OP = 72
    const val THUMB_FILMSTRIP = 40

    const val ROW_LIST_MIN = 80
    const val ROW_SETTINGS_MIN = 52
    const val ROW_GENERIC_MIN = 48
    const val TOP_BAR = 48
    const val TABS = 40
    const val BOTTOM_NAV = 56

    /** Active bottom-nav pill. Not the iOS touch size or the switch track. */
    const val NAV_PILL_WIDTH = 44
    const val NAV_PILL_HEIGHT = 28

    /** Gap between the nav pill and its label. */
    const val NAV_LABEL_GAP = 2

    /** Sheet drag handle. */
    const val SHEET_HANDLE_WIDTH = 32
    const val SHEET_HANDLE_HEIGHT = 4

    /**
     * Full-size sheet column. The raised ground still fills the window. The handle area,
     * the title, and the rows stay inside this width and are centered.
     */
    const val SHEET_CONTENT_MAX = 560

    /** Sheet row. Not the bottom-nav height. */
    const val SHEET_ROW = 56

    const val BUTTON_PRIMARY = 40
    const val BUTTON_OUTLINED = 36
    const val PILL_NEW = 36
    const val CHIP = 32
    const val FIELD = 44
    const val SETTINGS_SEARCH = 40
    const val SWITCH_TRACK_WIDTH = 48
    const val SWITCH_TRACK_HEIGHT = 28
    const val SWITCH_THUMB = 22
    const val SWITCH_INSET = 3
    const val TOAST = 48
    const val VIDEO_PLAY = 56
    const val STATE_ICON = 56

    const val TOUCH_ANDROID = 48
    const val TOUCH_IOS = 44

    /** Mockup safe areas. The app draws with the real system insets. */
    const val TOP_INSET_IOS = 54
    const val BOTTOM_INSET_IOS = 34
    const val TOP_INSET_ANDROID = 32
    const val BOTTOM_INSET_ANDROID = 24

    const val DIVIDER = 1
    const val REPLY_RAIL = 2
    const val NEW_REPLY_EDGE = 2
    const val TAB_INDICATOR = 2
    const val CHIP_RING = 1

    /** Start-edge selection bar. The 3 dp exception: a stroke, not a spacing step. */
    const val SIDEBAR_INDICATOR = 3

    /** Icon-only rail. No labels. Excludes the start safe inset. */
    const val RAIL = 80

    /** Labeled sidebar from [EXPANDED_WINDOW_MIN] up to, and not including, [SIDEBAR_WIDE_MIN]. */
    const val SIDEBAR = 240

    /** Labeled sidebar at [SIDEBAR_WIDE_MIN] and wider. */
    const val SIDEBAR_WIDE = 280

    /** Raw-dp threshold for [SIDEBAR_WIDE]. */
    const val SIDEBAR_WIDE_MIN = 1200

    /** Labeled sidebar from this width up, when the height is at least 600 dp. */
    const val EXPANDED_WINDOW_MIN = 840

    /** Minimum detail pane. Below this, the content is one pane. */
    const val DETAIL_MIN = 360

    /** Focused field ring and the off-switch ring. Both are 1.5 dp. */
    const val FOCUS_RING = 1.5f
    const val SWITCH_OFF_RING = 1.5f

    /**
     * Inside inset of the keyboard focus stroke on an edge-to-edge row.
     * 2 dp, the same value as [NEW_REPLY_EDGE].
     */
    const val FOCUS_RING_INSET = 2

    /** A disabled settings row, label and switch together. The off switch does not use this. */
    const val DISABLED_ROW_ALPHA = 0.38f

    /** Alpha of color.text inside a hovered item's own bounds. */
    const val HOVER_ALPHA = 0.06f

    /** Extra tracking on SPOILER, and on [opLabel] and [newLabel]. Section headers use [SECTION_TRACKING]. */
    const val EMPHASIS_TRACKING = 0.4f
    const val SECTION_TRACKING = 0.6f

    val caption = TypeStep(size = 11, line = 14, weight = 700)
    val meta = TypeStep(size = 12, line = 16, weight = 500)
    val label = TypeStep(size = 13, line = 16, weight = 600)
    val body = TypeStep(size = 14, line = 20, weight = 400)
    val title = TypeStep(size = 15, line = 20, weight = 600)
    val header = TypeStep(size = 17, line = 22, weight = 700)
    val display = TypeStep(size = 22, line = 28, weight = 700)

    /** OP and NEW. Both are caption-sized, weight 800, with [EMPHASIS_TRACKING]. */
    val opLabel = TypeStep(size = 11, line = 14, weight = 800, tracking = EMPHASIS_TRACKING)
    val newLabel = TypeStep(size = 11, line = 14, weight = 800, tracking = EMPHASIS_TRACKING)

    /** Header role. Existing call sites still read [headline]. */
    val headline: TypeStep
        get() = header

    val typeSteps: List<TypeStep> = listOf(caption, meta, label, body, title, header, display)

    val compact =
        DensitySet(
            thumbnail = LIST_THUMB_SIZE,
            paddingX = SCREEN,
            paddingY = TIGHT,
            gap = INSET,
            replyIndent = INSET,
            newEdge = NEW_REPLY_EDGE,
            cardPadding = SCREEN,
            cardGap = INSET,
        )

    val card =
        DensitySet(
            thumbnail = 96,
            paddingX = SCREEN,
            paddingY = SCREEN,
            gap = SCREEN,
            replyIndent = INSET,
            newEdge = NEW_REPLY_EDGE,
            cardPadding = SCREEN,
            cardGap = SCREEN,
        )

    val gridUnits: List<Int> =
        listOf(
            SPACE_0,
            EDGE,
            TIGHT,
            INSET,
            SCREEN,
            SECTION,
            BLOCK,
            ICON,
            ICON_XS,
            ICON_SMALL,
            ICON_DEFAULT,
            ICON_BUTTON,
            ICON_STATE_MIN,
            ICON_STATE_MAX,
            LEADING_ICON,
            BADGE_RADIUS,
            LIST_THUMB_RADIUS,
            THUMB_RADIUS,
            SHEET_RADIUS,
            CARD_RADIUS,
            SHEET_CONTENT_MAX,
            LIST_THUMB_SIZE,
            THUMB_THREAD_OP,
            THUMB_FILMSTRIP,
            ROW_LIST_MIN,
            ROW_SETTINGS_MIN,
            ROW_GENERIC_MIN,
            TOP_BAR,
            TABS,
            BOTTOM_NAV,
            BUTTON_PRIMARY,
            BUTTON_OUTLINED,
            PILL_NEW,
            CHIP,
            FIELD,
            SETTINGS_SEARCH,
            SWITCH_TRACK_WIDTH,
            SWITCH_TRACK_HEIGHT,
            TOAST,
            VIDEO_PLAY,
            STATE_ICON,
            TOUCH_ANDROID,
            TOUCH_IOS,
            RAIL,
            SIDEBAR,
            SIDEBAR_WIDE,
            SIDEBAR_WIDE_MIN,
            EXPANDED_WINDOW_MIN,
            DETAIL_MIN,
            compact.paddingX,
            compact.paddingY,
            compact.gap,
            compact.replyIndent,
            compact.cardPadding,
            compact.cardGap,
            card.thumbnail,
            card.paddingX,
            card.paddingY,
            card.gap,
            card.replyIndent,
            card.cardPadding,
            card.cardGap,
        )
}

@Immutable
data class TypeStep(
    val size: Int,
    val line: Int,
    val weight: Int,
    val tracking: Float = 0f,
)

/** One density. Compact is the default; card is reserved for the later card layout. */
@Immutable
data class DensitySet(
    val thumbnail: Int,
    val paddingX: Int,
    val paddingY: Int,
    val gap: Int,
    val replyIndent: Int,
    val newEdge: Int,
    val cardPadding: Int,
    val cardGap: Int,
)

package com.orbin.ui.tokens

import androidx.compose.runtime.Immutable

/**
 * Spacing, corner radius, and the type scale for the new UI.
 *
 * Components read these names. A later 4-pt pass replaces numbers in this file only.
 * Every value in [gridUnits] is a multiple of 4. [touchIos] is the platform minimum and is not a
 * grid step. [divider] is a hairline stroke, not a space on the grid.
 *
 * Compact is the density the feed uses. [card] is here so a card layout can be offered later
 * without inventing a second scale in the components.
 */
@Immutable
object OrbinMetrics {
    const val EDGE = 4
    const val TIGHT = 8
    const val INSET = 12
    const val SCREEN = 16
    const val STACK = 20
    const val SECTION = 24
    const val BLOCK = 32
    const val ROOM = 40
    const val ICON = 16

    const val THUMB_RADIUS = 8

    /** List-row thumbnail: a fixed square, centre-cropped, with a tighter corner than cards. */
    const val LIST_THUMB_SIZE = 64
    const val LIST_THUMB_RADIUS = 4
    const val CONTROL_RADIUS = 16
    const val CARD_RADIUS = 20
    const val SHEET_RADIUS = 28

    const val FOCUS_EDGE = 4
    const val FOCUS_RING = 8

    const val DIVIDER = 1
    const val TOUCH_ANDROID = 48
    const val TOUCH_IOS = 44

    val caption = TypeStep(size = 12, line = 16, weight = 400)
    val meta = TypeStep(size = 12, line = 16, weight = 500)
    val label = TypeStep(size = 16, line = 20, weight = 500)
    val body = TypeStep(size = 16, line = 24, weight = 400)
    val title = TypeStep(size = 20, line = 28, weight = 600)
    val headline = TypeStep(size = 24, line = 32, weight = 700)
    val display = TypeStep(size = 28, line = 36, weight = 700)

    val typeSteps: List<TypeStep> = listOf(caption, meta, label, body, title, headline, display)

    val compact =
        DensitySet(
            thumbnail = 64,
            paddingX = 12,
            paddingY = 8,
            gap = 8,
            replyIndent = 8,
            newEdge = 4,
            cardPadding = 16,
            cardGap = 12,
        )

    val card =
        DensitySet(
            thumbnail = 96,
            paddingX = 16,
            paddingY = 16,
            gap = 16,
            replyIndent = 8,
            newEdge = 4,
            cardPadding = 16,
            cardGap = 16,
        )

    val gridUnits: List<Int> =
        listOf(
            EDGE,
            TIGHT,
            INSET,
            SCREEN,
            STACK,
            SECTION,
            BLOCK,
            ROOM,
            ICON,
            THUMB_RADIUS,
            LIST_THUMB_SIZE,
            LIST_THUMB_RADIUS,
            CONTROL_RADIUS,
            CARD_RADIUS,
            SHEET_RADIUS,
            FOCUS_EDGE,
            FOCUS_RING,
            TOUCH_ANDROID,
            caption.size,
            caption.line,
            meta.size,
            meta.line,
            label.size,
            label.line,
            body.size,
            body.line,
            title.size,
            title.line,
            headline.size,
            headline.line,
            display.size,
            display.line,
            compact.thumbnail,
            compact.paddingX,
            compact.paddingY,
            compact.gap,
            compact.replyIndent,
            compact.newEdge,
            compact.cardPadding,
            compact.cardGap,
            card.thumbnail,
            card.paddingX,
            card.paddingY,
            card.gap,
            card.replyIndent,
            card.newEdge,
            card.cardPadding,
            card.cardGap,
        )
}

@Immutable
data class TypeStep(
    val size: Int,
    val line: Int,
    val weight: Int,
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

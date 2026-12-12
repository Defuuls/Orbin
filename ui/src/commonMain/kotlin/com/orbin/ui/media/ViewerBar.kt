package com.orbin.ui.media

/**
 * Where the file name, the centered count, and the action buttons sit in one bar.
 * Distances are from the start edge, in the same unit as [bar].
 *
 * The count stays centered on the window. The name stops before it, and the actions start
 * after it. Close occupies the start edge, so the caption column moves beside it when a
 * centered [columnMax] column would run underneath.
 */
internal data class ViewerBarPlacement(
    val nameStart: Float,
    val nameEnd: Float,
    val actionsStart: Float,
    val actionsEnd: Float,
)

internal fun viewerBarPlacement(
    bar: Float,
    countWidth: Float,
    closeWidth: Float,
    actionWidth: Float,
    columnMax: Float,
    closeGap: Float,
    countGap: Float,
): ViewerBarPlacement {
    val width = bar.coerceAtLeast(0f)
    val count = countWidth.coerceIn(0f, width)
    val countStart = (width - count) / 2f
    val countEnd = countStart + count
    val column = columnMax.coerceAtLeast(0f)
    val idealStart = ((width - column) / 2f).coerceAtLeast(0f)
    val besideClose = (closeWidth + closeGap).coerceIn(0f, width)
    val columnStart = maxOf(idealStart, besideClose).coerceAtMost(width)
    val columnEnd =
        if (idealStart >= besideClose) {
            (idealStart + column).coerceAtMost(width)
        } else {
            (columnStart + column).coerceAtMost(width)
        }
    val actionsEnd = columnEnd
    val actionsStart = maxOf(actionsEnd - actionWidth, countEnd + countGap).coerceIn(0f, actionsEnd)
    val nameEnd = minOf(countStart - countGap, actionsStart).coerceIn(columnStart, width)
    val nameStart = columnStart.coerceAtMost(nameEnd)
    return ViewerBarPlacement(
        nameStart = nameStart,
        nameEnd = nameEnd,
        actionsStart = actionsStart,
        actionsEnd = actionsEnd,
    )
}

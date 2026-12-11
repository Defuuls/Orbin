package com.orbin.presentation.catalog

/**
 * Keyboard selection on the catalog.
 *
 * [focusId] is the row the focus ring sits on. [openId] is the thread in the detail pane.
 * A move with [openBeside][move] sets both to the same row. A move without it only moves the
 * ring, which is what a window under 700 by 600 dp does. [focusToken] grows when the ring
 * moves so the list can scroll that row into view. Closing the detail clears [openId] and
 * leaves the ring where it is.
 */
data class CatalogKeys(
    val focusId: Long? = null,
    val openId: Long? = null,
    val focusToken: Int = 0,
)

/**
 * Moves the ring through [rowIds] in their current order.
 *
 * An empty list does nothing. With no ring yet, forward lands on the first row and backward
 * on the last. The ends do not wrap. [openBeside] is true only when the window is showing two
 * panes: the detail then follows the ring. The same row held at an end still opens beside
 * when the detail was closed, and does not bump [CatalogKeys.focusToken].
 */
fun CatalogKeys.move(
    rowIds: List<Long>,
    forward: Boolean,
    openBeside: Boolean,
): CatalogKeys {
    if (rowIds.isEmpty()) return this
    val index = rowIds.indexOf(focusId)
    val next =
        when {
            index < 0 && forward -> 0
            index < 0 -> rowIds.lastIndex
            forward -> (index + 1).coerceAtMost(rowIds.lastIndex)
            else -> (index - 1).coerceAtLeast(0)
        }
    val id = rowIds[next]
    if (id == focusId) {
        if (!openBeside || openId == id) return this
        return copy(openId = id)
    }
    return copy(
        focusId = id,
        focusToken = focusToken + 1,
        openId = if (openBeside) id else openId,
    )
}

/** The ring stays. The detail pane closes. */
fun CatalogKeys.closeDetail(): CatalogKeys = if (openId == null) this else copy(openId = null)

/**
 * A tap. [open] is the two-pane window, which marks the row in the detail pane.
 * A narrower window only moves the ring; the host opens the thread itself.
 */
fun CatalogKeys.focus(
    id: Long,
    open: Boolean,
): CatalogKeys {
    val token = if (id == focusId) focusToken else focusToken + 1
    return copy(focusId = id, focusToken = token, openId = if (open) id else openId)
}

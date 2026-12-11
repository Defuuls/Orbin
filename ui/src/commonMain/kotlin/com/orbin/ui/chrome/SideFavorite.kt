package com.orbin.ui.chrome

/**
 * One favourite board in the labeled sidebar. [code] is the board id drawn in the leading tile.
 * [key] is stable across the four destinations, which use tab names and never a slash.
 */
data class SideFavorite(
    val providerId: String,
    val boardId: String,
    val code: String,
    val title: String,
) {
    val key: String = "$providerId/$boardId"
}

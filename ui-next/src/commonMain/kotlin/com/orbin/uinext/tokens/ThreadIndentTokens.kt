package com.orbin.uinext.tokens

import androidx.compose.ui.graphics.Color

/** Reply indent line colours, one per depth (cycled), readable on light, dark and black backgrounds. */
object ThreadIndentTokens {
    val depthColors: List<Color> =
        listOf(
            Color(0xFF3B82F6),
            Color(0xFF22A06B),
            Color(0xFFE5A50A),
            Color(0xFFE5484D),
            Color(0xFF8E4EC6),
            Color(0xFF12A5B0),
        )
}

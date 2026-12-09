package com.orbin.ios

import androidx.compose.ui.unit.dp
import com.orbin.ui.chrome.showsTwoPanes

/**
 * Whether the iOS window should present a full-size sheet.
 *
 * [widthDp] and [heightDp] are raw dp: one iOS point is one dp. The answer is
 * [showsTwoPanes]. This function does not compare a width of its own and does not call the
 * integer overload. Swift sees a Boolean, not a `:ui` type.
 */
fun iosSheetUsesFullSize(
    widthDp: Double,
    heightDp: Double,
): Boolean = showsTwoPanes(widthDp.dp, heightDp.dp)

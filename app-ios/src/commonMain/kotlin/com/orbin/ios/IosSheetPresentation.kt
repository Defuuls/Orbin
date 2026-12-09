package com.orbin.ios

import androidx.compose.ui.unit.dp
import com.orbin.ui.chrome.SheetStyle
import com.orbin.ui.chrome.sheetStyle

/**
 * What Swift asks before it presents a new screen.
 *
 * [Phone] keeps the iPhone sheet. [FullSize] fills the window. The points are raw dp:
 * one iOS point is one dp. [sheetStyle] is the only rule. This function does not compare
 * a width of its own.
 */
enum class IosSheetStyle {
    Phone,
    FullSize,
}

/** Window points in, the shared sheet style out. */
fun iosSheetStyle(
    widthPoints: Double,
    heightPoints: Double,
): IosSheetStyle =
    when (sheetStyle(widthPoints.dp, heightPoints.dp)) {
        SheetStyle.Phone -> IosSheetStyle.Phone
        SheetStyle.FullSize -> IosSheetStyle.FullSize
    }

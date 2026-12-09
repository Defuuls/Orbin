package com.orbin.ui.chrome

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp

/**
 * How a sheet is presented.
 *
 * [Phone] is the bottom sheet. [FullSize] fills the window on Android, desktop, and iOS.
 * The window is what is measured, not the pane that opened the sheet. A form sheet or a
 * phone-width card is neither of these.
 */
enum class SheetStyle {
    Phone,
    FullSize,
}

/**
 * Sheet style for a window of [width] by [height], on raw dp.
 *
 * This is [showsTwoPanes]. Callers that have integer dp convert them to [Dp] and call this.
 * This function does not round through an Int overload.
 */
fun sheetStyle(
    width: Dp,
    height: Dp,
): SheetStyle = if (showsTwoPanes(width, height)) SheetStyle.FullSize else SheetStyle.Phone

/**
 * The window's sheet style. A missing window stays [SheetStyle.Phone], which is what a phone
 * already draws.
 */
@Composable
internal fun windowSheetStyle(): SheetStyle {
    val container = LocalWindowInfo.current.containerSize
    if (container.width <= 0 || container.height <= 0) return SheetStyle.Phone
    val density = LocalDensity.current
    return with(density) { sheetStyle(container.width.toDp(), container.height.toDp()) }
}

/**
 * Set by a host that already measured the real window. A dialog's own window is smaller than
 * that, so the sheet must not measure itself again from inside the dialog.
 */
internal val LocalSheetStyle = staticCompositionLocalOf<SheetStyle?> { null }

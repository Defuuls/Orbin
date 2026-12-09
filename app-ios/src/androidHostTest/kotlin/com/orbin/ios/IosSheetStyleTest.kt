package com.orbin.ios

import androidx.compose.ui.unit.dp
import com.orbin.ui.chrome.SheetStyle
import com.orbin.ui.chrome.sheetStyle
import org.junit.Assert.assertEquals
import org.junit.Test

/** The value Swift receives is [sheetStyle] on raw points. No second threshold. */
class IosSheetStyleTest {
    @Test
    fun sixHundredIsPhone() {
        assertEquals(IosSheetStyle.Phone, iosSheetStyle(600.0, 640.0))
        assertEquals(IosSheetStyle.Phone, iosSheetStyle(600.0, 900.0))
    }

    @Test
    fun widthEdge() {
        assertEquals(IosSheetStyle.Phone, iosSheetStyle(699.0, 600.0))
        assertEquals(IosSheetStyle.Phone, iosSheetStyle(699.0, 900.0))
        assertEquals(IosSheetStyle.FullSize, iosSheetStyle(700.0, 600.0))
        assertEquals(IosSheetStyle.FullSize, iosSheetStyle(700.0, 900.0))
    }

    @Test
    fun heightEdgeAtSevenHundred() {
        assertEquals(IosSheetStyle.Phone, iosSheetStyle(700.0, 599.0))
        assertEquals(IosSheetStyle.FullSize, iosSheetStyle(700.0, 600.0))
    }

    @Test
    fun sixNinetyNineAtBothHeights() {
        assertEquals(IosSheetStyle.Phone, iosSheetStyle(699.0, 599.0))
        assertEquals(IosSheetStyle.Phone, iosSheetStyle(699.0, 600.0))
    }

    @Test
    fun widerWindowsAndAShortWindow() {
        assertEquals(IosSheetStyle.FullSize, iosSheetStyle(840.0, 640.0))
        assertEquals(IosSheetStyle.FullSize, iosSheetStyle(1024.0, 640.0))
        assertEquals(IosSheetStyle.Phone, iosSheetStyle(1024.0, 599.0))
        assertEquals(IosSheetStyle.Phone, iosSheetStyle(840.0, 500.0))
    }

    @Test
    fun pointsStayRawDp() {
        assertEquals(IosSheetStyle.Phone, iosSheetStyle(699.6, 900.0))
        assertEquals(sheetStyle(699.6.dp, 900.dp), SheetStyle.Phone)
        assertEquals(IosSheetStyle.FullSize, iosSheetStyle(700.0, 600.0))
    }
}

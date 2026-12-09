package com.orbin.ui.chrome

import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals

class SheetStyleTest {
    @Test
    fun sixHundredIsThePhoneSheet() {
        assertEquals(SheetStyle.Phone, sheetStyle(600.dp, 640.dp))
        assertEquals(SheetStyle.Phone, sheetStyle(600.dp, 900.dp))
    }

    @Test
    fun widthEdgeAtATallWindow() {
        assertEquals(SheetStyle.Phone, sheetStyle(699.dp, 600.dp))
        assertEquals(SheetStyle.Phone, sheetStyle(699.dp, 900.dp))
        assertEquals(SheetStyle.FullSize, sheetStyle(700.dp, 600.dp))
        assertEquals(SheetStyle.FullSize, sheetStyle(700.dp, 900.dp))
    }

    @Test
    fun heightEdgeAtSevenHundredWide() {
        assertEquals(SheetStyle.Phone, sheetStyle(700.dp, 599.dp))
        assertEquals(SheetStyle.FullSize, sheetStyle(700.dp, 600.dp))
    }

    @Test
    fun sixNinetyNineAtBothHeights() {
        assertEquals(SheetStyle.Phone, sheetStyle(699.dp, 599.dp))
        assertEquals(SheetStyle.Phone, sheetStyle(699.dp, 600.dp))
    }

    @Test
    fun widerWindowsFillWhenTallEnough() {
        assertEquals(SheetStyle.FullSize, sheetStyle(840.dp, 640.dp))
        assertEquals(SheetStyle.FullSize, sheetStyle(1024.dp, 640.dp))
        assertEquals(SheetStyle.FullSize, sheetStyle(1024.dp, 900.dp))
    }

    @Test
    fun aShortWindowStaysThePhoneSheet() {
        assertEquals(SheetStyle.Phone, sheetStyle(840.dp, 599.dp))
        assertEquals(SheetStyle.Phone, sheetStyle(1024.dp, 599.dp))
        assertEquals(SheetStyle.Phone, sheetStyle(1024.dp, 500.dp))
    }

    @Test
    fun rawDpDoesNotRoundUpToFullSize() {
        assertEquals(SheetStyle.Phone, sheetStyle(699.6.dp, 900.dp))
        assertEquals(SheetStyle.Phone, sheetStyle(900.dp, 599.9.dp))
    }
}

package com.orbin.ios

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Swift calls [iosSheetUsesFullSize]. The points stay raw dp. */
class IosSheetStyleTest {
    @Test
    fun sixHundredIsThePhoneSheet() {
        assertFalse(iosSheetUsesFullSize(600.0, 640.0))
        assertFalse(iosSheetUsesFullSize(600.0, 900.0))
    }

    @Test
    fun widthEdge() {
        assertFalse(iosSheetUsesFullSize(699.0, 600.0))
        assertFalse(iosSheetUsesFullSize(699.0, 900.0))
        assertTrue(iosSheetUsesFullSize(700.0, 600.0))
        assertTrue(iosSheetUsesFullSize(700.0, 900.0))
    }

    @Test
    fun heightEdgeAtSevenHundred() {
        assertFalse(iosSheetUsesFullSize(700.0, 599.0))
        assertTrue(iosSheetUsesFullSize(700.0, 600.0))
    }

    @Test
    fun sixNinetyNineAtBothHeights() {
        assertFalse(iosSheetUsesFullSize(699.0, 599.0))
        assertFalse(iosSheetUsesFullSize(699.0, 600.0))
    }

    @Test
    fun widerWindowsAndAShortWindow() {
        assertTrue(iosSheetUsesFullSize(840.0, 640.0))
        assertTrue(iosSheetUsesFullSize(1024.0, 640.0))
        assertFalse(iosSheetUsesFullSize(1024.0, 599.0))
        assertFalse(iosSheetUsesFullSize(840.0, 500.0))
    }

    @Test
    fun pointsStayRawDp() {
        assertFalse(iosSheetUsesFullSize(699.6, 900.0))
        assertFalse(iosSheetUsesFullSize(900.0, 599.9))
        assertTrue(iosSheetUsesFullSize(700.0, 600.0))
    }
}

package com.orbin.ui.chrome

import androidx.compose.ui.unit.dp
import com.orbin.core.model.paneWidths
import com.orbin.ui.tokens.OrbinMetrics
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class WindowChromeTest {
    @Test
    fun phoneRailSidebarAndWideStayOnTheRawWindow() {
        assertEquals(WindowChrome.Phone, windowChrome(699.6.dp, 800.dp))
        assertEquals(WindowChrome.Phone, windowChrome(1024.dp, 599.9.dp))
        assertEquals(WindowChrome.Rail, windowChrome(700.dp, 600.dp))
        assertEquals(WindowChrome.Rail, windowChrome(839.5.dp, 600.dp))
        assertEquals(WindowChrome.Sidebar, windowChrome(840.dp, 600.dp))
        assertEquals(WindowChrome.Sidebar, windowChrome(1199.9.dp, 800.dp))
        assertEquals(WindowChrome.WideSidebar, windowChrome(1200.dp, 600.dp))
    }

    @Test
    fun columnWidthsMatchTheTokens() {
        assertEquals(0.dp, WindowChrome.Phone.columnWidth())
        assertEquals(OrbinMetrics.RAIL.dp, WindowChrome.Rail.columnWidth())
        assertEquals(OrbinMetrics.SIDEBAR.dp, WindowChrome.Sidebar.columnWidth())
        assertEquals(OrbinMetrics.SIDEBAR_WIDE.dp, WindowChrome.WideSidebar.columnWidth())
    }

    @Test
    fun leftoverDetailFloorUsesTheSidebarWidths() {
        assertEquals(257, paneWidths(620).catalogDp)
        assertEquals(362, paneWidths(620).threadDp)
        assertEquals(249, paneWidths(600).catalogDp)
        assertEquals(350, paneWidths(600).threadDp)
        assertEquals(326, paneWidths(784).catalogDp)
        assertEquals(457, paneWidths(784).threadDp)
        assertEquals(382, paneWidths(920).catalogDp)
        assertEquals(537, paneWidths(920).threadDp)
        assertTrue(paneWidths(600).threadDp < OrbinMetrics.DETAIL_MIN)
        assertTrue(paneWidths(620).threadDp >= OrbinMetrics.DETAIL_MIN)
    }
}

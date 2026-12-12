package com.orbin.ios

import com.orbin.presentation.media.ViewerAnchor
import kotlin.test.Test
import kotlin.test.assertEquals

class ViewerShareAnchorTest {
    @Test
    fun theShareButtonRectIsThePopoverAnchor() {
        val anchor =
            ViewerAnchor(left = 12f, top = 24f, width = 48f, height = 48f).asShareAnchor()
        assertEquals(12.0, anchor.left)
        assertEquals(24.0, anchor.top)
        assertEquals(48.0, anchor.width)
        assertEquals(48.0, anchor.height)
    }
}

package com.orbin.uinext

import com.orbin.uinext.components.mediaDetailsOpenAfterDrag
import org.junit.Assert.assertEquals
import org.junit.Test

class MediaDetailsPanelTest {
    @Test
    fun dragUpOpensDragDownClosesAndShortDragsChangeNothing() {
        assertEquals(true, mediaDetailsOpenAfterDrag(open = false, dragged = -40f, threshold = 32f))
        assertEquals(false, mediaDetailsOpenAfterDrag(open = true, dragged = 40f, threshold = 32f))
        assertEquals(false, mediaDetailsOpenAfterDrag(open = false, dragged = -10f, threshold = 32f))
        assertEquals(true, mediaDetailsOpenAfterDrag(open = true, dragged = 10f, threshold = 32f))
    }
}

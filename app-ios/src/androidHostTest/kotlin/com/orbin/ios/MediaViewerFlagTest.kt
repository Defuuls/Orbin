package com.orbin.ios

import com.orbin.presentation.flags.ScreenFlags
import org.junit.Assert.assertFalse
import org.junit.Test

class MediaViewerFlagTest {
    @Test
    fun theSharedMediaViewerStaysOff() {
        assertFalse(ScreenFlags.MEDIA_VIEWER)
        assertFalse(mediaViewerEnabled())
    }
}

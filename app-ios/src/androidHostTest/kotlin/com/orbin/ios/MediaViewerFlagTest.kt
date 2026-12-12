package com.orbin.ios

import com.orbin.presentation.flags.ScreenFlags
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaViewerFlagTest {
    @Test
    fun theSharedMediaViewerFollowsTheScreenFlag() {
        assertTrue(ScreenFlags.MEDIA_VIEWER)
        assertEquals(ScreenFlags.MEDIA_VIEWER, mediaViewerEnabled())
    }
}

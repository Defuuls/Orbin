package com.orbin.presentation.flags

import kotlin.test.Test
import kotlin.test.assertFalse

class ScreenFlagsTest {
    @Test
    fun everyScreenStartsOff() {
        assertFalse(ScreenFlags.FEED)
        assertFalse(ScreenFlags.THREAD)
        assertFalse(ScreenFlags.MEDIA_VIEWER)
        assertFalse(ScreenFlags.IMMERSIVE)
        assertFalse(ScreenFlags.BOARDS)
        assertFalse(ScreenFlags.CATALOG)
        assertFalse(ScreenFlags.SEARCH)
        assertFalse(ScreenFlags.LIBRARY)
        assertFalse(ScreenFlags.SETTINGS)
        assertFalse(ScreenFlags.ONBOARDING)
    }
}

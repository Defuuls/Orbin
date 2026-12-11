package com.orbin.presentation.flags

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ScreenFlagsTest {
    @Test
    fun settingsLibraryOnboardingAndSearchAreOnAndEveryOtherScreenIsOff() {
        assertFalse(ScreenFlags.FEED)
        assertFalse(ScreenFlags.THREAD)
        assertFalse(ScreenFlags.MEDIA_VIEWER)
        assertFalse(ScreenFlags.IMMERSIVE)
        assertFalse(ScreenFlags.BOARDS)
        assertFalse(ScreenFlags.CATALOG)
        assertTrue(ScreenFlags.SEARCH)
        assertTrue(ScreenFlags.LIBRARY)
        assertTrue(ScreenFlags.SETTINGS)
        assertTrue(ScreenFlags.ONBOARDING)
    }
}

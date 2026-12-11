package com.orbin.presentation.flags

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ScreenFlagsTest {
    @Test
    fun settingsAndOnboardingAreOnAndEveryOtherScreenIsOff() {
        assertFalse(ScreenFlags.FEED)
        assertFalse(ScreenFlags.THREAD)
        assertFalse(ScreenFlags.MEDIA_VIEWER)
        assertFalse(ScreenFlags.IMMERSIVE)
        assertFalse(ScreenFlags.BOARDS)
        assertFalse(ScreenFlags.CATALOG)
        assertFalse(ScreenFlags.SEARCH)
        assertFalse(ScreenFlags.LIBRARY)
        assertTrue(ScreenFlags.SETTINGS)
        assertTrue(ScreenFlags.ONBOARDING)
    }
}

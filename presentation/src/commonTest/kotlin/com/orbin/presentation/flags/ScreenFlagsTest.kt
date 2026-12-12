package com.orbin.presentation.flags

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ScreenFlagsTest {
    @Test
    fun settingsLibraryOnboardingSearchBoardsCatalogMediaViewerAndImmersiveAreOnAndEveryOtherScreenIsOff() {
        assertFalse(ScreenFlags.FEED)
        assertFalse(ScreenFlags.THREAD)
        assertTrue(ScreenFlags.MEDIA_VIEWER)
        assertTrue(ScreenFlags.IMMERSIVE)
        assertTrue(ScreenFlags.BOARDS)
        assertTrue(ScreenFlags.CATALOG)
        assertTrue(ScreenFlags.SEARCH)
        assertTrue(ScreenFlags.LIBRARY)
        assertTrue(ScreenFlags.SETTINGS)
        assertTrue(ScreenFlags.ONBOARDING)
    }
}

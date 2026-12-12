package com.orbin.ios

import com.orbin.presentation.flags.ScreenFlags
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryFlagTest {
    @Test
    fun theSharedLibraryScreenIsOn() {
        assertTrue(ScreenFlags.LIBRARY)
        assertTrue(libraryScreenEnabled())
    }
}

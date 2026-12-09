package com.orbin.ios

import com.orbin.presentation.flags.ScreenFlags
import org.junit.Assert.assertFalse
import org.junit.Test

class LibraryFlagTest {
    @Test
    fun theSharedLibraryScreenStaysOff() {
        assertFalse(ScreenFlags.LIBRARY)
        assertFalse(libraryScreenEnabled())
    }
}

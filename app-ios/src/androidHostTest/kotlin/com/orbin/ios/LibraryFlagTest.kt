package com.orbin.ios

import org.junit.Assert.assertFalse
import org.junit.Test

class LibraryFlagTest {
    @Test
    fun theSharedLibraryScreenStaysOff() {
        assertFalse(libraryScreenEnabled())
    }
}

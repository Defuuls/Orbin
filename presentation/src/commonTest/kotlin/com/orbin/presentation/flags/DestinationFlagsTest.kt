package com.orbin.presentation.flags

import kotlin.test.Test
import kotlin.test.assertFalse

class DestinationFlagsTest {
    @Test
    fun searchStaysOffUntilItsRelease() {
        assertFalse(DestinationFlags.SEARCH)
    }
}

package com.orbin.ios

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DevicePerfLaunchTest {
    @Test
    fun thePerfFixtureIsOffUnlessTheLaunchAsksForIt() {
        assertFalse(devicePerfFixtureRequested(listOf("Orbin"), null))
        assertFalse(devicePerfFixtureRequested(listOf("Orbin"), "0"))
        assertFalse(
            devicePerfFixtureRequested(
                listOf("Orbin", "-OrbinUITestBundledDirectory", "YES"),
                null,
            ),
        )
        assertTrue(devicePerfFixtureRequested(listOf("Orbin", "-OrbinDevicePerfFixture", "YES"), null))
        assertTrue(devicePerfFixtureRequested(listOf("Orbin"), "1"))
    }
}

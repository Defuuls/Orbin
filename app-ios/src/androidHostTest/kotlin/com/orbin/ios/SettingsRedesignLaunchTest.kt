package com.orbin.ios

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SettingsRedesignLaunchTest {
    private val withArgument = listOf("Orbin", "-OrbinSettingsRedesign", "YES")

    @Test
    fun theFlagOffStaysOffWithoutTheArgument() {
        assertFalse(settingsRedesignChosen(flag = false, testBuild = false, arguments = listOf("Orbin")))
        assertFalse(settingsRedesignChosen(flag = false, testBuild = true, arguments = listOf("Orbin")))
    }

    @Test
    fun aReleaseBuildIgnoresTheArgument() {
        assertFalse(settingsRedesignChosen(flag = false, testBuild = false, arguments = withArgument))
    }

    @Test
    fun aTestBuildCanOpenTheRedesignBeforeTheFlagFlips() {
        assertEquals("-OrbinSettingsRedesign", SettingsRedesignLaunch.ARGUMENT)
        assertTrue(settingsRedesignChosen(flag = false, testBuild = true, arguments = withArgument))
    }

    @Test
    fun theFlagOnStaysOnForAReleaseBuild() {
        assertTrue(settingsRedesignChosen(flag = true, testBuild = false, arguments = listOf("Orbin")))
        assertTrue(settingsRedesignChosen(flag = true, testBuild = false, arguments = withArgument))
    }

    @Test
    fun otherTestArgumentsLeaveTheRedesignOff() {
        assertFalse(
            settingsRedesignChosen(
                flag = false,
                testBuild = true,
                arguments = listOf("Orbin", "-OrbinExistingRoot", "YES", "-OrbinUITestBundledDirectory", "YES"),
            ),
        )
    }
}

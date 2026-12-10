package com.orbin.ios

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ComposeRootSwitchTest {
    private val withArgument = listOf("Orbin", "-OrbinComposeRoot", "YES")

    @Test
    fun theSwitchShipsOff() {
        assertFalse(ComposeRootSwitch.ENABLED)
        assertEquals("-OrbinComposeRoot", ComposeRootSwitch.ARGUMENT)
    }

    @Test
    fun aShippingBuildIgnoresTheArgument() {
        assertFalse(
            composeRootChosen(triedByReader = false, switchOn = false, testBuild = false, arguments = withArgument),
        )
    }

    @Test
    fun aTestBuildHonoursTheArgument() {
        assertTrue(
            composeRootChosen(triedByReader = false, switchOn = false, testBuild = true, arguments = withArgument),
        )
    }

    @Test
    fun aTestBuildWithoutTheArgumentKeepsTheExistingRoot() {
        assertFalse(
            composeRootChosen(triedByReader = false, switchOn = false, testBuild = true, arguments = listOf("Orbin")),
        )
        assertFalse(
            composeRootChosen(
                switchOn = false,
                triedByReader = false,
                testBuild = true,
                arguments = listOf("Orbin", "-OrbinUITestBundledDirectory", "YES"),
            ),
        )
    }

    @Test
    fun theSwitchTurnsItOnForEveryBuild() {
        assertTrue(
            composeRootChosen(triedByReader = false, switchOn = true, testBuild = false, arguments = listOf("Orbin")),
        )
        assertTrue(
            composeRootChosen(triedByReader = false, switchOn = true, testBuild = true, arguments = listOf("Orbin")),
        )
    }

    @Test
    fun theReadersTrialChoosesTheRootInAnyBuild() {
        assertTrue(
            composeRootChosen(switchOn = false, triedByReader = true, testBuild = false, arguments = listOf("Orbin")),
        )
        assertTrue(
            composeRootChosen(switchOn = false, triedByReader = true, testBuild = true, arguments = listOf("Orbin")),
        )
    }
}

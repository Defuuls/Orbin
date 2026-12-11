package com.orbin.ios

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RootChoiceTest {
    private val withArgument = listOf("Orbin", "-OrbinExistingRoot", "YES")

    @Test
    fun everyLaunchShowsTheComposeRoot() {
        assertTrue(composeRootChosen(testBuild = false, arguments = listOf("Orbin")))
        assertTrue(composeRootChosen(testBuild = true, arguments = listOf("Orbin")))
    }

    @Test
    fun aShippingBuildIgnoresTheExistingRootArgument() {
        assertTrue(composeRootChosen(testBuild = false, arguments = withArgument))
    }

    @Test
    fun aTestBuildCanOpenTheExistingRootForComparison() {
        assertEquals("-OrbinExistingRoot", RootChoice.EXISTING_ROOT_ARGUMENT)
        assertFalse(composeRootChosen(testBuild = true, arguments = withArgument))
    }

    @Test
    fun otherTestArgumentsKeepTheComposeRoot() {
        assertTrue(
            composeRootChosen(testBuild = true, arguments = listOf("Orbin", "-OrbinUITestBundledDirectory", "YES")),
        )
    }

    @Test
    fun theRetiredTrialKeysAreTheOnesTheTrialWrote() {
        assertEquals(
            listOf(
                "orbin.composeRoot.trial.wanted",
                "orbin.composeRoot.trial.launching",
                "orbin.composeRoot.trial.fellBack",
            ),
            RootChoice.RETIRED_TRIAL_KEYS,
        )
    }
}

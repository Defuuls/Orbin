package com.orbin.ios

/**
 * The iOS Compose root's own switch (plan, Phase 1). It stays off until the root has been checked
 * on an iPhone and an iPad and its cold start has been measured with it on and off.
 */
object ComposeRootSwitch {
    const val ENABLED = false

    /**
     * Passed as `-OrbinComposeRoot YES` by the UI tests and the device cold-start test, so both
     * roots can be tried before the switch is turned on. A value keeps UIKit's argument pairs intact.
     */
    const val ARGUMENT = "-OrbinComposeRoot"
}

/**
 * Whether this launch shows the Compose root: the switch, or [ComposeRootSwitch.ARGUMENT] in a
 * build allowed to read it ([testBuild]: a debug build, or a device-perf build). Shipping builds
 * read only the switch.
 */
fun composeRootChosen(
    switchOn: Boolean,
    testBuild: Boolean,
    arguments: List<String>,
): Boolean = switchOn || (testBuild && ComposeRootSwitch.ARGUMENT in arguments)

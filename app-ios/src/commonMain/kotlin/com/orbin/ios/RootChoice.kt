package com.orbin.ios

/**
 * iOS has one interface, the Compose root. Until Phase 4 deletes the existing root, debug and
 * device-perf builds can still open it for one launch with [EXISTING_ROOT_ARGUMENT], only so the
 * cold-start tests can compare the two. Shipping builds ignore the argument.
 */
object RootChoice {
    /** Passed as `-OrbinExistingRoot YES`; a value keeps UIKit's argument pairs intact. */
    const val EXISTING_ROOT_ARGUMENT = "-OrbinExistingRoot"

    /** User-defaults keys the retired Labs trial wrote. Removed at launch. */
    val RETIRED_TRIAL_KEYS =
        listOf(
            "orbin.composeRoot.trial.wanted",
            "orbin.composeRoot.trial.launching",
            "orbin.composeRoot.trial.fellBack",
        )
}

/** Whether this launch shows the Compose root: always, unless a [testBuild] asks for the existing one. */
fun composeRootChosen(
    testBuild: Boolean,
    arguments: List<String>,
): Boolean = !(testBuild && RootChoice.EXISTING_ROOT_ARGUMENT in arguments)

package com.orbin.ios

/**
 * iOS has one interface, the Compose root. Until Phase 4 deletes the existing root, a launch
 * opens the existing one instead when [ComposeRootLaunchGuard] says it must, and debug and
 * device-perf builds can still open it for one launch with [EXISTING_ROOT_ARGUMENT], only so the
 * cold-start tests can compare the two. Shipping builds ignore the argument.
 */
object RootChoice {
    /** Passed as `-OrbinExistingRoot YES`; a value keeps UIKit's argument pairs intact. */
    const val EXISTING_ROOT_ARGUMENT = "-OrbinExistingRoot"

    /** User-defaults keys the retired Labs trial wrote. Removed once, on a later launch. */
    val RETIRED_TRIAL_KEYS =
        listOf(
            "orbin.composeRoot.trial.wanted",
            "orbin.composeRoot.trial.launching",
            "orbin.composeRoot.trial.fellBack",
        )

    /**
     * Set after [RETIRED_TRIAL_KEYS] have been removed. The keys are deleted on the first launch
     * that follows the trial, not on every launch: they are already gone, and repeating the
     * deletion would write the defaults every time the app opens.
     */
    internal const val RETIRED_TRIAL_KEYS_REMOVED = "orbin.composeRoot.retiredTrialKeysRemoved"
}

/**
 * Whether this launch shows the Compose root: always, unless a test build asks for the existing
 * one. The iOS entry point passes the launch guard's answer to the overload below.
 */
fun composeRootChosen(
    testBuild: Boolean,
    arguments: List<String>,
): Boolean = composeRootChosen(testBuild, arguments, launchGuardAllowsCompose = true)

/**
 * Whether this launch shows the Compose root.
 *
 * False when [launchGuardAllowsCompose] is false, which is [ComposeRootLaunchGuard] saying the
 * previous launch never drew or the first frame missed its time limit. A [testBuild] can also
 * ask for the existing root with [RootChoice.EXISTING_ROOT_ARGUMENT]. Shipping builds ignore
 * that argument and still honour the guard.
 */
internal fun composeRootChosen(
    testBuild: Boolean,
    arguments: List<String>,
    launchGuardAllowsCompose: Boolean,
): Boolean {
    if (!launchGuardAllowsCompose) return false
    return !(testBuild && RootChoice.EXISTING_ROOT_ARGUMENT in arguments)
}

/** The retired trial keys still to delete. Empty once [RootChoice.RETIRED_TRIAL_KEYS_REMOVED] is set. */
internal fun retiredTrialKeysToRemove(alreadyRemoved: Boolean): List<String> =
    if (alreadyRemoved) emptyList() else RootChoice.RETIRED_TRIAL_KEYS

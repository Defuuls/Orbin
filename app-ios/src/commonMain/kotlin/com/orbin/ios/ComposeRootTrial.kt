package com.orbin.ios

/** Where the reader's "Try the new navigation" choice is kept. iOS keeps it in the user defaults. */
interface ComposeRootTrialStore {
    /** The reader turned the trial on in Settings → Labs. */
    var wanted: Boolean

    /** Set while a Compose root is being built, cleared once it has drawn its first frame. */
    var launching: Boolean

    /** The last trial launch never drew, so the trial was turned off. Shown once in Settings. */
    var fellBack: Boolean
}

/**
 * The reader's trial of the Compose root before [ComposeRootSwitch] is on, with a guard: a launch
 * that builds the root but never draws it (a crash, or a hang the reader quits) turns the trial
 * off, so the next launch opens the existing root, where Settings can explain what happened.
 *
 * [startLaunch] decides once per launch. A launch quit before the root drew its first frame also
 * counts as one that never drew; the reader can turn the trial on again.
 */
class ComposeRootTrial(
    private val store: ComposeRootTrialStore,
) {
    /** Whether the reader wants the Compose root this launch, after the guard has run. */
    fun startLaunch(): Boolean {
        if (store.launching) {
            store.launching = false
            if (store.wanted) {
                store.wanted = false
                store.fellBack = true
            }
        }
        return store.wanted
    }

    /** The Compose root is about to be built. */
    fun rootWillBuild() {
        store.launching = true
    }

    /** The Compose root has drawn its first frame: this launch worked. */
    fun rootDrew() {
        store.launching = false
    }

    val wanted: Boolean get() = store.wanted

    val fellBack: Boolean get() = store.fellBack

    /** The reader's choice in Settings. Turning it on again clears the fallback notice. */
    fun setWanted(on: Boolean) {
        store.wanted = on
        if (on) store.fellBack = false
    }
}

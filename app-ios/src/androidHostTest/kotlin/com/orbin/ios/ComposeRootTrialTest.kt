package com.orbin.ios

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ComposeRootTrialTest {
    private class MemoryStore : ComposeRootTrialStore {
        override var wanted = false
        override var launching = false
        override var fellBack = false
    }

    private val store = MemoryStore()
    private val trial = ComposeRootTrial(store)

    @Test
    fun theTrialStartsOff() {
        assertFalse(trial.startLaunch())
        assertFalse(trial.fellBack)
    }

    @Test
    fun aReaderWhoTurnsItOnGetsTheRootNextLaunch() {
        trial.setWanted(true)
        assertTrue(trial.startLaunch())
    }

    @Test
    fun aLaunchThatDrewKeepsTheTrialOn() {
        trial.setWanted(true)
        assertTrue(trial.startLaunch())
        trial.rootWillBuild()
        trial.rootDrew()

        assertTrue(trial.startLaunch())
        assertFalse(trial.fellBack)
    }

    @Test
    fun aLaunchThatNeverDrewTurnsTheTrialOffAndSaysSo() {
        trial.setWanted(true)
        trial.startLaunch()
        trial.rootWillBuild()
        // Crash or quit before the first frame.

        assertFalse(trial.startLaunch())
        assertFalse(trial.wanted)
        assertTrue(trial.fellBack)
        assertFalse(store.launching)
    }

    @Test
    fun theLaunchAfterAFallbackOpensTheExistingRootAgain() {
        trial.setWanted(true)
        trial.startLaunch()
        trial.rootWillBuild()
        trial.startLaunch()

        assertFalse(trial.startLaunch())
        assertTrue(trial.fellBack)
    }

    @Test
    fun turningItOnAgainClearsTheNotice() {
        trial.setWanted(true)
        trial.rootWillBuild()
        trial.startLaunch()

        trial.setWanted(true)

        assertFalse(trial.fellBack)
        assertTrue(trial.startLaunch())
    }

    @Test
    fun turningItOffKeepsTheNoticeUntilItIsOnAgain() {
        trial.setWanted(true)
        trial.rootWillBuild()
        trial.startLaunch()

        trial.setWanted(false)

        assertTrue(trial.fellBack)
    }

    @Test
    fun aRootOpenedOnlyByTheTestArgumentThatNeverDrewDoesNotRaiseTheNotice() {
        trial.rootWillBuild()

        assertFalse(trial.startLaunch())
        assertFalse(trial.fellBack)
        assertFalse(store.launching)
    }
}

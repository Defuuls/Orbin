package com.orbin.ios

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ComposeRootLaunchGuardTest {
    private class MemoryStore : ComposeRootLaunchStore {
        override var startedAtMillis: Long? = null
    }

    private var now = 0L
    private val guard = ComposeRootLaunchGuard(MemoryStore(), nowMillis = { now })

    @Test
    fun aLaunchThatDrewOpensTheComposeRootNextTime() {
        now = 10_000
        assertTrue(guard.allowsComposeRoot())
        guard.rootWillBuild()
        now = 10_000 + ComposeRootLaunchGuard.DRAW_LIMIT_MILLIS - 1
        assertFalse(guard.drawTimedOut())
        assertTrue(guard.rootDrew())

        assertTrue(guard.allowsComposeRoot())
    }

    @Test
    fun aLaunchThatNeverDrewOpensTheExistingRootOnce() {
        guard.rootWillBuild()
        now = 1_000

        assertFalse(guard.allowsComposeRoot())
        assertTrue(guard.allowsComposeRoot())
    }

    @Test
    fun aLaterSuccessfulDrawClearsTheMiss() {
        guard.rootWillBuild()
        assertFalse(guard.allowsComposeRoot())

        assertTrue(guard.allowsComposeRoot())
        guard.rootWillBuild()
        now = 5_000
        assertTrue(guard.rootDrew())

        assertTrue(guard.allowsComposeRoot())
    }

    @Test
    fun aDrawOnTheTimeLimitOpensTheExistingRootOnce() {
        now = 4_000
        guard.rootWillBuild()
        now = 4_000 + ComposeRootLaunchGuard.DRAW_LIMIT_MILLIS
        assertTrue(guard.drawTimedOut())
        assertFalse(guard.rootDrew())

        assertFalse(guard.allowsComposeRoot())
        assertTrue(guard.allowsComposeRoot())
    }

    @Test
    fun givingUpDuringThisLaunchDoesNotMakeTheNextLaunchGiveUpToo() {
        guard.rootWillBuild()

        assertTrue(guard.consumeMissedDraw())
        assertTrue(guard.allowsComposeRoot())
    }
}
